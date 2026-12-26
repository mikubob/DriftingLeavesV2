# 表、实体与 Mapper 放置图

[架构导航](README.md) · [完整包树](packages.md) · [修改检查](changes.md) · [现有 DDL](../../DriftingLeaves-server/src/main/resources/API/../sql/drifting_leaves_v2.sql)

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
- 服务通过构造器注入具体的 Mapper，调用时写明操作对象。例如删除分类时，先用 `articleMapper.update` 解除文章关联，再用 `categoryMapper.deleteByIds` 删除分类。
- 例如，`BlogArticleTag.java` 的关系写入归 `ArticleMapper.java` 和 `mapper/ArticleMapper.xml`。表中的 Mapper 指主要读写位置，跨表清理、查询投影可以共用已有 SQL。表 `sys_user_role` 由 `UserMapper` 写，权限查询另见下文。
- 复合主键须带完整键或明确的批量作用域。`blog_article_like`、`blog_article_tag`、`blog_file_reference` 和三个 RBAC 关联表不能套用单 ID 的 `selectById/updateById/deleteById`。

| 表名与主键 | 实体 | Mapper 与 XML 同名主干 | 写入归属和关系处理 |
| --- | --- | --- | --- |
| `sys_user`<br>`user_id` | `SysUser` | `UserMapper` | `AccountService` / `UserService`。注册由 AuthService 建账号。本人资料、密码和邮箱由 AccountService 处理，后台变更由 UserService 编排，共用换邮规则。 |
| `sys_user_role`<br>`user_id, role_id` | `SysUserRole` | `UserMapper` | `UserService`。注册在同一事务写 member。后台整体替换角色，删用户或角色时清理。 |
| `sys_role`<br>`role_id` | `SysRole` | `RoleMapper` | `RoleService`。内置码固定，范围与状态取库。启用管理员保护按角色码查。 |
| `sys_role_permission`<br>`role_id, permission_id` | `SysRolePermission` | `RoleMapper` | `RoleService`。授权只选启用权限。删除字典项时同步清理。 |
| `sys_role_menu`<br>`role_id, menu_id` | `SysRoleMenu` | `RoleMapper` | `RoleService`。授权补齐有效祖先。删除菜单时清无效关系。 |
| `sys_menu`<br>`menu_id` | `SysMenu` | `MenuMapper` | `MenuService`。检查 parent_id 及 permission_id，按同级重排，杜绝父链成环。 |
| `sys_permission`<br>`permission_id` | `SysPermission` | `PermissionMapper` | `PermissionService`。授权关系和菜单仍在引用时检查影响，固定权限码受保护。 |
| `sys_user_oauth`<br>`oauth_id` | `SysUserOAuth` | `OAuthMapper` | `OAuthService`。同身份唯一，绑定与解绑核对账号，删用户时清理。 |
| `sys_operation_log`<br>`log_id` | `SysOperationLog` | `OperationLogMapper` | `OperationLogService` 通过 `operationLogMapper.insert` 异步写入脱敏参数，保留请求时采集的操作时间。删账号时仅解除 user_id。 |
| `blog_article`<br>`article_id` | `BlogArticle` | `ArticleMapper` | `ArticleService`。作者、发布、置顶、可见性和回收站。view_count 由详情累计，comment_count 由评论变更维护。表内没有 like_count。 |
| `blog_article_content`<br>`article_id` | `BlogArticleContent` | `ArticleMapper` | `ArticleService`。与文章同 ID，一次提交 Markdown、转换后的 HTML 和关联，列表不加载正文。 |
| `blog_article_tag`<br>`article_id, tag_id` | `BlogArticleTag` | `ArticleMapper` | `ArticleService`。按文章完整替换标签，用两列定位。标签删除时清理对应关系。 |
| `blog_article_like`<br>`article_id, user_id` | `BlogArticleLike` | `ArticleLikeMapper` | `ArticleLikeService`。按账户与文章唯一，按目标状态增删。计数按关系聚合，用户或文章永久删除时清理。 |
| `blog_category`<br>`category_id` | `BlogCategory` | `CategoryMapper` | `CategoryServiceImpl`。隐藏时保留文章归属。删除时先锁定并核对所有目标，再通过 `ArticleMapper.update` 批量清空文章的 category_id，最后删除分类。 |
| `blog_tag`<br>`tag_id` | `BlogTag` | `TagMapper` | `TagServiceImpl`。删除只解除文章标签关系，不删除文章。 |
| `blog_comment`<br>`comment_id` | `BlogComment` | `CommentMapper` | `CommentService`。parent_id 为直接父级，root_id 用于定位。删除分支或审核后按公开链重算文章评论数。 |
| `blog_message`<br>`message_id` | `BlogMessage` | `MessageMapper` | `MessageService`。独立留言父链，保留私密范围和 notify_reply。审核不影响文章评论计数。 |
| `blog_rss_subscription`<br>`subscription_id` | `BlogRssSubscription` | `SubscriptionMapper` | `SubscriptionService`。一人一条，换邮作废旧订阅，删账号清记录。 |
| `blog_file`<br>`file_id` | `BlogFile` | `FileMapper` | `FileService`。仅存文件元数据。publicImage 由可信存储键的展示图区分，不把 upload_usage 当公开权限。 |
| `blog_file_deletion`<br>`file_id` | `BlogFileDeletion` | `FileMapper` | `FileService`。保留待删对象位置。提交后删对象，成功移除待删项，失败按原 ID 重试。 |
| `blog_file_reference`<br>`source_type, source_key, file_id` | `BlogFileReference` | `FileReferenceMapper` | `FileReferenceService`。来源类型、来源键和文件 ID 联合定位。替换一项来源的引用不能删除其他来源的关系。 |
| `blog_music`<br>`music_id` | `BlogMusic` | `MusicMapper` | `MusicService`。保存生效值、override_fields 和 audio_file_id，外链音频 ID 可空。 |
| `blog_audio_metadata`<br>`audio_file_id` | `BlogAudioMetadata` | `AudioMetadataMapper` | `AudioMetadataService`。源音频对应一个解析结果，封面和歌词也要登记文件引用，重解析不改曲目。 |
| `blog_site_config`<br>`config_key` | `BlogSiteConfig` | `ConfigMapper` | `ConfigService`。按 config_key 更新三个已知键。评论和留言策略仅内部读取。 |
| `site_owner_profile`<br>`profile_id` | `SiteOwnerProfile` | `OwnerProfileMapper` | `OwnerProfileService`。站长名片独立，public_email 不同步到 sys_user.email。 |
| `home_social_link`<br>`social_id` | `HomeSocialLink` | `SocialMapper` | `SocialService`。社交链接与图标引用，按 sort_order 排序。 |
| `cv_experience`<br>`experience_id` | `CvExperience` | `ExperienceMapper` | `ExperienceService`。按展示状态和可选类型分页，只渲染当前页的 Markdown 并过滤 HTML。 |
| `cv_skill`<br>`skill_id` | `CvSkill` | `SkillMapper` | `SkillService`。公开查询按展示状态分页，只读取 ID、名称、说明、图标和排序值。 |
| `blog_friend_link`<br>`link_id` | `BlogFriendLink` | `FriendLinkMapper` | `FriendLinkService`。申请和后台维护共用一条记录，解绑只改 applicant_id 不改 source。 |
| `blog_friend_link_quota`<br>`user_id` | `BlogFriendLinkQuota` | `FriendLinkMapper` | `FriendLinkService`。每用户一行，按上海自然日切换 submission_date 和次数。撤回不返还名额。 |
| `blog_visitor`<br>`visitor_id` | `BlogVisitor` | `VisitorMapper` | `VisitorService` / `BlockService`。采集按指纹维护访问时间，封禁和到期归 BlockService。删访客时将明细的 visitor_id 置空。 |
| `blog_page_view`<br>`view_id` | `BlogPageView` | `PageViewMapper` | `PageViewService`。AnalyticsService 负责采集事务。删账号、文章或访客时按需解除链接，保留历史浏览。 |

