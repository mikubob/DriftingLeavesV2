# 表、实体与 Mapper 放置图

[架构导航](README.md) · [完整包树](packages.md) · [修改检查](changes.md) · [现有 DDL](../../DriftingLeaves-server/src/main/resources/sql/drifting_leaves_v2.sql)

32 张表都已有对应实体，保留 `DriftingLeaves-domain/src/main/java/com/xuan/entity/` 下的 Java 文件。下图是程序维护的逻辑关系，箭头指向关联对象或下一层数据。不能据此假定数据库已声明外键或级联删除。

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
    A["文章 / 账号 / 友链"] --> R["blog_file_reference"]
    P["site_owner_profile"] --> R
    H["home_social_link"] --> R
    X["cv_experience"] --> R
    K["cv_skill"] --> R
    Z["blog_site_config"] -.控制站点和讨论.-> A
    M["blog_music"] --> R
    M -->|站内音频| F["blog_file"]
    R --> F
    N["blog_audio_metadata"] -->|源音频| F
    N -->|封面和歌词| R
    F -.删除交接.-> D["blog_file_deletion"]
```

## 逐表定位

- Mapper 接口使用 `DriftingLeaves-server/src/main/java/com/xuan/mapper/<名称>.java`。有自定义 SQL 时放 `DriftingLeaves-server/src/main/resources/mapper/<名称>.xml`，`namespace` 为 `com.xuan.mapper.<名称>`，语句 ID 对应接口方法。简单 BaseMapper 操作不需要空 XML。
- 管理实体的服务接口继承 `IService<T>`，实现类继承 `ServiceImpl<M, T>`，Mapper 继承 `BaseMapper<T>`。用 domain 中的同一实体作为 `T`。实现类直接调用 `getById`、`save`、`page` 等方法，主表的自定义查询用 `baseMapper`，其他表的 Mapper 通过构造器注入。Controller 只调用业务方法，避免绕过权限、事务和缓存检查。
- 单表筛选、分页和按条件删除用 Lambda 条件。联表、按顺序加锁、批量排序和一次写入多条关联保留 XML。例如 `UserRoleMapper` 负责账号与角色的关联，按账号或角色删除时用条件构造器，整批新增时用一条 `INSERT`。
- 复合主键须带完整键或明确的批量作用域。`blog_article_like`、`blog_article_tag`、`blog_file_reference` 和三个 RBAC 关联表不能套用单 ID 的 `selectById/updateById/deleteById`。

| 表名与主键 | 实体 | 主要 Mapper | 写入归属和关系处理 |
| --- | --- | --- | --- |
| `sys_user`<br>`user_id` | `SysUser` | `UserMapper` | `IAccountService` / `IUserService`。B04 由 IUserService 编排资料、角色与头像，IAccountService 在同一事务更新邮箱和旧订阅。B05 先锁恢复权限，再按主键锁账号，启停只改变化项，删除前检查全部内容归属。B06 核对账号和状态，设备会话仅保存在 Redis。注册与本人编辑仍在规划中。 |
| `sys_user_role`<br>`user_id, role_id` | `SysUserRole` | `UserRoleMapper` | `IUserService`。注册规划在同一事务重验配置指定的角色并写入关联。后台整体替换角色，删用户或角色时清理。 |
| `sys_role`<br>`role_id` | `SysRole` | `RoleMapper` | `IRoleService`。先锁恢复权限，再按主键顺序锁定目标角色。角色可替换。 |
| `sys_role_permission`<br>`role_id, permission_id` | `SysRolePermission` | `RolePermissionMapper` | B01 通过 [RoleMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/RoleMapper.xml) 查询受影响账号和按账号合并的管理能力。启停保留关系，删字典项时按权限 ID 清理。B03 仅接受启用权限，按角色 ID 全量替换。 |
| `sys_role_menu`<br>`role_id, menu_id` | `SysRoleMenu` | `RoleMenuMapper` | B02 删除叶子菜单时清除所有角色的对应菜单关联，保留 `sys_role_permission`。B03 补齐祖先后按角色 ID 全量替换，删除角色时清理。 |
| `sys_menu`<br>`menu_id` | `SysMenu` | `MenuMapper` | B02 的 [MenuMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MenuMapper.xml) 分开读取维护树与授权树。保存时校验父链和权限引用，排序时锁定完整同级集合，从 0 重排。 |
| `sys_permission`<br>`permission_id` | `SysPermission` | `PermissionMapper` | `IPermissionService`。按主键顺序锁定所选权限。按内置权限码防删，删除前用 `MenuMapper` 检查全部菜单引用。 |
| `sys_user_oauth`<br>`oauth_id` | `SysUserOAuth` | `OAuthMapper` | `IOAuthService`。同身份唯一。B05 通过 OAuthMapper 按账号清除所有第三方绑定。 |
| `sys_operation_log`<br>`log_id` | `SysOperationLog` | `OperationLogMapper` | `IOperationLogService` 通过 `save` 异步写入脱敏参数，保留请求时采集的操作时间。B05 删号只清空 user_id，保留目标及快照。异步写入事务先锁账号，已删除则存空关联。B07 分页和详情按 ALL 范围读取，清理只按所选主键删除并核对影响行数。 |
| `blog_article`<br>`article_id` | `BlogArticle` | `ArticleMapper` | `IArticleService`。作者、发布、置顶、可见性和回收站。view_count 由详情累计，comment_count 由评论变更维护。表内没有 like_count。 |
| `blog_article_content`<br>`article_id` | `BlogArticleContent` | `ArticleMapper` | `IArticleService`。与文章同 ID，一次提交 Markdown、转换后的 HTML 和关联，列表不加载正文。 |
| `blog_article_tag`<br>`article_id, tag_id` | `BlogArticleTag` | `ArticleTagMapper` | `IArticleService`。按文章完整替换标签，用两列定位。标签删除时清理对应关系。 |
| `blog_article_like`<br>`article_id, user_id` | `BlogArticleLike` | `ArticleLikeMapper` | `IArticleLikeService`。按账户与文章唯一，计数按关系聚合。B05 通过 ArticleLikeMapper 只清除被删账号的点赞。 |
| `blog_category`<br>`category_id` | `BlogCategory` | `CategoryMapper` | `ICategoryService`。隐藏时保留文章归属。删除时先锁定并核对所有目标，再通过 `ArticleMapper.update` 批量清空文章的 category_id，最后删除分类。 |
| `blog_tag`<br>`tag_id` | `BlogTag` | `TagMapper` | `ITagService`。删除只解除文章标签关系，不删除文章。 |
| `blog_comment`<br>`comment_id` | `BlogComment` | `CommentMapper` | `ICommentService`。parent_id 为直接父级，root_id 用于定位。删除分支或审核后按公开链重算文章评论数。 |
| `blog_message`<br>`message_id` | `BlogMessage` | `MessageMapper` | `IMessageService`。留言和回复发布后不能改写正文。保留私密范围和 notify_reply，审核不影响文章评论计数。 |
| `blog_rss_subscription`<br>`subscription_id` | `BlogRssSubscription` | `SubscriptionMapper` | `IAccountService` / `ISubscriptionService`。一人一条。B04 换绑将旧地址的待验证和有效订阅转为退订，清除验证时间并记录退订时间。B05 删除账号时清除所有状态的订阅。 |
| `blog_file`<br>`file_id` | `BlogFile` | `FileMapper` | `IFileService`。C01 按 B05 顺序锁管理权限和上传者，记录实际上传者、分区键和写入字节数。仅 public/images/ 下的合规图片标记为公开。 |
| `blog_file_deletion`<br>`file_id` | `BlogFileDeletion` | `FileMapper` | `IFileService`。保留待删对象位置和原上传者 ID。任务不阻止删除账号，删号也不移除任务。对象清理成功才移除，失败按原 ID 重试。 |
| `blog_file_reference`<br>`source_type, source_key, file_id` | `BlogFileReference` | `FileReferenceMapper` | `IFileReferenceService`。账号头像按 USER_AVATAR 和字符串账号 ID 整体替换或释放。删除账号保留原文件、其他账号和其他来源的引用。 |
| `blog_music`<br>`music_id` | `BlogMusic` | `MusicMapper` | `IMusicService`。保存生效值、override_fields 和 audio_file_id，外链音频 ID 可空。 |
| `blog_audio_metadata`<br>`audio_file_id` | `BlogAudioMetadata` | `AudioMetadataMapper` | `IFileService` / `IAudioMetadataService`。C01 详情按音频 ID 读取最近结果。C03 提取封面和歌词并登记引用，重解析不改曲目。 |
| `blog_site_config`<br>`config_key` | `BlogSiteConfig` | `ConfigMapper` | `IConfigService`。按 config_key 更新三个已知键。评论和留言策略仅内部读取。 |
| `site_owner_profile`<br>`profile_id` | `SiteOwnerProfile` | `OwnerProfileMapper` | `IOwnerProfileService`。站长名片独立，public_email 不同步到 sys_user.email。 |
| `home_social_link`<br>`social_id` | `HomeSocialLink` | `SocialMapper` | `ISocialService`。社交链接与图标引用，按 sort_order 排序。 |
| `cv_experience`<br>`experience_id` | `CvExperience` | `ExperienceMapper` | `IExperienceService`。按展示状态和可选类型分页，只渲染当前页的 Markdown 并过滤 HTML。 |
| `cv_skill`<br>`skill_id` | `CvSkill` | `SkillMapper` | `ISkillService`。公开查询按展示状态分页，只读取 ID、名称、说明、图标和排序值。 |
| `blog_friend_link`<br>`link_id` | `BlogFriendLink` | `FriendLinkMapper` | `IFriendLinkService`。来源为 APPLICATION（博客申请）或 ADMIN（后台创建）。删号时 FriendLinkMapper 清空 applicant_id，保留来源、审核状态及友链。 |
| `blog_friend_link_quota`<br>`user_id` | `BlogFriendLinkQuota` | `FriendLinkQuotaMapper` | `IFriendLinkService`。每用户一行，按上海自然日切换 submission_date 和次数。撤回不返还名额，物理删号时由 FriendLinkQuotaMapper 清除。 |
| `blog_visitor`<br>`visitor_id` | `BlogVisitor` | `VisitorMapper` | `IVisitorService` / `IBlockService`。采集按指纹维护访问时间，封禁和到期归 IBlockService。删访客时将明细的 visitor_id 置空。 |
| `blog_page_view`<br>`view_id` | `BlogPageView` | `PageViewMapper` | `IPageViewService`。IAnalyticsService 在采集事务内锁定登录账号。B05 删号只清空 user_id，保留 visitor_id 和浏览历史。删除文章或访客时按需解除相应关联。 |

## 哪些查询不新建实体

| 场景 | 放置 | 边界 |
| --- | --- | --- |
| 后台账号 | [UserMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) → `UserMapper.Profile`、`UserRowVO.Role` → `UserRowVO` | 账号分页、当前页角色批量查询，密码只投影是否存在。写入先锁恢复权限，修改时再锁账号和所选角色。B05 在 `UserMapper.xml` 按作者或上传者当前读检查文章、文件、评论和留言，不过滤状态或回复层级。后续新增归属记录也须在同一事务先锁定并核对账号，防止删除后写入悬空关系 |
| 登录授权 | [UserMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) → `GrantRow` → `SaTokenGrantCache` → `Grants` | 保留启用账号 ID 和无权限的角色。仅同一权限码合并范围，ALL 覆盖 SELF。菜单树另走 `MenuMapper`。请求内复用，B06 撤销会话和 B07 清理日志等锁后重查。提交后注销指定手机或全部终端，回滚保留会话 |
| 跨表报表 | `StatisticsMapper.java` 和 `mapper/StatisticsMapper.xml` | 只读访问、访客、文章、分类、标签、评论和留言，周期聚合归 `IStatisticsService`。没有 Statistics 实体 |
| 工作台 | `IDashboardService` 调用 `CommentMapper`、`MessageMapper` 和 `StatisticsMapper` 的受限查询 | 预览不加载全部正文，审核写回原业务。无需单独的工作台表 |
| 在线与短时凭据 | `IOnlineService`、`ISessionService`、`ICaptchaService`、`IOAuthService` 使用 Redis | 在线人数、票据与验证码不作为 PV，也不新增业务实体 |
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

空库执行[初始化脚本](../../DriftingLeaves-server/src/main/resources/sql/drifting_leaves_v2.sql)。`sys_user_role`、`sys_role_permission`、`sys_role_menu` 分别保存账号与角色、角色与权限、角色与菜单的关联。`sys_role.data_scope` 只对该角色授予的操作生效。初装的 `admin`、`author`、`member` 都可替换，新增权限须显式授权。

[SecurityConst](../../DriftingLeaves-server/src/main/java/com/xuan/security/SecurityConst.java) 集中维护三组区分大小写的权限码。它们约束写入，账号实际获得的权限仍由数据库启用关系决定。

| 清单 | 校验规则 |
| --- | --- |
| `FIXED_PERMISSIONS` | 86 个内置权限与初始化脚本逐码一致，变更主键不影响防删。扩展权限另查菜单引用。 |
| `RECOVERY_PERMISSIONS` | 18 项，包括 `admin:access`、用户查询/创建/编辑/分配角色、角色查询/创建/编辑/删除/授权，以及菜单和权限字典各自的查询/创建/编辑/删除。用户删除不在恢复要求中。 |
| `REGISTRATION_PERMISSIONS` | 7 项，包括 `blog:comment:create`、`blog:comment:deleteOwn`、`blog:article:like`、`blog:message:create`、`blog:message:deleteOwn`、`blog:rss:subscribe`、`blog:rss:unsubscribe`。 |

**上线检查**　核对 18 个权限码在字典中完整且启用，至少一个启用账号通过一个或多个启用的 `ALL` 角色获得全部 18 项。换管理角色时先验证替代账号可以登录并具备全部权限，再撤旧授权。字典缺行须先修复数据，不能以剩余权限推算保护范围。

**并发写入**　B01～B07 先按主键顺序锁定恢复权限行，包含已停用项，再锁业务目标。缺行立即返回 `409 LAST_ADMIN`。账号、角色和字典写入后使用当前读逐账号核对整批结果，允许本次写入恢复停用项。仍缺有效授权则回滚，提交后才注销受影响账号的会话。菜单写入共用锁，菜单本身不授予操作权限。B06 撤销会话时先等授权锁，再重查操作者权限并锁目标账号，不改变数据库授权。B07 清理日志等锁后重查入口和清理权限，两项都须为 `ALL`。只删除指定行，操作本身由切面异步记录。

**注册候选**　`app.registration-role-code` 由 `REGISTRATION_ROLE_CODE` 指定，默认留空。注册接口尚未开放。预留的 `IRoleService.selectRegistrationRoleForUpdate` 必须在调用方事务中执行，使用同一组锁，按配置精确重查启用的 `SELF` 角色。任何菜单、悬空关联或清单外权限（含停用项）都使候选无效。后台新增账号不读取该配置。
