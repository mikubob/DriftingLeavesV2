# 表、实体与 Mapper 放置图

[架构导航](README.md) · [完整包树](packages.md) · [修改检查](changes.md) · [现有 DDL](../../db/init/drifting_leaves_v2.sql)

30 张表都已有对应实体，实体与 Mapper 按[同一业务分包](packages.md#mapper-index)，例如 `entity.system.SysUser` 对应 `mapper.system.UserMapper`。下图是程序维护的逻辑关系，箭头指向关联对象或下一层数据。不能据此假定数据库已声明外键或级联删除。

```mermaid
flowchart TB
    U["sys_user"] --> UR["sys_user_role"] --> R["sys_role"]
    U --> O["sys_user_oauth"]
    R --> RP["sys_role_permission"] --> P["sys_permission"]
    R --> RM["sys_role_menu"] --> M["sys_menu"]
    M -->|按钮或页面| P
    M -->|parent_id| M
    U -.留痕.-> L["sys_operation_log"]
```

```mermaid
flowchart LR
    U["sys_user"] --> A["blog_article"]
    A --> D["blog_article_content"]
    A --> C["blog_category"]
    A --> AT["blog_article_tag"] --> T["blog_tag"]
    A --> B["blog_article_like"]
    A --> E["blog_comment"]
    E -->|父级与根| E
    U --> M["blog_message"]
    M -->|父级与根| M
    U --> S["blog_rss_subscription"]
    U --> F["blog_friend_link"]
    U --> Q["blog_friend_link_quota"]
    V["blog_visitor"] --> W["blog_page_view"]
    W -.可空.-> A
    W -.可空.-> U
```

```mermaid
flowchart TB
    A["文章 / 账号 / 友链 / 展示资料"] -.保存站内地址.-> F["blog_file"]
    Z["blog_site_config"] -.控制站点和讨论.-> A
    M["blog_music"] -->|站内音频| F
    N["blog_audio_metadata"] -->|源音频、封面和歌词| F
```

## 逐表定位

- Mapper 接口使用 `DriftingLeaves-server/src/main/java/com/xuan/mapper/<业务包>/<名称>.java`。有自定义 SQL 时放 `DriftingLeaves-server/src/main/resources/mapper/<名称>.xml`，`namespace` 为 `com.xuan.mapper.<业务包>.<名称>`，语句 ID 对应接口方法。简单 BaseMapper 操作不需要空 XML。
- 服务接口只声明业务方法。实现类按表注入具体 Mapper，例如 `private final ArticleTagMapper articleTagMapper;`。Mapper 继承 `BaseMapper<T>`，泛型对应 domain 实体。Controller 通过业务接口执行权限、事务与缓存规则。
- 普通字段使用 MyBatis-Plus 默认的驼峰与下划线映射。主键、时间填充和特殊更新策略保留显式注解。单表筛选、分页和按条件删除用 Lambda 条件。联表、批量排序和一次写入多条关联保留 XML。例如 `UserRoleMapper` 负责账号与角色的关联，按账号或角色删除时用条件构造器，整批新增时用一条 `INSERT`。
- 复合主键须带完整键或明确的批量作用域。`blog_article_like`、`blog_article_tag` 和三个 RBAC 关联表不能套用单 ID 的 `selectById/updateById/deleteById`。

| 表名与主键 | 实体 | 主要 Mapper | 写入归属和关系处理 |
| --- | --- | --- | --- |
| `sys_user`<br>`user_id` | `SysUser` | `UserMapper` | `IAccountService` / `IUserService`。后台由 IUserService 编排资料、角色与头像，IAccountService 在同一事务更新邮箱和旧订阅。批量操作先核齐账号，启停只改变化项，更新行数不足时复查整批。删除前检查全部内容归属。管理设备时核对账号和状态，设备会话仅保存在 Redis。用户可修改本人资料、换绑邮箱和管理密码。注册入口尚未开放。 |
| `sys_user_role`<br>`user_id, role_id` | `SysUserRole` | `UserRoleMapper` | `IUserService`。注册规划在同一事务重验配置指定的角色并写入关联。后台整体替换角色，删用户或角色时清理。 |
| `sys_role`<br>`role_id` | `SysRole` | `RoleMapper` | `IRoleService`。按主键核对角色，变更后检查最后管理员。角色可替换。 |
| `sys_role_permission`<br>`role_id, permission_id` | `SysRolePermission` | `RolePermissionMapper` | 变更权限时通过 [RoleMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/RoleMapper.xml) 查询受影响账号和按账号合并的管理能力。启停保留关系，删字典项时按权限 ID 清理。角色授权仅接受启用权限，按角色 ID 全量替换。 |
| `sys_role_menu`<br>`role_id, menu_id` | `SysRoleMenu` | `RoleMenuMapper` | 删除叶子菜单时清除所有角色的对应菜单关联，保留 `sys_role_permission`。角色授权补齐祖先后按角色 ID 全量替换，删除角色时清理。 |
| `sys_menu`<br>`menu_id` | `SysMenu` | `MenuMapper` | [MenuMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MenuMapper.xml) 分开读取维护树与授权树。保存时校验父链和权限引用，排序时核对完整同级集合，从 0 重排。 |
| `sys_permission`<br>`permission_id` | `SysPermission` | `PermissionMapper` | `IPermissionService`。核对所选权限及原状态。按内置权限码防删，删除前用 `MenuMapper` 检查全部菜单引用。 |
| `sys_user_oauth`<br>`oauth_id` | `SysUserOAuth` | `OAuthMapper` | `IAccountService`。平台与稳定身份唯一，账号与平台也唯一。删除账号时通过 OAuthMapper 按账号清除所有第三方绑定。 |
| `sys_operation_log`<br>`log_id` | `SysOperationLog` | `OperationLogMapper` | `IOperationLogService` 通过 `saveLogAsync` 异步写入脱敏参数，保留请求时采集的操作时间。删号只清空 user_id，保留目标及快照。异步保存前核对账号，查不到则存空关联。分页和详情按 ALL 范围读取，选中数量取有效字符串 ID 数组的长度。清理只按所选主键删除并核对影响行数。 |
| `blog_article`<br>`article_id` | `BlogArticle` | `ArticleMapper` | `IArticleService`。按作者限制后台查询，按原状态和首发时间条件更新。后台不增加阅读量，点赞数按关系聚合。`IArticleService` 按公开条件和别名原子递增阅读量并回读，事务失败回滚，保留修改时间。 |
| `blog_article_content`<br>`article_id` | `BlogArticleContent` | `ArticleContentMapper` | `IArticleService`。与文章同 ID，同一事务保存原文和关联。文章详情与附件预览共用 `ArticleContentMapper.selectMarkdown`，只读原文。编辑清空旧 HTML 缓存，列表不返回正文。`IArticleService` 在详情读取时调用 `MarkdownUtil` 统计字数并换算阅读时长，两项都不落库。 |
| `blog_article_tag`<br>`article_id, tag_id` | `BlogArticleTag` | `ArticleTagMapper` | `IArticleService`。按文章完整替换标签，用两列定位。标签删除时清理对应关系。`IArticleService` 复用批量查询，只保留公开字段。 |
| `blog_article_like`<br>`article_id, user_id` | `BlogArticleLike` | `ArticleLikeMapper` | `IArticleService` 永久删除时按文章清理。前台 `IArticleLikeService` 待开发。按账户与文章唯一，计数按关系聚合。删除账号时通过 ArticleLikeMapper 只清除被删账号的点赞。公开列表和详情只读点赞总数。 |
| `blog_category`<br>`category_id` | `BlogCategory` | `CategoryMapper` | `ICategoryService`。隐藏时保留文章归属，公开文章的分类返回空，导航和分类筛选排除隐藏项。删除时先核对所有目标，再通过 `ArticleMapper.update` 批量清空文章的 category_id，最后删除分类。 |
| `blog_tag`<br>`tag_id` | `BlogTag` | `TagMapper` | `ITagService`。删除只解除文章标签关系，不删除文章。公开导航保留零篇标签。 |
| `blog_comment`<br>`comment_id` | `BlogComment` | `CommentMapper` | `IArticleService` 永久删除时按文章清理全部层级。`ICommentService` 以文章作者限定范围，状态和删除后重算整条父链可见的评论数。 |
| `blog_message`<br>`message_id` | `BlogMessage` | `MessageMapper` | `IMessageService`。留言和回复发布后不能改写正文。保留私密范围和 notify_reply，审核不影响文章评论计数。 |
| `blog_rss_subscription`<br>`subscription_id` | `BlogRssSubscription` | `SubscriptionMapper` | `IAccountService` / `ISubscriptionService`。一人一条。后台或本人换绑邮箱时，将旧地址的待验证和有效订阅转为退订，清除验证时间并记录退订时间。删除账号时清除所有状态的订阅。 |
| `blog_file`<br>`file_id` | `BlogFile` | `FileMapper` | `IFileService`。文件登记前复核上传权限和上传者状态，记录实际上传者、分区键和写入字节数。仅 public/images/ 下的合规图片标记为公开。删除文件时先删除实际对象，再按文件 ID 删除记录，原音频与解析结果同事务删除。 |
| `blog_music`<br>`music_id` | `BlogMusic` | `MusicMapper` | `IMusicService`。保存生效值、override_fields 和 audio_file_id，外链音频 ID 可空。 |
| `blog_audio_metadata`<br>`audio_file_id` | `BlogAudioMetadata` | `AudioMetadataMapper` | `IFileService` / `IAudioMetadataService`。文件详情按音频 ID 读取最近结果。解析音频时提取封面和歌词并保存附件 ID，重解析不改曲目。 |
| `blog_site_config`<br>`config_key` | `BlogSiteConfig` | `ConfigMapper` | `ISiteService`。按 config_key 更新三个已知键。评论和留言策略仅内部读取。 |
| `site_owner_profile`<br>`profile_id` | `SiteOwnerProfile` | `OwnerProfileMapper` | `ISiteService`。站长名片独立，public_email 不同步到 sys_user.email。 |
| `home_social_link`<br>`social_id` | `HomeSocialLink` | `SocialMapper` | `ISocialService`。社交链接与图标地址按 sort_order、social_id 排序，未筛选列表含隐藏项。 |
| `cv_experience`<br>`experience_id` | `CvExperience` | `ExperienceMapper` | `IExperienceService`。后台保留 Markdown 原文，完整顺序独立读取。CV 按展示状态和类型分页，只渲染当前页并过滤 HTML。 |
| `cv_skill`<br>`skill_id` | `CvSkill` | `SkillMapper` | `ISkillService`。公开查询按展示状态分页，只读取 ID、名称、说明、图标和排序值。编辑或批量显隐时若更新行数不足，复查目标是否已删除，缺项则回滚。 |
| `blog_friend_link`<br>`link_id` | `BlogFriendLink` | `FriendLinkMapper` | `IFriendLinkService`。后台新增固定 ADMIN。按申请人唯一索引防止重复绑定。换绑与删号保留来源，删号只清空 applicant_id。 |
| `blog_friend_link_quota`<br>`user_id` | `BlogFriendLinkQuota` | `FriendLinkQuotaMapper` | `IFriendLinkService`。后台绑定、解绑和删除友链不改动次数。删号时清除该账号记录。本人申请的上海自然日计数待接入。 |
| `blog_visitor`<br>`visitor_id` | `BlogVisitor` | `VisitorMapper` | `IVisitorService`。采集按指纹合并访问，在读已提交的事务中回读访客 ID。有效期内沿用固定 IP，手动解封只清该访客的限制。先按非有效封禁条件删访客，再将已有明细的 visitor_id 置空，任一目标缺失或仍受限整批回滚。 |
| `blog_page_view`<br>`view_id` | `BlogPageView` | `PageViewMapper` | `IVisitorService`。IAnalyticsService 在采集事务内核对登录账号，查不到则按匿名写入。删号只清空 user_id，保留 visitor_id 和浏览历史。永久删除文章时只解除 article_id，保留访客及历史统计。 |

## 单表操作和复杂 SQL

<a id="account-credentials"></a>

[个人中心](access.md#mecontroller)沿用 `sys_user`、`sys_user_oauth` 和 `blog_rss_subscription`。绑定只存平台、稳定 ID、账号和时间。凭据不入审计。两项唯一约束冲突后按平台身份回读，属于本人就返回原记录。登录票据携带原绑定主键，兑换与签发时都要复查。删号解除绑定后旧票据不能登录后来绑定该身份的人。

清密按原哈希写入，解绑按原绑定主键删除。实际增删绑定同步维护账号 `update_time`，重复绑定原身份保留原时间。清密和解绑均在账号写入后按读已提交检查剩余方式。先提交的清密会使在途解绑看不到密码，先提交的解绑会使清密查不到原绑定。若剩余方式不足则回滚，只有提交成功才注销会话。邮箱和配置关闭的平台均不计入。部署时单独核对关闭平台对现有账号的影响。

单表读写使用具体 Mapper 的通用方法和 Lambda 条件。账号修改、会话撤销和上传在事务中按需读取账号字段。日志与浏览记录共用 [UserMapper.findHistoryUserId](../../DriftingLeaves-server/src/main/java/com/xuan/mapper/system/UserMapper.java)，按主键检查存在性。删除菜单或权限时用 `menuMapper.exists(...)` 检查引用，隐藏和停用节点也参与判断。查询条件值由框架绑定。

标签资料用 `updateById` 按主键修改。账号邮箱按账号 ID 和原邮箱条件更新，首次补绑要求原值为空。站点配置、站长名片按固定主键调用 `insertOrUpdate`。这两种表单必须完整提交，可选字段使用 `FieldStrategy.ALWAYS`，传 `null` 可清空旧值。按需更新的字段仍用 Lambda 区分省略和清空。

分类和标签在解除文章关联前核齐目标。社交链接、经历、技能和友链等单表删除直接比较实际删除数与提交数，缺项时整批回滚。批量显隐跳过状态相同的记录，影响行数不足时再查目标是否齐全。完整排序查询包含隐藏项的全部 ID，分类相对顺序未变也要消除并列和空档。排序值由 [CategoryMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/CategoryMapper.xml) 等通过一条 `CASE` 语句按下标从 0 写入。

表实体仅用于数据库映射，不依赖 Java 原生序列化。接口和缓存继续使用各自的 JSON 配置。

路径与查询主键由 [DecimalIdBinder](../../DriftingLeaves-server/src/main/java/com/xuan/handler/DecimalIdBinder.java) 在 MVC 绑定时校验并转换。Lambda 条件和 XML 直接使用 `Long` 参数，避免字符串参与数字比较时混淆相邻的大整数。JSON 中保留字符串类型的主键用 `@DecimalId` 校验。

分页只需逐条映射时，使用 `IPage.convert` 保留页码、每页条数和总记录数。账号角色和友链申请人按整页批量加载，避免在转换函数里逐条访问数据库。

[RedisConfig](../../DriftingLeaves-server/src/main/java/com/xuan/config/RedisConfig.java) 按 `CacheNames` 中的名称配置有效期。分类和标签的分页、详情分别以 `page:`、`detail:` 为键前缀，分类排序使用 `sortOrder`。分类、标签、文章归档沿用默认的 30 分钟，列表、详情、报表分别为 10、15、5 分钟。分类写入清理分类、文章列表和报表，标签写入清理标签和报表。文章及评论数变更由 `NotificationListener` 在事务提交后清理列表、详情、归档和报表。

登录授权和注册候选查询保留 `flushCache="true"`，避免同一事务显式重查时复用 MyBatis 本地缓存。联表投影、批量排序和关联写入也保留在对应的 Mapper XML。访客采集由 [VisitorMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/VisitorMapper.xml) 按唯一指纹合并访问，再在同一事务内用 Lambda 查询访客 ID。

站点后台的 [SocialMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/SocialMapper.xml)、[ExperienceMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/ExperienceMapper.xml)、[SkillMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/SkillMapper.xml)、[FriendLinkMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/FriendLinkMapper.xml) 只保留批量排序语句。站点与简历写入使用请求内授权。友链新增或换绑通过 `UserMapper.exists` 核对新申请人是否启用，`uk_friend_link_applicant` 冲突映射到 409。

文章、曲库和订阅的跨表查询与批量操作分布在四份 XML 中。

- [ArticleMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/ArticleMapper.xml) 后台按作者范围查询文章，联查昵称和隐藏分类。`countValidArticleLinks` 按文章分组，允许未分类、隐藏分类和空标签。分类缺失、关联数与有效标签数不符或超过 `ArticleFormDTO.MAX_TAGS` 时，该文章不计入合格数。前台 `selectPublicArticles` 和 `incrementPublicArticleViewCount` 共用 `publicArticle` 条件，`publicArticleRow` 投影只关联展示分类。两端按文章聚合点赞，正文、标签用存在性条件过滤，分页后批量回填标签。导航在左连接中限制文章可见性。公开列表、详情和导航直接查库，不新增缓存。
- [ArticleTagMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/ArticleTagMapper.xml) 将当前页的文章 ID 与标签联表，按文章分组回显。整篇替换标签时，非空列表一次插入所有关联。永久删除不动分类和标签字典。
- [SubscriptionMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/SubscriptionMapper.xml) 按当前账号和邮箱核对激活资格及有效订阅。邮箱占用由 `uk_rss_email` 约束。
- [MusicMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MusicMapper.xml) 在完整集合核对后一次重排曲目。表中保存合并后的字段，重新解析不触碰曲目。

[CommentMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/CommentMapper.xml) 和 [MessageMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MessageMapper.xml) 联查发言人、直接父项和子项存在性。工作台用相同待审条件分页和计数，私密预览在 SQL 中置空。署名权限复用 UserMapper 的启用授权关联。留言通知复用 SubscriptionMapper 的邮箱、账号和验证条件，只查直接父留言作者。

## 哪些查询不新建实体

| 场景 | 放置 | 边界 |
| --- | --- | --- |
| 后台账号 | [UserMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) → `UserRowVO`，批量补充 `UserRowVO.Role` | 账号分页、当前页角色批量查询，密码只投影是否存在。修改时核对账号和所选角色。删除账号时在 `UserMapper.xml` 按账号检查文章、文件、评论和留言，不过滤状态或回复层级。新增归属记录时核对账号，检查后发生的并发删除仍可能留下悬空关联 |
| 登录授权 | [UserMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) → `GrantRow` → `SaTokenAuthorization` → `Grants` | 保留启用账号 ID 和无权限的角色。仅同一权限码合并范围，ALL 覆盖 SELF。菜单树另走 `MenuMapper`。请求内复用，撤销会话检查目标范围，清理日志要求 ALL。提交后注销指定手机或全部终端，回滚保留会话 |
| 后台报表 | [StatisticsMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/StatisticsMapper.xml) 和 `StatsRange` | 只读访问、访客、文章、评论和留言，按换算好的区间聚合，各周期分别去重。无单独统计表 |
| 工作台 | `IStatisticsService` 调用 `CommentMapper`、`MessageMapper` 和 `StatisticsMapper` 的受限查询 | 预览不加载全部正文，审核写回原业务。无需单独的工作台表 |
| 在线与短时凭据 | `IOnlineService`、`IAuthService`、`ICaptchaService`、`IOAuthService` 使用 Redis | 在线人数、票据与验证码不作为 PV，也不新增业务实体 |
| 序列化 | `JacksonConfig` 及各 VO | 数据库本地时间直接映射为 `LocalDateTime`，由全局配置统一格式化。十进制字符串和嵌套结果属于出站逻辑，不为每个展示字段新增列 |

## 修改字段的最短路径

```mermaid
flowchart LR
    Q{"字段来源"} -->|已存储| E["实体 + 查询列"]
    Q -->|新增持久字段| D["更新初始化脚本"] --> E
    Q -->|派生| S["服务计算或只读投影"]
    E --> S
    S --> V["明确公开、本人、管理 VO"]
    V --> T["契约与越权测试"]
```

例如给曲库增加可见字段时，先检查 `blog_music` 是否有该值。解析默认值在 `blog_audio_metadata`，展示生效值在 `blog_music`。只改展示时不改解析器。若改授权范围，除 `sys_role` 外还要验证授权查询、旧会话和后台筛选条件。

<a id="authorization-policy"></a>

## 授权表与权限规则

空库执行[初始化脚本](../../db/init/drifting_leaves_v2.sql)。`sys_user_role`、`sys_role_permission`、`sys_role_menu` 分别保存账号与角色、角色与权限、角色与菜单的关联。`sys_role.data_scope` 只对该角色授予的操作生效。初装的 `admin`、`author`、`member` 都可替换，新增权限须显式授权。

[SecurityConst](../../DriftingLeaves-common/src/main/java/com/xuan/constant/SecurityConst.java) 集中维护三组区分大小写的权限码。它们约束写入，账号实际获得的权限仍由数据库启用关系决定。

| 清单 | 校验规则 |
| --- | --- |
| `FIXED_PERMISSIONS` | 86 个内置权限与初始化脚本逐码一致，变更主键不影响防删。扩展权限另查菜单引用。 |
| `RECOVERY_PERMISSIONS` | 18 项，包括 `admin:access`、用户查询/创建/编辑/分配角色、角色查询/创建/编辑/删除/授权，以及菜单和权限字典各自的查询/创建/编辑/删除。用户删除不在恢复要求中。 |
| `REGISTRATION_PERMISSIONS` | 7 项，包括 `blog:comment:create`、`blog:comment:deleteOwn`、`blog:article:like`、`blog:message:create`、`blog:message:deleteOwn`、`blog:rss:subscribe`、`blog:rss:unsubscribe`。 |

**上线检查**　核对 18 个权限码在字典中完整且启用，至少一个启用账号通过一个或多个启用的 `ALL` 角色获得全部 18 项。换管理角色时先验证替代账号可以登录并具备全部权限，再撤旧授权。字典缺行须先修复数据，不能以剩余权限推算保护范围。

**并发写入**　账号、角色和权限字典写入后，`SaTokenAuthorization` 调用 `RoleMapper.hasRecoveryAdmin`，按启用账号分组统计所有启用 `ALL` 角色的不同恢复权限数。与固定清单比较时，缺项和停用项都无法满足要求，返回 `409 LAST_ADMIN` 并回滚。允许本次操作恢复停用项。会话注销只在提交后执行。菜单、设备撤销和日志清理各自检查请求权限与业务目标，不读取恢复清单。

**并发边界**　普通查询只反映事务可见的数据。若两笔撤权各自看到另一位管理员，可能同时通过。核对账号后、关联写入前发生删号，或数据库仍使用较早的快照时，历史、文件或友链可能保留已删除账号的 ID。删号会清空能匹配到的历史关联，后续写入查不到账号时用空 ID。详见[业务写入与并发处理指南](../write-concurrency.md)。

**注册候选**　`app.registration-role-code` 由 `REGISTRATION_ROLE_CODE` 指定，默认留空。注册接口尚未开放。预留的 `IRoleService.selectRegistrationRole` 必须在调用方事务中执行，按配置精确重查启用的 `SELF` 角色。任何菜单、悬空关联或清单外权限（含停用项）都使候选无效。后台新增账号不读取该配置。
