# 包树与类清单

[架构导航](README.md) · [控制器](#controllers) · [服务](#services) · [请求](#input) · [响应](#output) · [持久化](storage.md) · [开发与测试检查](changes.md)

本页列目标位置。每个顶层类型对应同名 Java 文件。表中包名相对于 `com.xuan`，例如 `dto.article` 中的 `ArticleFormDTO` 对应 `DriftingLeaves-domain/src/main/java/com/xuan/dto/article/ArticleFormDTO.java`。文中 `Page<T>` 代表分页响应。逐行转换记录的服务返回 MyBatis-Plus 的 `IPage<T>`，分页 JSON 字段保持一致。`Result<T>` 沿用现有 JSON 外层。模型模块不依赖分页库。

## 1　项目物理目录

```text
DriftingLeavesBackend/
├── pom.xml
├── db/init/                                  空库初始化脚本，仅加入测试类路径
├── docs/api/                                 接口总览和七份业务分册
├── docs/architecture/                        本图、分册和离线检索
├── DriftingLeaves-common/
│   └── src/
│       └── main/java/com/xuan/
│           ├── enumeration/                    审计操作类型
│           ├── exception/  result/             业务异常和统一响应
│           └── utils/                         不做业务决策的工具
├── DriftingLeaves-domain/
│   └── src/main/java/com/xuan/
│       ├── dto/                               请求和参数校验
│       │   ├── page/                          分页参数
│       │   ├── auth/  article/  discussion/  subscription/
│       │   └── media/  site/  stats/  system/
│       ├── model/                             内部模型，按 discussion、media、stats、system 分包
│       ├── validation/                        DecimalId 校验十进制 ID 字符串
│       ├── entity/                            现有 30 个表实体
│       │   ├── article/  interaction/  media/  site/
│       │   ├── stats/  subscription/  system/
│       │   └── base/                          BaseEntity
│       └── vo/                                出站字段，业务包与 dto 对齐
│           ├── auth/  article/  discussion/  subscription/
│           └── media/  site/  stats/  system/
└── DriftingLeaves-server/
    └── src/
        ├── main/java/com/xuan/
        │   ├── DriftingLeavesApplication.java
        │   ├── assembler/discussion/          对话分页、署名与摘要组装
        │   ├── audit/                         审计快照采集及输出过滤
        │   ├── binder/  constant/             MVC 参数绑定、缓存名称与心跳超时
        │   ├── event/  listener/              文章及留言事务提交后处理
        │   ├── json/                          序列化、反序列化、Mixin 和站点配置编解码
        │   ├── processor/markdown/           正文字数、展示 HTML 和附件引用提取
        │   ├── model/media/  processor/media/ 上传文件、图片和音频附件处理
        │   ├── time/                          接口时间格式与统计区间计算
        │   ├── config/  properties/           框架配置、属性绑定
        │   ├── annotation/  aspect/            审计与限流
        │   ├── security/
        │   │   ├── session/  authorization/
        │   │   └── cache/  model/  password/
        │   ├── controller/
        │   │   ├── auth/  me/  blog/           认证、本人、前台
        │   │   └── admin/  site/  analytics/   管理、公开资料、采集
        │   ├── handler/                        全局异常、字段自动填充、在线消息处理
        │   ├── interceptor/                    会话、公开封禁、404 统计和在线握手
        │   ├── resolver/                       站点来源识别与页面路径校验
        │   ├── validator/
        │   │   ├── article/                   公开文章查询条件
        │   │   ├── media/                     文件上传和音频格式校验
        │   │   ├── site/                      社交和技能图标校验
        │   │   └── system/                    菜单表单及父子关系校验
        │   ├── service/
        │   │   ├── auth/                     IAuthService 等业务接口
        │   │   │   └── impl/                  AuthServiceImpl 等实现类
        │   │   ├── article/  media/  site/  stats/  subscription/  system/  各自包含 impl/
        │   │   └── discussion/  评论、留言审核和对话定位
        │   ├── integration/
        │   │   └── audio/ geo/ mail/ oss/ oauth/   音频、IP、邮件、对象存储及第三方平台通信
        │   └── mapper/                         MyBatis 接口，按主实体的业务包划分
        ├── main/resources/
        │   ├── geo/                            IPv4 和 IPv6 离线地址库
        │   ├── mapper/                         复杂查询或批量写入的 XML
        │   ├── lua/                            consume-code、not-found、token-bucket 脚本
        │   ├── application.yml
        │   └── logback-spring.xml
        └── test/java/com/xuan/                 按被测包放置，InfrastructureTest 在根包
```

## 2　公共能力和框架接入

`controller.HealthController` 提供应用存活检查 `GET /api/health`，不依赖业务表或缓存。

**DriftingLeaves-common**　以下都是已有类。`LikeUtil.escape` 处理 SQL LIKE 的通配符，文章点赞在 `IArticleLikeService`。`Result.FieldError` 沿用内部类。公共异常只携带可展示的信息和错误分类，HTTP 映射由 server 的 `handler.GlobalExceptionHandler` 集中完成。

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `enumeration` | `OperationType` |
| `exception` | `AuthException`、`BaseException`、`RateLimitException` |
| `result` | `Result` |
| `utils` | `EmailUtil`、`IdUtil`、`LikeUtil`、`UrlUtil` |

**DriftingLeaves-server**　入口保留在包根 `DriftingLeavesApplication`，下表含现有类和待补的接入点。框架处理器统一放在本模块的 `handler` 包。`OperationLogAspect` 记录操作人并委托 `OperationLogCollector` 采集审计参数。`IOperationLogService` 异步写入、查询和清理日志，`OperationLogFormatter` 按允许清单筛选展示字段和错误码。`RateLimitAspect` 复用 `IRateLimitService` 和原 Lua 脚本。

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `annotation` | `OperationLog`、`RateLimit` |
| `aspect` | `OperationLogAspect`、`RateLimitAspect` |
| `audit` | `OperationLogCollector`、`OperationLogFormatter` |
| `binder` | `DecimalIdBinder` |
| `constant` | `CacheNames`、`OnlineConstants` |
| `json.mixin` | `PageMixin`、`UserPatchMixin` |
| `json.serializer` | `IdListSerializer`、`ResponseNumberModifier` |
| `json.deserializer` | `EmailCodeDeserializer`、`TimeDeserializer` |
| `json.site` | `SiteConfigCodec` |
| `time`、`time.stats` | `ApiTimeFormats`、`StatisticsCalendar` |
| `config` | `Ip2RegionConfig`、`JacksonConfig`、`MybatisPlusConfig`、`OssConfig`、`RedisConfig`、`SaTokenConfig`、`TimeConfig`、`WebMvcConfig`、`WebSocketConfig` |
| `handler` | `GlobalExceptionHandler`、`MyMetaObjectHandler`、`OnlineWebSocketHandler` |
| `integration.audio` | `AudioTagReader` |
| `integration.geo` | `IpRegionResolver` | 由 `Ip2RegionConfig` 装配，读取容器识别的客户端地址并离线查询归属地 |
| `integration.mail` | `MailSender` |
| `integration.oss` | `AliOssClient` |
| `integration.oauth` | `OAuthClient` |
| `interceptor` | `SessionInterceptor`、`AccessBlockInterceptor`、`NotFoundInterceptor`、`OnlineHandshakeInterceptor` |
| `resolver` | [`SiteOriginResolver`](../../DriftingLeaves-server/src/main/java/com/xuan/resolver/SiteOriginResolver.java) |
| `security` | `SecurityConst` |
| `properties` | `AliOssProperties`、`MailProperties`、`OAuthProperties`、`SiteProperties`、`StorageProperties` |
| `security.authorization` | `AdminGuard`、`LoginMethodGuard`、`RequestAccessGuard`、`SaTokenAuthorization` |
| `security.cache` | `SaTokenGrantCache` |
| `security.model` | `DataScope`、`Grants` |
| `security.session` | `SessionClient`、`SessionCredentials` |
| `security.password` | `PasswordHasher` |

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
- 限流由切面处理。文件、跳转和 XML 由对应入口输出，WebSocket 握手由 `OnlineHandshakeInterceptor` 校验，消息帧由 `OnlineWebSocketHandler` 处理。无需按 Web、Android 重写 Controller。

<a id="services"></a>

## 4　Service 按业务分包

调用方通过构造器注入 `service.<业务包>.IXxxService`。业务代码写在同一业务包下的 `impl.XxxServiceImpl`，由实现类声明 `@Service`、事务、缓存和异步注解。接口和实现类的公开方法均使用中文 Javadoc 说明用途、参数和返回值。实现类用中文注释说明关键步骤。

### 已实现的服务

服务接口只声明业务方法。实现类通过构造器注入各表的 Mapper，使用 MyBatis-Plus 提供的单表读写方法。详见[数据读写约定](storage.md)。

| 职责 | 接口包 | 接口 | 同包 impl 下的实现类 |
| --- | --- | --- | --- |
| 后台订阅 | `service.subscription` | [ISubscriptionService](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/ISubscriptionService.java) | [SubscriptionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/SubscriptionServiceImpl.java) |
| 公开文章列表、详情和导航 | `service.article` | [IArticleReadService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/IArticleReadService.java) | [ArticleReadServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleReadServiceImpl.java) |
| 文章和回收站 | `service.article` | [IArticleService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/IArticleService.java) | [ArticleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleServiceImpl.java) |
| 评论审核 | `service.discussion` | [ICommentService](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/ICommentService.java) | [CommentServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/impl/CommentServiceImpl.java) |
| 留言审核与回复 | `service.discussion` | [IMessageService](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/IMessageService.java) | [MessageServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/impl/MessageServiceImpl.java) |
| 留言会话关系 | `service.discussion` | [IMessageThreadService](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/IMessageThreadService.java) | [MessageThreadServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/impl/MessageThreadServiceImpl.java) |
| 工作台和待审队列 | `service.stats` | [IDashboardService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IDashboardService.java) | [DashboardServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/DashboardServiceImpl.java) |
| 文章首发与留言提交后通知 | `service.subscription` | [INotificationService](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/INotificationService.java) | [NotificationServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/NotificationServiceImpl.java) |
| 后台曲库 | `service.media` | [IMusicService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IMusicService.java) | [MusicServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MusicServiceImpl.java) |
| 分类 | `service.article` | [ICategoryService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/ICategoryService.java) | [CategoryServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/CategoryServiceImpl.java) |
| 标签 | `service.article` | [ITagService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/ITagService.java) | [TagServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/TagServiceImpl.java) |
| 网页授权与绑定 | `service.auth` | [IOAuthService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IOAuthService.java) | [OAuthServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/OAuthServiceImpl.java) |
| 第三方身份绑定与解绑 | `service.auth` | [IOAuthBindingService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IOAuthBindingService.java) | [OAuthBindingServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/OAuthBindingServiceImpl.java) |
| 本人资料、密码和两种邮箱换绑 | `service.auth` | [IAccountService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IAccountService.java) | [AccountServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/AccountServiceImpl.java) |
| 登录认证 | `service.auth` | [IAuthService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IAuthService.java) | [AuthServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/AuthServiceImpl.java) |
| 验证码 | `service.auth` | [ICaptchaService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/ICaptchaService.java) | [CaptchaServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/CaptchaServiceImpl.java) |
| 登录、手机会话与强制退出 | `service.auth` | [ISessionService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/ISessionService.java) | [SessionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/SessionServiceImpl.java) |
| 站点与互动配置 | `service.site` | [IConfigService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IConfigService.java) | [ConfigServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ConfigServiceImpl.java) |
| 站长名片 | `service.site` | [IOwnerProfileService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IOwnerProfileService.java) | [OwnerProfileServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/OwnerProfileServiceImpl.java) |
| 社交链接 | `service.site` | [ISocialService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISocialService.java) | [SocialServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SocialServiceImpl.java) |
| 后台友链与审核 | `service.site` | [IFriendLinkService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IFriendLinkService.java) | [FriendLinkServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/FriendLinkServiceImpl.java) |
| 简历经历 | `service.site` | [IExperienceService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IExperienceService.java) | [ExperienceServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ExperienceServiceImpl.java) |
| 三站公共资料 | `service.site` | [ISiteService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISiteService.java) | [SiteServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SiteServiceImpl.java) |
| 简历技能 | `service.site` | [ISkillService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISkillService.java) | [SkillServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SkillServiceImpl.java) |
| 页面浏览采集 | `service.stats` | [IAnalyticsService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IAnalyticsService.java) | [AnalyticsServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/AnalyticsServiceImpl.java) |
| 访客查询与清理 | `service.stats` | [IVisitorService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IVisitorService.java) | [VisitorServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/VisitorServiceImpl.java) |
| 浏览明细与清理 | `service.stats` | [IPageViewService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IPageViewService.java) | [PageViewServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/PageViewServiceImpl.java) |
| 后台统计报表 | `service.stats` | [IStatisticsService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IStatisticsService.java) | [StatisticsServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/StatisticsServiceImpl.java) |
| 站点访问限制 | `service.stats` | [IBlockService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IBlockService.java) | [BlockServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/BlockServiceImpl.java) |
| 三站在线统计 | `service.stats` | [IOnlineService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IOnlineService.java) | [OnlineServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/OnlineServiceImpl.java) |
| 权限字典 | `service.system` | [IPermissionService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IPermissionService.java) | [PermissionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/PermissionServiceImpl.java) |
| 菜单树与同级排序 | `service.system` | [IMenuService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IMenuService.java) | [MenuServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/MenuServiceImpl.java) |
| 角色与权限分配 | `service.system` | [IRoleService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IRoleService.java) | [RoleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RoleServiceImpl.java) |
| 账号资料、分配角色、批量启停与删除 | `service.system` | [IUserService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IUserService.java) | [UserServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/UserServiceImpl.java) |
| 原文件预览与公开展示图 | `service.media` | [IFileReadService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileReadService.java) | [FileReadServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileReadServiceImpl.java) |
| 音频解析与默认值 | `service.media` | [IAudioMetadataService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IAudioMetadataService.java) | [AudioMetadataServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/AudioMetadataServiceImpl.java) |
| 文件库、上传和删除 | `service.media` | [IFileService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileService.java) | [FileServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileServiceImpl.java) |
| 媒体引用校验与定位 | `service.media` | [IMediaReferenceService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IMediaReferenceService.java) | [MediaReferenceServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MediaReferenceServiceImpl.java) |
| 文件存储与失败清理 | `service.media` | [IFileStorageService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileStorageService.java) | [FileStorageServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileStorageServiceImpl.java) |
| 后台操作日志 | `service.system` | [IOperationLogService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IOperationLogService.java) | [OperationLogServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java) |
| 请求限流 | `service.system` | [IRateLimitService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IRateLimitService.java) | [RateLimitServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RateLimitServiceImpl.java) |

个人中心用 [LoginMethodGuard](../../DriftingLeaves-server/src/main/java/com/xuan/security/authorization/LoginMethodGuard.java) 检查近期认证和剩余登录方式。[OAuthBindingServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/OAuthBindingServiceImpl.java) 负责绑定读写事务。平台通信见 [OAuthClient](../../DriftingLeaves-server/src/main/java/com/xuan/integration/oauth/OAuthClient.java)，配置见 [OAuthProperties](../../DriftingLeaves-server/src/main/java/com/xuan/properties/OAuthProperties.java)。

站点管理服务复用 [SaTokenAuthorization](../../DriftingLeaves-server/src/main/java/com/xuan/security/authorization/SaTokenAuthorization.java) 复核操作权限和范围。社交和技能由 [SiteIconValidator](../../DriftingLeaves-server/src/main/java/com/xuan/validator/site/SiteIconValidator.java) 核对图标键或展示图。[SiteConfigCodec](../../DriftingLeaves-server/src/main/java/com/xuan/json/site/SiteConfigCodec.java) 负责配置表 JSON 的读写和建站日期转换。友链仅实现后台维护，公开读取与本人申请待接入。

### 规划中的服务和协作类

业务分册用接口名定位服务。尚未开发的功能仅列目标类型，后续实现放入对应业务包的 `impl` 子包。已存在服务的规划方法仍以实际接入进度为准。

| 业务包 | 待实现的服务接口 | 其他协作类型 |
| --- | --- | --- |
| `service.article` | `IArticleLikeService` | 复用已有的 `validator.article.ArticleVisibility` |
| `service.subscription` | `IFeedService` | — |

| 业务包 | 负责的决定 |
| --- | --- |
| `service.auth` | 登录、验证码、本人资料、会话和 OAuth。后台设备管理复用 ISessionService，账号资料维护走 system。 |
| `service.article` | 前台读、写作、分类、标签、点赞和公开判定。 |
| `service.discussion` | 评论与留言各自处理审核和可见性，复用树操作。`IMessageThreadService` 批量查询留言关系。 |
| `service.subscription` | 本人和后台订阅、RSS、地图、通知。 |
| `service.media` | 附件、受限读取、音频识别、曲库和存储。 |
| `service.site` | 站点配置、站长名片、三站资料、简历、友链。 |
| `service.stats` | 采集、报表、访客、在线人数和待审摘要。 |
| `service.system` | 账号管理、数据库角色与权限菜单、操作审计和请求限流。 |

`IFileService` 负责文件记录，`IFileStorageService` 负责本地或 OSS 读写、上传失败清理和删除清理。仅供本服务使用的处理逻辑保留为实现类的私有方法。

| 包 | 协作类 | 职责 |
| --- | --- | --- |
| `security.session` | `SessionCredentials` | 处理两站 Cookie、移动 Bearer 和统计身份，复用预期账号校验。 |
| `security.cache` | `SaTokenGrantCache` | 按账号复用本次请求的 MySQL 授权，事务提交后撤销单台手机或全部终端。 |
| `security` | `SecurityConst` | 维护 86 个内置防删码、18 个恢复必需码和 7 个注册允许码。实际授权按数据库关系计算。 |
| `security.authorization` | `AdminGuard` | 账号、角色和权限字典写入后，按事务可见的整批结果检查同一启用账号能否通过 ALL 角色获得全部 18 项恢复权限。操作权限由 Sa-Token 检查。 |
| `security.password` | `PasswordHasher` | 登录、后台新增与本人改密共用字符数、字节数限制和 BCrypt 校验或散列。 |
| `validator.article` | [ArticleVisibility](../../DriftingLeaves-server/src/main/java/com/xuan/validator/article/ArticleVisibility.java) | 公开读取、浏览采集与首发通知复用单表公开条件。联表查询与阅读量更新共用 ArticleMapper.xml 的 publicArticle 片段。 |
| `event.article`、`listener.article` | `ArticleChangedEvent`、`ArticleChangedListener` | 文章和评论数共用提交后缓存失效，只有文章首次公开发布才通知订阅者。 |
| `event.discussion`、`listener.discussion` | `MessageRepliedEvent`、`MessageNotificationListener` | 留言变更提交后才投递回复通知，回滚时不触发。 |
| `assembler.discussion` | `ConversationAssembler`、`ReviewAssembler` | 定位目标回复页、按原顺序组装根和分页详情，填充署名标记与摘要。 |
| `model.discussion` | `DiscussionTree` | 父链、根定位、子树收集和有序回复 ID。私密性与审核条件仍由调用者提供。 |
| `integration.audio` | [AudioTagReader](../../DriftingLeaves-server/src/main/java/com/xuan/integration/audio/AudioTagReader.java) | 从临时副本读取内嵌标签和时长，封面与歌词交给 `AudioAttachmentProcessor`。 |
| `validator.system` | [MenuValidator](../../DriftingLeaves-server/src/main/java/com/xuan/validator/system/MenuValidator.java) | 菜单编辑和角色授权共用父子类型规则。表单与菜单树校验使用传入的数据，数据库查询和权限检查由服务负责。 |
| `service.media.impl` | `MediaReferenceServiceImpl` | 校验文章与曲目的地址、文件权限、用途和存储对象。 |
| `processor.markdown` | [MarkdownProcessor](../../DriftingLeaves-server/src/main/java/com/xuan/processor/markdown/MarkdownProcessor.java)、[ArticleWordCounter](../../DriftingLeaves-server/src/main/java/com/xuan/processor/markdown/ArticleWordCounter.java) | 共用解析配置，区分文章计数、附件引用和两套展示白名单。 |
| `processor.media` | `ImageProcessor`、`AudioAttachmentProcessor` | 解码压缩图片、提取并校验歌词和封面。 |
| `validator.site` | `SiteIconValidator` | 校验社交和技能图标。 |
| `validator.media` | `FileUploadValidator`、`AudioFormatValidator` | 校验上传文件的用途、大小和内容，音频按容器或帧检查。 |
| `service.subscription` | `INotificationService` | 提交后复查公开文章或留言父链与订阅，只发送有效通知。 |
| `integration.geo` | `IpRegionResolver` | 由 `Ip2RegionConfig` 装配，读取容器识别的客户端地址并离线查询归属地 |
| `integration.mail` | `MailSender` | 只负责邮件投递及受理结果，验证码、订阅和通知共用。 |
| `integration.oss` | `AliOssClient` | 复用 OSS SDK 客户端，流式写入分区，设置对象权限，分段读取并清理对象。 |
| `resolver` | `SiteOriginResolver` | 识别公开站点和会话来源，校验页面路径。 |
| `interceptor` | `SessionInterceptor`、`AccessBlockInterceptor`、`NotFoundInterceptor` | 绑定会话并核对写入账号，业务请求检查自动封禁，公开接口另查手动封禁，未匹配路由单独计数。 |
| `integration.oauth` | `OAuthClient` | 对接已启用平台，兑换授权信息。站点、state、账号和票据归 IOAuthService。 |
| `interceptor` | `OnlineHandshakeInterceptor` | 校验握手来源、封禁状态和请求频率。 |
| `handler` | `GlobalExceptionHandler` | 将业务异常、参数校验、鉴权和数据库异常映射为 HTTP 状态、响应头及统一错误体。 |
| `handler` | `MyMetaObjectHandler` | 使用数据库时钟填充创建和更新时间。 |
| `handler` | `OnlineWebSocketHandler` | 处理入场、心跳和断开，在线去重归 IOnlineService。 |
| `config` | `WebMvcConfig`、`WebSocketConfig` | 配置公开接口跨域和封禁检查，注册在线握手与消息处理器。 |
| `properties` | `SiteProperties`、`OAuthProperties`、`MailProperties`、`StorageProperties` | 公开站点来源、第三方平台、邮件、存储方式与本地根目录。OSS 专有配置继续使用 AliOssProperties。 |

### 内部模型

跨类共享的数据结构按业务放在 `model`，不通过 Controller 直接返回。仅依赖 JDK 和已有实体的模型归 domain，依赖上传框架的 `ValidatedFile` 留在 server。

| 模块 | 包 | 类型 |
| --- | --- | --- |
| domain | `model.discussion` | `DiscussionTree` |
| domain | `model.media` | `ParsedAudio`、`AudioAttachment` |
| domain | `model.stats` | `StatsRange`、`OnlineConnection`、`OnlineCounts` |
| domain | `model.system` | `GrantRow` |
| server | `model.media` | `ValidatedFile` |

<a id="input"></a>

## 5　Domain 输入类

| Java 包（省略 `com.xuan.`） | 顶层类、接口或枚举 |
| --- | --- |
| `dto` | `BatchIdsDTO`、`BinaryStatusDTO`、`CatalogQueryDTO`、`EmailDTO`、`IdListDTO`、`TicketDTO` |
| `dto.article` | `AdminArticleQueryDTO`、`ArticleFormDTO`、`ArticleQueryDTO`、`AuthorQueryDTO`、`CategoryAddDTO`、`CategoryDTO`、`CategoryPageQueryDTO`、`LikeDTO`、`PublishStatusDTO`、`RankingQueryDTO`、`TagDTO`、`TagPageQueryDTO` |
| `dto.auth` | `EmailCodeDTO`、`LoginDTO`、`OAuthAuthorizeDTO`、`OAuthCallbackDTO`、`PasswordClearDTO`、`PasswordSetDTO`、`ProfileFieldsDTO`、`ProfilePatchDTO`、`TicketDTO`、`RegisterDTO`（规划） |
| `dto.discussion` | `AdminCommentQueryDTO`、`AdminMessageQueryDTO`、`CommentCreateDTO`、`ConversationQueryDTO`、`DiscussionQueryDTO`、`MessageCreateDTO`、`MessageReplyDTO`、`MyCommentQueryDTO`、`MyMessageQueryDTO`、`ReviewStatusDTO` |
| `dto.media` | `FileQueryDTO`、`FileUploadDTO`、`MusicFormDTO`、`MusicQueryDTO` |
| `dto.page` | `PageQueryDTO`、`KeywordPageQueryDTO` |
| `dto.site` | `AdminLinkDTO`、`ConfigDTO`、`ExperienceDTO`、`ExperienceQueryDTO`、`LinkApplicationDTO`、`LinkQueryDTO`、`LinkStatusDTO`、`OwnerProfileDTO`、`PublicExperienceQueryDTO`、`SkillDTO`、`SocialDTO` |
| `dto.stats` | `ArticleRankingQueryDTO`、`OnlineTicketDTO`、`PageViewCreateDTO`、`PageViewQueryDTO`、`RefererRankingQueryDTO`、`ReviewQueueQueryDTO`、`StatsDateQueryDTO`、`StatsQueryDTO`、`VisitorBlockDTO`、`VisitorQueryDTO` |
| `dto.subscription` | `SubscriptionQueryDTO`、`SubscriptionRequestDTO`、`SubscriptionStatusDTO` |
| `dto.system` | `LogQueryDTO`、`MenuCreateDTO`、`MenuOrderDTO`、`MenuUpdateDTO`、`PermissionCreateDTO`、`PermissionQueryDTO`、`PermissionUpdateDTO`、`RoleCreateDTO`、`RolePatchDTO`、`RoleQueryDTO`、`UserCreateDTO`、`UserFormDTO`、`UserPatchDTO`、`UserQueryDTO` |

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
| `vo.article` | `ArchiveVO`、`ArticleDetailVO`、`ArticleLinkVO`、`ArticleRowVO`、`ArticleVO`、`AuthorVO`、`CategorySortVO`、`CategoryVO`、`HotArticleVO`、`LikeStateVO`、`LikedArticleVO`、`NavigationVO`、`PublicCategoryVO`、`PublicDetailVO`、`PublicTagVO`、`TagVO` |
| `vo.auth` | `AccountVO`、`BindingVO`、`CaptchaVO`、`MobileSessionVO`、`OAuthAuthorizeVO`、`OAuthExchangeVO`、`ProviderVO`、`SessionVO`、`UserVO` |
| `vo.discussion` | `ReviewVO`、`CommentReviewVO`、`CommentVO`、`ConversationVO`、`MessageVO`、`OwnCommentVO`、`OwnMessageVO`、`ReplyTargetVO` |
| `vo.media` | `AdminTrackVO`、`AudioMetadataVO`、`BatchFileResultsVO`、`FileDetailVO`、`FileVO`、`TrackVO` |
| `vo.site` | `AdminLinkVO`、`AdminProfileVO`、`ConfigVO`、`ExperienceVO`、`LinkVO`、`ProfileVO`、`PublicExperienceVO`、`PublicLinkVO`、`PublicSkillVO`、`PublicSocialVO`、`SiteVO`、`SkillVO`、`SocialVO` |
| `vo.stats` | `ArticleMetricVO`、`DashboardVO`、`OnlineTicketVO`、`OverviewVO`、`PreviewVO`、`ProvinceVO`、`PublicStatsVO`、`RefererMetricVO`、`ReviewQueueVO`、`TrackingVO`、`TrendVO`、`ViewVO`、`VisitorVO` |
| `vo.subscription` | `SubscriptionResultVO`、`SubscriptionRowVO`、`SubscriptionVO` |
| `vo.system` | `LogDetailVO`、`LogTypeVO`、`LogVO`、`MenuNodeVO`、`MenuVO`、`PermissionVO`、`RoleSummaryVO`、`RoleVO`、`UserRowVO` |

- `PublicUserVO` 仅公开署名。`UserVO` 给本人，`UserRowVO` 给后台。`PublicCategoryVO, PublicTagVO` 用于文章与导航，导航专有计数留在 `NavigationVO` 的条目内。`RoleSummaryVO` 不包含授权 ID 数组。
- `ConversationVO<T>` 保存根与分页字段，不在 domain 引入数据库 Page 类型。评论用 `CommentReviewVO`，留言用 `OwnMessageVO`。`ReviewQueueVO` 按 `scope, canReview, items` 返回，`items` 的页字段可用内部 `Items` 承载。`PreviewVO` 不含私密原文。
- 单一响应才用的小结构随外层放置，例如 `BatchFileResultsVO.Item`、`DashboardVO.PendingItem`。`SiteVO` 嵌入 `ProfileVO`、`PublicSocialVO` 和公开站点设置。`OrderItemVO` 仅含 ID、名称和顺序。
- `FileDetailVO` 比 `FileVO` 多音频识别结果。`SubscriptionResultVO` 比 `SubscriptionVO` 多本次 `confirmationSent`。`Grants`、数据库实体、文件对象和密码散列都不直接序列化给客户端。

<a id="mapper-index"></a>

## 7　实体和 Mapper 索引

业务包位于 `entity` 和 `mapper` 下。表中列出现有类，工作台和报表通过 [StatisticsCalendar](../../DriftingLeaves-server/src/main/java/com/xuan/time/stats/StatisticsCalendar.java) 计算日期范围。跨表统计和 UTC 区间 `model.stats.StatsRange` 见[持久化分册](storage.md)。

| 业务包 | 实体 | Mapper 接口 |
| --- | --- | --- |
| `article` | `BlogArticle`、`BlogArticleContent`、`BlogArticleLike`、`BlogArticleTag`、`BlogCategory`、`BlogTag` | `ArticleContentMapper`、`ArticleLikeMapper`、`ArticleMapper`、`ArticleTagMapper`、`CategoryMapper`、`TagMapper` |
| `interaction` | `BlogComment`、`BlogMessage` | `CommentMapper`、`MessageMapper` |
| `media` | `BlogAudioMetadata`、`BlogFile`、`BlogMusic` | `AudioMetadataMapper`、`FileMapper`、`MusicMapper` |
| `site` | `BlogFriendLink`、`BlogFriendLinkQuota`、`BlogSiteConfig`、`CvExperience`、`CvSkill`、`HomeSocialLink`、`SiteOwnerProfile` | `ConfigMapper`、`ExperienceMapper`、`FriendLinkMapper`、`FriendLinkQuotaMapper`、`OwnerProfileMapper`、`SkillMapper`、`SocialMapper` |
| `subscription` | `BlogRssSubscription` | `SubscriptionMapper` |
| `stats` | `BlogPageView`、`BlogVisitor` | `PageViewMapper`、`VisitorMapper`、`StatisticsMapper` |
| `system` | `SysMenu`、`SysOperationLog`、`SysPermission`、`SysRole`、`SysRoleMenu`、`SysRolePermission`、`SysUser`、`SysUserOAuth`、`SysUserRole` | `MenuMapper`、`OAuthMapper`、`OperationLogMapper`、`PermissionMapper`、`RoleMapper`、`RoleMenuMapper`、`RolePermissionMapper`、`UserMapper`、`UserRoleMapper` |

实体和 SQL 文件的逐表归属见[持久化分册](storage.md)。Mapper 接口只定义数据访问操作。`UserMapper.pageUsers` 直接查询 `UserRowVO`，由服务批量填充角色。密码字段只映射是否已设置。数据类使用普通类、私有字段和中文字段注释，优先使用 Lombok `@Data`。依赖字段按类型和用途命名，例如 `StorageProperties storageProperties`、`IFileStorageService fileStorageService`。
