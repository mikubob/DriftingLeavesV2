# 包树与类清单

[架构导航](README.md) · [控制器](#controllers) · [服务](#services) · [请求](#input) · [响应](#output) · [持久化](storage.md) · [开发与测试检查](changes.md)

本页列目标位置。每个顶层类型对应同名 Java 文件。表中包名相对于 `com.xuan`，例如 `dto.article` 中的 `ArticleFormDTO` 对应 `DriftingLeaves-domain/src/main/java/com/xuan/dto/article/ArticleFormDTO.java`。文中 `Page<T>` 沿用现有 MyBatis-Plus 分页输出，`Result<T>` 沿用现有 JSON 外层。模型模块不依赖分页库。

## 1　项目物理目录

```text
DriftingLeavesBackend/
├── pom.xml
├── docs/architecture/                        本图、分册和离线检索
├── DriftingLeaves-common/
│   └── src/
│       ├── main/java/com/xuan/
│       │   ├── constants/  enumeration/        安全常量和审计操作类型
│       │   ├── exception/  handle/  result/   HTTP 错误和返回外层
│       │   └── utils/                         不做业务决策的工具
│       ├── main/resources/                    ip2region_v4.xdb、ip2region_v6.xdb
│       └── test/java/com/xuan/                通用错误响应测试
├── DriftingLeaves-domain/
│   └── src/main/java/com/xuan/
│       ├── dto/                               请求和参数校验
│       │   ├── page/                          分页参数
│       │   ├── auth/  article/  discussion/  subscription/
│       │   └── media/  site/  stats/  system/
│       ├── entity/                            现有 32 个表实体
│       │   └── base/                          BaseEntity
│       └── vo/                                出站字段，业务包与 dto 对齐
│           ├── auth/  article/  discussion/  subscription/
│           └── media/  site/  stats/  system/
└── DriftingLeaves-server/
    └── src/
        ├── main/java/com/xuan/
        │   ├── DriftingLeavesApplication.java
        │   ├── config/  properties/  handle/  框架配置、属性绑定、时间填充
        │   ├── annotation/  aspect/            审计与限流
        │   ├── security/
        │   │   ├── session/  authorization/
        │   │   └── cache/  model/
        │   ├── controller/
        │   │   ├── auth/  me/  blog/           认证、本人、前台
        │   │   └── admin/  site/  analytics/   管理、公开资料、采集
        │   ├── websocket/                      握手和消息帧
        │   ├── service/
        │   │   ├── article/
        │   │   │   └── impl/                  现有分类、标签实现
        │   │   ├── auth/  discussion/  subscription/
        │   │   └── media/  site/  stats/  system/
        │   ├── integration/
        │   │   └── mail/  oauth/               邮件及第三方平台通信
        │   └── mapper/                         MyBatis 接口，维持现有扫描路径
        ├── main/resources/
        │   ├── API/                            /api 接口契约
        │   ├── mapper/                         复杂查询或批量写入的 XML
        │   ├── sql/                            建表与授权查询
        │   ├── lua/token-bucket.lua
        │   ├── application.yml
        │   └── logback-spring.xml
        └── test/java/com/xuan/                 保留旧测试，新测试按被测包放置
```

## 2　公共能力和框架接入

`controller.HealthController` 提供应用存活检查 `GET /api/health`，不依赖业务表或缓存。

**DriftingLeaves-common**　以下都是已有类。`LikeUtils.escape` 处理 SQL LIKE 的通配符，文章点赞在 `ArticleLikeService`。`Result.FieldError` 沿用内部类。公共异常只携带可展示的信息和错误分类，HTTP 映射由 `GlobalExceptionHandler` 集中完成。

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `constants` | `SecurityConst` |
| `enumeration` | `OperationType` |
| `exception` | `BaseException`、`RateLimitException` |
| `handle` | `GlobalExceptionHandler` |
| `result` | `Result` |
| `utils` | `AliOssUtil`、`IpUtil`、`LikeUtils` |

**DriftingLeaves-server**　入口保留在包根 `DriftingLeavesApplication`，下表含现有类和待补的接入点。两个模块均有 `handle` 包，但职责不同。`OperationLogAspect` 收集脱敏参数，`OperationLogService` 写入或查询日志。`RateLimitAspect` 复用 `RateLimitService` 和原 Lua 脚本。

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `annotation` | `OperationLog`、`RateLimit` |
| `aspect` | `OperationLogAspect`、`RateLimitAspect` |
| `config` | `Ip2RegionConfig`、`JacksonConfig`、`MybatisPlusConfig`、`OssConfig`、`RedisConfig`、`SaTokenConfig`、`WebMvcConfig`、`WebSocketConfig` |
| `handle` | `MyMetaObjectHandler` |
| `integration.mail` | `MailSender` |
| `integration.oauth` | `OAuthClient` |
| `properties` | `AliOssProperties`、`MailProperties`、`OAuthProperties`、`SiteProperties`、`StorageProperties` |
| `security.authorization` | `AdminGuard`、`SaTokenAuthorization` |
| `security.cache` | `SaTokenGrantCache` |
| `security.model` | `DataScope`、`Grants` |
| `security.session` | `SessionCredentials` |
| `service` | `RateLimitService` |
| `websocket` | `OnlineHandshakeInterceptor`、`OnlineWebSocketHandler` |

<a id="controllers"></a>

## 3　Controller 按入口分包

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `controller.admin` | `AdminArticleController`、`AdminCategoryController`、`AdminCommentController`、`AdminConfigController`、`AdminDashboardController`、`AdminExperienceController`、`AdminFileContentController`、`AdminFileController`、`AdminLinkController`、`AdminLogController`、`AdminMenuController`、`AdminMessageController`、`AdminMusicController`、`AdminPageViewController`、`AdminPermissionController`、`AdminProfileController`、`AdminRoleController`、`AdminSkillController`、`AdminSocialController`、`AdminStatisticsController`、`AdminSubscriptionController`、`AdminTagController`、`AdminUserController`、`AdminVisitorController` |
| `controller.analytics` | `AnalyticsController`、`OnlineController` |
| `controller.auth` | `AuthController`、`OAuthController` |
| `controller.blog` | `ArticleController`、`ArticleLikeController`、`CommentController`、`FeedController`、`FileContentController`、`LinkController`、`MessageController`、`MusicController`、`StatisticsController`、`SubscriptionController` |
| `controller.me` | `LinkApplicationController`、`MeController`、`MyDiscussionController`、`MySubscriptionController` |
| `controller.site` | `CvController`、`SiteController` |

- `controller.admin` 统一使用小写包名和 `Admin` 类名前缀，避免和前台同名 Bean 冲突。
- `/me` 认证资料与博客本人操作都在 `controller.me`。互动、申请和订阅只接受博客身份。后台 Android 复用 `controller.admin`。`controller.analytics` 同时放采集、在线票据及未知路由报告。
- 限流由切面处理。文件、跳转和 XML 由对应入口输出，WebSocket 帧由 `websocket` 接收。无需按 Web、Android 重写 Controller。

<a id="services"></a>

## 4　Service 按业务分包

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `service.article` | `ArticleLikeService`、`ArticleReadService`、`ArticleService`、`ArticleVisibility`、`ICategoryService`、`ITagService` |
| `service.article.impl` | `CategoryServiceImpl`、`TagServiceImpl` |
| `service.auth` | `AccountService`、`AuthService`、`CaptchaService`、`OAuthService`、`PasswordHasher`、`SessionService` |
| `service.discussion` | `CommentService`、`DiscussionTree`、`MessageService` |
| `service.media` | `AudioMetadataService`、`AudioTagReader`、`FileReadService`、`FileReferenceService`、`FileService`、`FileStorage`、`LocalFileStorage`、`MusicService`、`OssFileStorage` |
| `service.site` | `ConfigService`、`ExperienceService`、`FriendLinkService`、`OwnerProfileService`、`SiteService`、`SkillService`、`SocialService` |
| `service.stats` | `AnalyticsService`、`BlockService`、`DashboardService`、`OnlineService`、`PageViewService`、`StatisticsService`、`VisitorService` |
| `service.subscription` | `FeedService`、`NotificationService`、`SubscriptionService` |
| `service.system` | `MenuService`、`OperationLogService`、`PermissionService`、`RoleService`、`UserService` |

| 业务包 | 负责的决定 |
| --- | --- |
| `service.auth` | 登录、验证码、本人资料、会话和 OAuth。后台改他人账号走 system。 |
| `service.article` | 前台读、写作、分类、标签、点赞和公开判定。 |
| `service.discussion` | 评论与留言各自处理审核和可见性，复用树操作。 |
| `service.subscription` | 本人和后台订阅、RSS、地图、通知。 |
| `service.media` | 附件、受限读取、音频识别、曲库、引用和存储。 |
| `service.site` | 站点配置、站长名片、三站资料、简历、友链。 |
| `service.stats` | 采集、报表、访客、在线人数和待审摘要。 |
| `service.system` | 账号管理、数据库角色与权限菜单、审计。 |

分类与标签保留现有 `ICategoryService → CategoryServiceImpl` 和 `ITagService → TagServiceImpl`。新增的单一实现用普通服务类即可。两种存储后端通过 `FileStorage` 替换。可复用的方法先放在所属服务内部，跨用例共享且需单独测试时再提取下列协作类。

| 包 | 协作类 | 职责 |
| --- | --- | --- |
| `security.session` | `SessionCredentials` | 处理两站 Cookie、移动 Bearer、来源和预期账号。访问控制器只调用统一的凭据解析方法。 |
| `security.authorization` | `AdminGuard` | 复用 SaTokenAuthorization 计算操作范围交集、检查最后有效管理员，实际查询交给 RoleMapper。 |
| `service.auth` | `PasswordHasher` | 仅处理密码校验与散列。具体登录、改密、清密规则留在 AuthService 和 AccountService。 |
| `service.article` | `ArticleVisibility` | 聚合公开条件，SQL 通过 ArticleMapper.xml 的公共片段筛选。按 ID 复核、附件、Feed 和采集走同一公开判断。 |
| `service.discussion` | `DiscussionTree` | 纯父链、根定位、子树收集和目标分页。私密性与审核条件仍由调用者提供。 |
| `service.media` | `FileReferenceService`、`FileStorage`、`LocalFileStorage`、`OssFileStorage`、`AudioTagReader` | 引用表由 FileReferenceService 维护。FileStorage 的两个实现只处理对象 I/O。OssFileStorage 复用 AliOssUtil，AudioTagReader 只提取标签。 |
| `service.subscription` | `NotificationService` | 提交后读取订阅与内容的当前可见性，决定文章与留言通知对象。 |
| `integration.mail` | `MailSender` | 只负责邮件投递及受理结果，验证码、订阅和通知共用。 |
| `integration.oauth` | `OAuthClient` | 对接已启用平台，兑换授权信息。站点、state、账号和票据归 OAuthService。 |
| `websocket` | `OnlineHandshakeInterceptor` | 握手来源与封禁检查。连接帧归 OnlineWebSocketHandler，在线去重归 OnlineService。 |
| `config` | `WebMvcConfig`、`WebSocketConfig` | 配置公开接口跨域和封禁检查，注册在线握手与消息处理器。 |
| `properties` | `SiteProperties`、`OAuthProperties`、`MailProperties`、`StorageProperties` | 公开站点来源、第三方平台、邮件、存储方式与本地根目录。OSS 专有配置继续使用 AliOssProperties。 |

<a id="input"></a>

## 5　Domain 输入类

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `dto` | `BatchIdsDTO`、`BinaryStatusDTO`、`CatalogQueryDTO`、`EmailDTO`、`IdListDTO`、`TicketDTO` |
| `dto.article` | `AdminArticleQueryDTO`、`ArticleFormDTO`、`ArticleQueryDTO`、`AuthorQueryDTO`、`CategoryDTO`、`LikeDTO`、`PublishStatusDTO`、`RankingQueryDTO`、`TagDTO`、`TagQueryDTO` |
| `dto.auth` | `EmailCodeDTO`、`LoginDTO`、`OAuthAuthorizeDTO`、`OAuthCallbackDTO`、`PasswordClearDTO`、`PasswordSetDTO`、`ProfilePatchDTO`、`RegisterDTO` |
| `dto.discussion` | `AdminCommentQueryDTO`、`AdminMessageQueryDTO`、`CommentCreateDTO`、`ConversationQueryDTO`、`DiscussionQueryDTO`、`MessageCreateDTO`、`MessageReplyDTO`、`MyCommentQueryDTO`、`MyMessageQueryDTO`、`ReviewStatusDTO` |
| `dto.media` | `FileQueryDTO`、`FileUploadDTO`、`MusicFormDTO`、`MusicQueryDTO` |
| `dto.page` | `PageQueryDTO`、`KeywordPageQueryDTO` |
| `dto.site` | `AdminLinkDTO`、`ConfigDTO`、`ExperienceDTO`、`ExperienceQueryDTO`、`LinkApplicationDTO`、`LinkQueryDTO`、`LinkStatusDTO`、`OwnerProfileDTO`、`PublicExperienceQueryDTO`、`SkillDTO`、`SocialDTO` |
| `dto.stats` | `ArticleRankingQueryDTO`、`OnlineTicketDTO`、`PageViewCreateDTO`、`PageViewQueryDTO`、`RefererRankingQueryDTO`、`ReviewQueueQueryDTO`、`StatsQueryDTO`、`VisitorBlockDTO`、`VisitorQueryDTO` |
| `dto.subscription` | `SubscriptionQueryDTO`、`SubscriptionRequestDTO`、`SubscriptionStatusDTO` |
| `dto.system` | `LogQueryDTO`、`MenuCreateDTO`、`MenuOrderDTO`、`MenuUpdateDTO`、`PermissionCreateDTO`、`PermissionQueryDTO`、`PermissionUpdateDTO`、`RoleCreateDTO`、`RolePatchDTO`、`RoleQueryDTO`、`UserCreateDTO`、`UserPatchDTO`、`UserQueryDTO` |

| 场景 | 放置方式 |
| --- | --- |
| 仅路径 ID、单个查询值或 Range | Controller 参数即可。`MultipartFile` 留在 server，`FileUploadDTO` 仅含 `usage, publicImage` |
| 分页 | `PageQueryDTO` 可直接绑定 `page, pageSize`。支持关键词检索的分类和标签请求继承 `KeywordPageQueryDTO`。对话允许省略页码，单独使用 `ConversationQueryDTO` |
| ID 列表 | `BatchIdsDTO` 表示 1～100 个不同 ID，用于批量操作。DELETE 的 `ids` 在入口解析查询串。`IdListDTO` 用于完整排序，无 100 条截断。`MenuOrderDTO` 还包含父级 |
| 状态值 | `BinaryStatusDTO` 用于 0/1。文章发布、发言审核、订阅启停各自使用 1/2 的业务含义。友链 `LinkStatusDTO` 允许 0/1/2 |
| PATCH 与可空表单 | 在对应 DTO 内保留“未提交”和“显式清空”的差异，尤其是 `roleIds, permissionIds, menuIds, email, applicantId`。权限依据实际提交的字段计算 |
| 同一个字段名含义不同 | `ProfilePatchDTO` 改当前账号，`OwnerProfileDTO` 改站长名片。`ReviewStatusDTO` 只收审核目标与结果，不收用户身份或待审状态 |

<a id="output"></a>

## 6　Domain 输出类

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `vo` | `OrderItemVO`、`PublicUserVO` |
| `vo.article` | `ArchiveVO`、`ArticleDetailVO`、`ArticleRowVO`、`ArticleVO`、`AuthorVO`、`CategoryVO`、`HotArticleVO`、`LikeStateVO`、`LikedArticleVO`、`NavigationVO`、`PublicCategoryVO`、`PublicDetailVO`、`PublicTagVO`、`TagVO` |
| `vo.auth` | `AccountVO`、`BindingVO`、`CaptchaVO`、`MobileSessionVO`、`OAuthAuthorizeVO`、`OAuthExchangeVO`、`ProviderVO`、`SessionVO`、`UserVO` |
| `vo.discussion` | `CommentReviewVO`、`CommentVO`、`ConversationVO`、`MessageVO`、`OwnCommentVO`、`OwnMessageVO`、`ReplyTargetVO` |
| `vo.media` | `AdminTrackVO`、`AudioMetadataVO`、`BatchFileResultsVO`、`FileDetailVO`、`FileVO`、`TrackVO` |
| `vo.site` | `AdminLinkVO`、`AdminProfileVO`、`ConfigVO`、`ExperienceVO`、`LinkVO`、`ProfileVO`、`PublicExperienceVO`、`PublicLinkVO`、`PublicSkillVO`、`PublicSocialVO`、`SiteVO`、`SkillVO`、`SocialVO` |
| `vo.stats` | `ArticleMetricVO`、`DashboardVO`、`OnlineTicketVO`、`OverviewVO`、`PreviewVO`、`ProvinceVO`、`PublicStatsVO`、`RefererMetricVO`、`ReviewQueueVO`、`TrackingVO`、`TrendVO`、`ViewVO`、`VisitorVO` |
| `vo.subscription` | `SubscriptionResultVO`、`SubscriptionRowVO`、`SubscriptionVO` |
| `vo.system` | `LogDetailVO`、`LogTypeVO`、`LogVO`、`MenuNodeVO`、`MenuVO`、`PermissionVO`、`RoleSummaryVO`、`RoleVO`、`UserRowVO` |

- `PublicUserVO` 仅公开署名。`UserVO` 给本人，`UserRowVO` 给后台。`PublicCategoryVO, PublicTagVO` 用于文章与导航，导航专有计数留在 `NavigationVO` 的条目内。`RoleSummaryVO` 不包含授权 ID 数组。
- `ConversationVO<T>` 保存根与分页字段，不在 domain 引入数据库 Page 类型。评论用 `CommentReviewVO`，留言用 `OwnMessageVO`。`ReviewQueueVO` 按 `scope, canReview, items` 返回，`items` 的页字段可用内部 `Items` 承载。`PreviewVO` 不含私密原文。
- 单一响应才用的小结构随外层放置，例如 `BatchFileResultsVO.Item`、`DashboardVO.PendingItem`。`SiteVO` 嵌入 `ProfileVO`、`PublicSocialVO` 和公开站点设置。`OrderItemVO` 仅含 ID、名称和顺序。
- `FileDetailVO` 比 `FileVO` 多音频识别结果。`SubscriptionResultVO` 比 `SubscriptionVO` 多本次 `confirmationSent`。`Grants`、数据库实体、文件对象和密码散列都不直接序列化给客户端。

## 7　Mapper 索引

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `mapper` | `ArticleLikeMapper`、`ArticleMapper`、`AudioMetadataMapper`、`CategoryMapper`、`CommentMapper`、`ConfigMapper`、`ExperienceMapper`、`FileMapper`、`FileReferenceMapper`、`FriendLinkMapper`、`MenuMapper`、`MessageMapper`、`MusicMapper`、`OAuthMapper`、`OperationLogMapper`、`OwnerProfileMapper`、`PageViewMapper`、`PermissionMapper`、`RoleMapper`、`SkillMapper`、`SocialMapper`、`StatisticsMapper`、`SubscriptionMapper`、`TagMapper`、`UserMapper`、`VisitorMapper` |

实体和 SQL 文件的逐表归属见[持久化分册](storage.md)。查询只涉及一个服务的临时投影可放在相应 Mapper 的内部 `record` 中。避免给每条 SQL 配置独立的 DTO、VO、转换器三件套。