## 哪些查询不新建实体

| 场景 | 放置 | 边界 |
| --- | --- | --- |
| 登录授权 | [sql/sa_token_grants.sql](../../DriftingLeaves-server/src/main/resources/API/../sql/sa_token_grants.sql) → `SaTokenGrantCache` → `Grants` | 现有 SQL 读取账号、角色、操作权限和范围，菜单树另走 `MenuMapper`。授权写入后刷新受影响账号 |
| 跨表报表 | `StatisticsMapper.java` 和 `mapper/StatisticsMapper.xml` | 只读访问、访客、文章、分类、标签、评论和留言，周期聚合归 `StatisticsService`。没有 Statistics 实体 |
| 工作台 | `DashboardService` 调用 `CommentMapper`、`MessageMapper` 和 `StatisticsMapper` 的受限查询 | 预览不加载全部正文，审核写回原业务。无需单独的工作台表 |
| 在线与短时凭据 | `OnlineService`、`SessionService`、`CaptchaService`、`OAuthService` 使用 Redis | 在线人数、票据与验证码不作为 PV，也不新增业务实体 |
| 序列化 | `JacksonConfig` 及各 VO | 时间点转换、十进制字符串、嵌套结果属于出站逻辑，不为每个展示字段新增列 |

## 修改字段的最短路径

```mermaid
flowchart LR
    Q{"字段来源"} -->|已存储| E["实体 + 查询列"]
    Q -->|新增持久字段| D["DDL 和存量迁移方案"] --> E
    Q -->|派生| S["服务计算或只读投影"]
    E --> S
    S --> V["明确公开、本人、管理 VO"]
    V --> T["契约与越权测试"]
```

例如给曲库增加可见字段时，先检查 `blog_music` 是否有该值。解析默认值在 `blog_audio_metadata`，展示生效值在 `blog_music`。只改展示时不改解析器。若改授权范围，除 `sys_role` 外还要验证授权查询、旧会话和后台筛选条件。
