# 包树与类清单

[架构导航](README.md) · [控制器](#controllers) · [服务](#services) · [请求](#input) · [响应](#output) · [持久化](storage.md) · [开发与测试检查](changes.md)

包名均相对于 `com.xuan`。下表按现有源码列出，规划中的接口见[业务分册](README.md)。常规改动从对应的 Controller、Service 和 Mapper 入手，表单与返回字段到 domain 查找。

## 1　项目物理目录

```text
DriftingLeavesBackend/
├── DriftingLeaves-common/src/
│   ├── main/java/com/xuan/
│   │   ├── annotation/  constant/  enumeration/  共用注解、常量和枚举
│   │   └── exception/  result/  utils/           异常、统一响应和工具
│   └── test/java/com/xuan/utils/             工具测试
├── DriftingLeaves-domain/src/main/java/com/xuan/
│   ├── dto/  vo/                             请求和响应
│   ├── entity/                               表实体和 BaseEntity
│   └── model/                                业务内部模型和事件数据
├── DriftingLeaves-server/src/
│   ├── main/java/com/xuan/
│   │   ├── DriftingLeavesApplication.java
│   │   ├── controller/                       按访问入口
│   │   ├── service/                          按业务，接口和 impl 实现
│   │   ├── mapper/                           按主实体的业务包
│   │   ├── config/                           框架装配和 properties 属性绑定
│   │   ├── aspect/  interceptor/  handler/    切面、拦截器、上传和框架回调
│   │   ├── security/  listener/               授权和事务监听
│   │   ├── assembler/                        响应组装
│   │   └── integration/                      外部接入与音频解析
│   ├── main/resources/                       mapper XML、Lua、地址库和配置
│   └── test/java/com/xuan/                   按被测包组织
├── db/init/                                  空库初始化脚本
└── docs/                                     API 契约和架构索引
```

## 2　公共能力和框架接入

**DriftingLeaves-common** 提供通用规则。`DecimalId` 和 `IdUtil` 共用十进制 ID 写法，`IdUtil.isCompleteOrder` 用于完整排序。

| Java 包 | 顶层类、接口或枚举 |
| --- | --- |
| `annotation` | `DecimalId`、`OperationLog`、`RateLimit` |
| `constant` | `CacheNames`、`OnlineConstants`、`SecurityConst` |
| `enumeration` | `DataScope`、`OperationType`、`SessionClient` |
| `exception` | `AuthException`、`BaseException`、`RateLimitException` |
| `result` | `Result` |
| `utils` | `AudioUtil`、`EmailUtil`、`IdUtil`、`IpUtil`、`LikeUtil`、`MarkdownUtil`、`UrlUtil` |

**DriftingLeaves-server** 负责 Spring 装配和运行时处理。`OperationLogAspect` 采集允许的字段，`OperationLogFormatter` 向查询端展示允许公开的摘要和详情。`RateLimitAspect` 调用 `IRateLimitService`。

| Java 包 | 顶层类、接口或枚举 |
| --- | --- |
| `aspect` | `OperationLogAspect`、`RateLimitAspect` |
| `assembler` | `OperationLogFormatter`、`ReviewAssembler` |
| `config` | `ApiTimeFormats`、`AppConfig`、`JacksonConfig`、`OssConfig`、`RedisConfig`、`WebMvcConfig` |
| `config.properties` | `AliOssProperties`、`OAuthProperties`、`SiteProperties`、`StorageProperties` |
| `handler` | `DecimalIdBinder`、`FileUploadHandler`、`GlobalExceptionHandler`、`MyMetaObjectHandler`、`OnlineWebSocketHandler` |
| `integration` | `AliOssClient`、`AudioParser`、`MailSender`、`OAuthClient` |
| `interceptor` | `AccessBlockInterceptor`、`OnlineHandshakeInterceptor`、`SessionInterceptor` |
| `listener` | `NotificationListener` |
| `security` | `PasswordHasher`、`SaTokenAuthorization`、`SessionCredentials`、`SiteOriginResolver` |

<a id="controllers"></a>

## 3　Controller 按入口分包

| Java 包 | 顶层类、接口或枚举 |
| --- | --- |
| `controller` | `HealthController` |
| `controller.admin` | `AdminArticleController`、`AdminCategoryController`、`AdminCommentController`、`AdminDashboardController`、`AdminExperienceController`、`AdminFileController`、`AdminLinkController`、`AdminLogController`、`AdminMenuController`、`AdminMessageController`、`AdminMusicController`、`AdminPermissionController`、`AdminRoleController`、`AdminSiteController`、`AdminSkillController`、`AdminSocialController`、`AdminStatisticsController`、`AdminSubscriptionController`、`AdminTagController`、`AdminUserController`、`AdminVisitorController` |
| `controller.analytics` | `AnalyticsController` |
| `controller.auth` | `AuthController`、`OAuthController` |
| `controller.blog` | `ArticleController`、`FileContentController` |
| `controller.me` | `MeController` |
| `controller.site` | `CvController`、`SiteController` |

管理网页和 Android 共用 `controller.admin`。本人资料在 `controller.me`，采集与在线票据在 `controller.analytics`。`HealthController` 提供 `GET /api/health`，无需访问业务表和缓存。

<a id="services"></a>

## 4　Service 按业务分包

调用方通过构造器注入 `service.<业务包>.IXxxService`。业务代码写在同一业务包下的 `impl.XxxServiceImpl`，由实现类声明 `@Service`、事务、缓存和异步注解。接口用中文 Javadoc 说明用途、参数和返回值，实现继承接口说明，补充关键步骤和私有方法的注释。

### 已实现的服务

服务接口只声明业务方法。实现类通过构造器注入各表的 Mapper，使用 MyBatis-Plus 提供的单表读写方法。详见[数据读写约定](storage.md)。

| 职责 | 接口包 | 接口 | 同包 impl 下的实现类 |
| --- | --- | --- | --- |
| 订阅管理、文章首发与留言通知 | `service.subscription` | [ISubscriptionService](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/ISubscriptionService.java) | [SubscriptionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/SubscriptionServiceImpl.java) |
| 公开阅读、文章和回收站 | `service.article` | [IArticleService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/IArticleService.java) | [ArticleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleServiceImpl.java) |
| 评论审核 | `service.discussion` | [ICommentService](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/ICommentService.java) | [CommentServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/impl/CommentServiceImpl.java) |
| 留言审核、回复与会话查询 | `service.discussion` | [IMessageService](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/IMessageService.java) | [MessageServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/discussion/impl/MessageServiceImpl.java) |
| 后台曲库 | `service.media` | [IMusicService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IMusicService.java) | [MusicServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MusicServiceImpl.java) |
| 分类 | `service.article` | [ICategoryService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/ICategoryService.java) | [CategoryServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/CategoryServiceImpl.java) |
| 标签 | `service.article` | [ITagService](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/ITagService.java) | [TagServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/TagServiceImpl.java) |
| 网页授权与绑定 | `service.auth` | [IOAuthService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IOAuthService.java) | [OAuthServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/OAuthServiceImpl.java) |
| 本人资料、密码、邮箱与平台绑定 | `service.auth` | [IAccountService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IAccountService.java) | [AccountServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/AccountServiceImpl.java) |
| 登录认证、设备会话和强制退出 | `service.auth` | [IAuthService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/IAuthService.java) | [AuthServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/AuthServiceImpl.java) |
| 验证码 | `service.auth` | [ICaptchaService](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/ICaptchaService.java) | [CaptchaServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/CaptchaServiceImpl.java) |
| 社交链接 | `service.site` | [ISocialService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISocialService.java) | [SocialServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SocialServiceImpl.java) |
| 后台友链与审核 | `service.site` | [IFriendLinkService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IFriendLinkService.java) | [FriendLinkServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/FriendLinkServiceImpl.java) |
| 简历经历 | `service.site` | [IExperienceService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/IExperienceService.java) | [ExperienceServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ExperienceServiceImpl.java) |
| 三站公共资料、站长名片和配置 | `service.site` | [ISiteService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISiteService.java) | [SiteServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SiteServiceImpl.java) |
| 简历技能 | `service.site` | [ISkillService](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/ISkillService.java) | [SkillServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SkillServiceImpl.java) |
| 页面浏览采集 | `service.stats` | [IAnalyticsService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IAnalyticsService.java) | [AnalyticsServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/AnalyticsServiceImpl.java) |
| 访客、浏览明细、封禁与未知路径上报 | `service.stats` | [IVisitorService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IVisitorService.java) | [VisitorServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/VisitorServiceImpl.java) |
| 后台统计报表、工作台和待审队列 | `service.stats` | [IStatisticsService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IStatisticsService.java) | [StatisticsServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/StatisticsServiceImpl.java) |
| 三站在线统计 | `service.stats` | [IOnlineService](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/IOnlineService.java) | [OnlineServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/OnlineServiceImpl.java) |
| 权限字典 | `service.system` | [IPermissionService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IPermissionService.java) | [PermissionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/PermissionServiceImpl.java) |
| 菜单树与同级排序 | `service.system` | [IMenuService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IMenuService.java) | [MenuServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/MenuServiceImpl.java) |
| 角色与权限分配 | `service.system` | [IRoleService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IRoleService.java) | [RoleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RoleServiceImpl.java) |
| 账号资料、分配角色、批量启停与删除 | `service.system` | [IUserService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IUserService.java) | [UserServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/UserServiceImpl.java) |
| 音频解析与默认值 | `service.media` | [IAudioMetadataService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IAudioMetadataService.java) | [AudioMetadataServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/AudioMetadataServiceImpl.java) |
| 文件库、上传、删除和预览 | `service.media` | [IFileService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileService.java) | [FileServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileServiceImpl.java) |
| 媒体引用校验与定位 | `service.media` | [IMediaReferenceService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IMediaReferenceService.java) | [MediaReferenceServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MediaReferenceServiceImpl.java) |
| 文件存储与失败清理 | `service.media` | [IFileStorageService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileStorageService.java) | [FileStorageServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileStorageServiceImpl.java) |
| 后台操作日志 | `service.system` | [IOperationLogService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IOperationLogService.java) | [OperationLogServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java) |
| 请求限流 | `service.system` | [IRateLimitService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IRateLimitService.java) | [RateLimitServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RateLimitServiceImpl.java) |

个人中心在 `AccountServiceImpl` 内复查近期认证和剩余登录方式，绑定与解绑各用独立事务。平台通信见 [OAuthClient](../../DriftingLeaves-server/src/main/java/com/xuan/integration/OAuthClient.java)，配置见 [OAuthProperties](../../DriftingLeaves-server/src/main/java/com/xuan/config/properties/OAuthProperties.java)。

站点管理服务复用 [SaTokenAuthorization](../../DriftingLeaves-server/src/main/java/com/xuan/security/SaTokenAuthorization.java) 复核操作权限和范围。社交和技能由 [IFileService.checkIcon](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileService.java) 核对图标键或展示图。[SiteServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SiteServiceImpl.java) 负责配置表 JSON 的读写和建站日期转换。友链仅实现后台维护，公开读取与本人申请待接入。

### 跨业务复用

- `ArticleMapper.publicArticles` 提供公开文章的单表查询条件。联表和阅读计数共用 `ArticleMapper.xml` 的 `publicArticle` 片段。
- `IMessageService.loadMessageThreads` 批量读取留言关系，审核、回复和通知复用同一份父链规则。`ReviewAssembler` 定位回复页并填充署名标记和摘要。
- 文章和留言的事件只传 ID。`NotificationListener` 在事务提交后先失效缓存，再提交首发通知。`NotificationListener` 提交回复通知。投递前由 `ISubscriptionService` 复查可见性与订阅状态。
- `IFileService` 维护文件记录，`IFileStorageService` 读写本地或 OSS。`FileUploadHandler` 统一校验上传内容和音频标签中的封面、歌词。`model.media.ValidatedFile` 保存校验结果，`FileServiceImpl` 按需打开原始文件流或读取压缩图片。

### 内部模型

domain 按业务保存跨类使用的结构。`Grants.fromRows` 合并账号授权，`StatsRange.ofUtcDays` 计算数据库查询边界。单个实现的私有数据留在该实现中。

| Java 包 | 顶层类、接口或枚举 |
| --- | --- |
| `model.article` | `ArticleChangedEvent` |
| `model.discussion` | `DiscussionTree`、`MessageRepliedEvent` |
| `model.media` | `AudioAttachment`、`AudioTags`、`ParsedAudio`、`ValidatedFile` |
| `model.stats` | `OnlineConnection`、`OnlineCounts`、`StatsRange` |
| `model.system` | `GrantRow`、`Grants` |

<a id="input"></a>

## 5　Domain 输入类

所有请求类型直接放在 `com.xuan.dto`。下表按用途列出，分类不对应子包。

| 用途 | 顶层类、接口或枚举 |
| --- | --- |
| 共用 | `BatchIdsDTO`、`BatchStatusDTO`、`CatalogPageQueryDTO`、`BinaryStatusDTO`、`CatalogQueryDTO`、`EmailDTO`、`IdListDTO`、`KeywordPageQueryDTO`、`PageQueryDTO` |
| 文章 | `AdminArticleQueryDTO`、`ArticleFormDTO`、`ArticleQueryDTO`、`CategoryAddDTO`、`CategoryDTO`、`CategoryPageQueryDTO`、`TagDTO` |
| 账号共用 | `ProfileFieldsDTO`、`UserFormDTO` |
| 登录 | `EmailCodeDTO`、`LoginDTO`、`OAuthAuthorizeDTO`、`OAuthCallbackDTO`、`PasswordClearDTO`、`PasswordSetDTO`、`ProfilePatchDTO`、`TicketDTO` |
| 互动 | `AdminCommentQueryDTO`、`AdminMessageQueryDTO`、`ConversationQueryDTO`、`MessageReplyDTO` |
| 媒体 | `FileQueryDTO`、`FileUploadDTO`、`MusicFormDTO` |
| 站点 | `AdminLinkDTO`、`ConfigDTO`、`ExperienceDTO`、`ExperienceQueryDTO`、`LinkQueryDTO`、`LinkStatusDTO`、`OwnerProfileDTO`、`PublicExperienceQueryDTO`、`SkillDTO`、`SocialDTO` |
| 统计 | `ArticleRankingQueryDTO`、`OnlineTicketDTO`、`PageViewCreateDTO`、`PageViewQueryDTO`、`RefererRankingQueryDTO`、`ReviewQueueQueryDTO`、`StatsDateQueryDTO`、`StatsQueryDTO`、`VisitorBlockDTO`、`VisitorQueryDTO` |
| 订阅 | `SubscriptionQueryDTO` |
| 系统 | `LogQueryDTO`、`MenuCreateDTO`、`MenuOrderDTO`、`MenuUpdateDTO`、`PermissionCreateDTO`、`PermissionQueryDTO`、`PermissionUpdateDTO`、`RoleCreateDTO`、`RolePatchDTO`、`RoleQueryDTO`、`UserCreateDTO`、`UserPatchDTO`、`UserQueryDTO` |

| 场景 | 放置方式 |
| --- | --- |
| 仅路径 ID、单个查询值或 Range | Controller 参数即可。`MultipartFile` 留在 server，`FileUploadDTO` 仅含 `usage, publicImage` |
| 分页 | `PageQueryDTO` 可直接绑定 `page, pageSize`。标签直接使用 `KeywordPageQueryDTO`，分类在此基础上增加状态条件。对话允许省略页码，单独使用 `ConversationQueryDTO` |
| ID 列表 | `BatchIdsDTO` 表示 1～100 个不同 ID，用于批量操作。DELETE 的 `ids` 在入口解析查询串。`IdListDTO` 用于完整排序，无 100 条截断。`MenuOrderDTO` 还包含父级 |
| 状态值 | `BinaryStatusDTO` 用于 0/1。`BatchStatusDTO` 用于 1/2，分别表示发布或下架、通过或驳回、激活或退订。友链 `LinkStatusDTO` 允许 0/1/2 |
| PATCH 与可空表单 | 在对应 DTO 内保留“未提交”和“显式清空”的差异，尤其是 `roleIds, permissionIds, menuIds, email, applicantId`。权限依据实际提交的字段计算 |
| 同一个字段名含义不同 | `ProfilePatchDTO` 改当前账号，`OwnerProfileDTO` 改站长名片。评论和留言审核使用 `BatchStatusDTO`，只收目标 ID 和审核结果 |

<a id="output"></a>

## 6　Domain 输出类

| Java 包 | 顶层类、接口或枚举 |
| --- | --- |
| `vo` | `OrderItemVO`、`PublicUserVO` |
| `vo.article` | `ArticleDetailVO`、`ArticleLinkVO`、`ArticleRowVO`、`ArticleVO`、`CategorySortVO`、`CategoryVO`、`NavigationVO`、`PublicCategoryVO`、`PublicDetailVO`、`PublicTagVO`、`TagVO` |
| `vo.auth` | `AccountVO`、`BindingVO`、`CaptchaVO`、`MobileSessionVO`、`OAuthAuthorizeVO`、`OAuthExchangeVO`、`ProviderVO`、`SessionVO`、`UserVO` |
| `vo.discussion` | `CommentReviewVO`、`ConversationVO`、`OwnMessageVO`、`ReplyTargetVO`、`ReviewVO` |
| `vo.media` | `AdminTrackVO`、`AudioMetadataVO`、`BatchFileResultsVO`、`FileDetailVO`、`FileVO` |
| `vo.site` | `AdminLinkVO`、`AdminProfileVO`、`ConfigVO`、`ExperienceVO`、`ProfileVO`、`PublicExperienceVO`、`PublicSkillVO`、`PublicSocialVO`、`SiteVO`、`SkillVO`、`SocialVO` |
| `vo.stats` | `ArticleMetricVO`、`DashboardVO`、`OnlineTicketVO`、`OverviewVO`、`PreviewVO`、`ProvinceVO`、`RefererMetricVO`、`ReviewQueueVO`、`TrackingVO`、`TrendVO`、`ViewVO`、`VisitorVO` |
| `vo.subscription` | `SubscriptionRowVO` |
| `vo.system` | `LogDetailVO`、`LogTypeVO`、`LogVO`、`MenuNodeVO`、`MenuVO`、`PermissionVO`、`RoleSummaryVO`、`RoleVO`、`UserRowVO` |

- `PublicUserVO` 仅公开署名。`UserVO` 给本人，`UserRowVO` 给后台。`PublicCategoryVO, PublicTagVO` 用于文章与导航，导航专有计数留在 `NavigationVO` 的条目内。`RoleSummaryVO` 不包含授权 ID 数组。
- `ConversationVO<T>` 保存根与分页字段，不在 domain 引入数据库 Page 类型。评论用 `CommentReviewVO`，留言用 `OwnMessageVO`。`ReviewQueueVO` 按 `scope, canReview, items` 返回，`items` 的页字段可用内部 `Items` 承载。`PreviewVO` 不含私密原文。
- 单一响应才用的小结构随外层放置，例如 `BatchFileResultsVO.Item`、`DashboardVO.PendingItem`。`SiteVO` 嵌入 `ProfileVO`、`PublicSocialVO` 和公开站点设置。`OrderItemVO` 仅含 ID、名称和顺序。
- `FileDetailVO` 比 `FileVO` 多音频识别结果。`Grants`、数据库实体、文件对象和密码散列都不直接序列化给客户端。

<a id="mapper-index"></a>

## 7　实体和 Mapper 索引

业务包位于 `entity` 和 `mapper` 下。表中列出现有类，工作台和报表通过 [StatsRange](../../DriftingLeaves-domain/src/main/java/com/xuan/model/stats/StatsRange.java) 计算日期范围。跨表统计和 UTC 区间 `model.stats.StatsRange` 见[持久化分册](storage.md)。

| 业务包 | 实体 | Mapper 接口 |
| --- | --- | --- |
| `article` | `BlogArticle`、`BlogArticleContent`、`BlogArticleLike`、`BlogArticleTag`、`BlogCategory`、`BlogTag` | `ArticleContentMapper`、`ArticleLikeMapper`、`ArticleMapper`、`ArticleTagMapper`、`CategoryMapper`、`TagMapper` |
| `interaction` | `BlogComment`、`BlogMessage` | `CommentMapper`、`MessageMapper` |
| `site` | `BlogFriendLink`、`BlogFriendLinkQuota`、`BlogSiteConfig`、`CvExperience`、`CvSkill`、`HomeSocialLink`、`SiteOwnerProfile` | `ConfigMapper`、`ExperienceMapper`、`FriendLinkMapper`、`FriendLinkQuotaMapper`、`OwnerProfileMapper`、`SkillMapper`、`SocialMapper` |
| `subscription` | `BlogRssSubscription` | `SubscriptionMapper` |
| `stats` | `BlogPageView`、`BlogVisitor` | `PageViewMapper`、`VisitorMapper`、`StatisticsMapper` |
| `system` | `SysMenu`、`SysOperationLog`、`SysPermission`、`SysRole`、`SysRoleMenu`、`SysRolePermission`、`SysUser`、`SysUserOAuth`、`SysUserRole` | `MenuMapper`、`OAuthMapper`、`OperationLogMapper`、`PermissionMapper`、`RoleMapper`、`RoleMenuMapper`、`RolePermissionMapper`、`UserMapper`、`UserRoleMapper` |

实体和 SQL 文件的逐表归属见[持久化分册](storage.md)。Mapper 接口只定义数据访问操作。`UserMapper.pageUsers` 直接查询 `UserRowVO`，由服务批量填充角色。密码字段只映射是否已设置。数据类使用普通类、私有字段和中文字段注释，优先使用 Lombok `@Data`。依赖字段按类型和用途命名，例如 `StorageProperties storageProperties`、`IFileStorageService fileStorageService`。
