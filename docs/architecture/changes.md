# 开发与测试检查

[架构导航](README.md) · [包树](packages.md) · [存储关系](storage.md) · [接口约定](../api/API.md)

## 1　声明应用路径

`server.servlet.context-path` 统一配置为 `/api`。客户端和反向代理转发完整路径，Spring 在应用内匹配相对路径。前端 HTTP 客户端设置 `baseURL: '/api'` 后，业务调用只传应用内路径。

| 调用 | 应用内路径 | 对外地址 |
| --- | --- | --- |
| 站点资料 | `/site` | `GET /api/site` |
| 页面浏览 | `/analytics/page-views` | `POST /api/analytics/page-views` |
| 在线票据 | `/analytics/online-tickets` | `POST /api/analytics/online-tickets` |
| 在线连接 | `/ws/online` | `WS /api/ws/online` |
| 分类列表 | `/admin/categories` | `GET /api/admin/categories` |
| 标签列表 | `/admin/tags` | `GET /api/admin/tags` |
| 权限字典 | `/admin/permissions` | `GET /api/admin/permissions` |
| 菜单树 | `/admin/menus` | `GET /api/admin/menus` |
| 存活检查 | `/health` | `GET /api/health` |

## 2　检查接入边界

| 位置 | 检查项 |
| --- | --- |
| `WebMvcConfig`、`SiteProperties`、`SiteOriginResolver`、`AccessBlockInterceptor` | 浏览器来源与站点一致，预检允许业务方法和请求头。公开资料和采集共用手动封禁规则。网页未知路由上报单独限定博客和管理站，`NotFoundInterceptor` 为业务请求检查自动封禁 |
| `WebSocketConfig`、`OnlineHandshakeInterceptor` | 代理支持升级，握手检查来源和封禁。票据只随 join 消息发送 |
| `security.SecurityConst`、`SessionInterceptor`、`SaTokenConfig` | 后台接口同时校验入口与操作权限。未登录返回 401，权限不足返回 403 |
| `GlobalExceptionHandler`、`Result` | HTTP 状态码与业务结果一致，校验失败返回字段错误 |
| `TimeConfig`、`WebMvcConfig`、`JacksonConfig`、`MyMetaObjectHandler` | 业务时钟和日志采用数据库时区，MVC 和 JSON 共用 `spring.mvc.format`，修改格式后复查建站日期、简历、封禁和在线快照 |
| `DecimalIdBinder`、`IdUtil`、`IdListDTO`、`DecimalId` | 覆盖前导零、空项、相邻大整数、重复参数和越界值。核对单条和批量审计目标，以及响应中的 ID 列表 |
| `IRateLimitService`、`RateLimitAspect` | 令牌不足返回 429 和重试时间，限流服务不可用返回 503 |

## 3　按变更类型确定影响范围

- 分派和交接时附上[代码样例与逐文件检查项](../admin-progress.md#style-review)。方法或参数改名时，联查控制器、服务接口与实现、审计表达式、Mapper 参数和 XML、测试、接口定位表与离线导航。

- 在 `service.<业务包>` 声明 `IXxxService`，在其 `impl` 子包实现 `XxxServiceImpl`。Controller、切面、拦截器、WebSocket 处理器及其他服务通过构造器注入接口。
- 业务方法在接口和实现类中写明用途、参数和返回值。实现方法标注 `@Override`。事务、缓存、异步等注解保留在实现方法上，测试替身按接口类型替换。
- `LayerStructureTest` 扫描 Service、Mapper 的顶层类型，并检查 Controller 和 VO 是否暴露实体。`InfrastructureTest` 另行验证 Spring 服务与业务接口一一对应。
- 调整服务时同步[服务对照表](packages.md#services)与离线图。业务分册以接口名索引，存储分册指向对应的数据读写职责。

```mermaid
flowchart LR
    T{"本次改什么"}
    T -->|返回字段| A["VO → 查询投影 → 隐私检查"]
    T -->|输入和状态| B["DTO → Service 规则 → 事务"]
    T -->|权限| C["授权关系 → 范围 → 会话失效"]
    T -->|数据表| D["DDL → Entity → Mapper 与 XML"]
    T -->|入口| E["API 表 → Controller → 路径与认证"]
    A --> F["分册、离线图、对应测试"]
    B --> F
    C --> F
    D --> F
    E --> F
```

| 修改情形 | 一起核对的代码和数据 | 最小回归场景 |
| --- | --- | --- |
| 增加文章字段 | 表字段或派生逻辑、ArticleFormDTO、ArticleMapper、IArticleService、列表与详情 VO、IArticleReadService | 草稿、私密和公开详情分别查看，确认是否属于 RSS、搜索、缓存或排序字段 |
| 改评论或留言审核 | DiscussionTree、ConversationAssembler、ReviewAssembler、对应 Service 和 Mapper、IDashboardService、公开计数、通知 | 目标在第二页、父级被驳回、只读账号、手机范围交集、悄悄话 |
| 修改账号、换绑或分配角色 | IUserService、IAccountService、ICaptchaService、IFileService、AdminGuard、UserMapper、SubscriptionMapper | 双端分权、空数组与省略、凭据隔离、邮箱与订阅回滚、撤权后的请求与审计 |
| 批量启停或删除账号 | IUserService、AdminGuard、UserMapper、SaTokenGrantCache、IOperationLogService、IAnalyticsService | 整批回滚、实际变更、内容归属、关联保留、自操作、在途历史写入与会话注销 |
| 本人资料与密码 | IAccountService、ICaptchaService、LoginMethodGuard、IFileService | 省略和清空、展示图归属、验证码用途、旧订阅、近期认证与提交后注销 |
| 第三方身份 | IOAuthService、OAuthClient、OAuthProperties、OAuthBindingServiceImpl、ISessionService | 回调不依赖 Strict Cookie，验证站点、浏览器和一次性消费。原绑定消失、换号、平台关闭及清密与解绑并发 |
| 查看手机会话和强制退出 | ISessionService、SessionClient、MobileSessionVO、UserMapper、SaTokenGrantCache | 摘要不能登录、跨账号与终端隔离、到期、撤权后拒绝新请求、回滚、本人退出与审计脱敏 |
| 调整角色授权 | IRoleService、SecurityConst、AdminGuard、RoleMapper、PermissionMapper、MenuMapper、SaTokenAuthorization、UserMapper.xml、SaTokenGrantCache | 核对原始种子、三组权限码和注册角色配置，直接改库后下一请求重查，验证多角色、先后撤权与回滚 |
| 调整菜单 | IMenuService、MenuMapper、RoleMenuMapper、PermissionMapper、IAccountService | 同步核对种子菜单、组件和图标键，验证同级全集、父链及授权树，不改变独立操作权限 |
| 修改附件或曲目 | IFileService、IFileReadService、IAudioMetadataService、IMusicService | 附件可用性、派生图、人工覆盖、分段读取、部分删除失败和重试 |
| 查询或清理操作日志 | AdminLogController、IOperationLogService、OperationLogServiceImpl、OperationLogAspect、OperationLogCollector、OperationLogFormatter、OperationType、SaTokenAuthorization | 入口和操作均须 ALL、快照字段校验与错误码、选中目标隔离、清理留痕、写审计失败不影响业务 |
| 更换站点资料字段 | ISiteService、对应公开 VO、后台表单、展示图地址 | 主页、简历、博客分别预览，确认不暴露私有配置和登录邮箱 |
| 改时间与统计 | TimeConfig、JacksonConfig、StatisticsCalendar、SiteConfigCodec、日志时区、访客与在线服务 | UTC 月界、上海配额换日、多端在线去重、确认心跳不计 PV |

## 4　测试放置

现有测试位于 `DriftingLeaves-server/src/test/java/com/xuan/`，按下表选择。

| 现有测试 | 回归重点 |
| --- | --- |
| `controller/admin/AdminPermissionApiTest` | Web 和 Android、字典校验与唯一约束、内置权限防删与菜单引用、恢复码缺失和停用、最后管理员保护、授权及会话在提交和回滚时的行为 |
| `validator/system/MenuValidatorTest` | 菜单父子类型、祖先成环、隐藏且停用的子节点限制，直接构造菜单结构验证 |
| `controller/admin/AdminMenuApiTest` | 双端六项操作、完整表单、初始化菜单、权限与账号隔离、父子和环、同级排序、叶子删除、回滚与新增引用、`/me` 和审计 |
| `controller/admin/AdminUserApiTest` | 双端九项操作、过滤与分页、密码、发码及换绑隔离、头像校验、订阅事务、批量边界、归属阻断、关联与历史保留、最后管理员保护、单台及全部撤销、失效凭据、本人操作和异步审计 |
| `controller/admin/AdminLogApiTest` | 双端四项操作、逐项撤权和范围、组合筛选、本地时间筛选和毫秒边界、大 ID 精度、字符串 ID 数组和异常快照、设备撤销审计、指定清理、撤权与回滚、异步失败隔离 |
| `controller/admin/AdminRoleApiTest` | Web 和 Android 六项操作、PATCH 分权、任意码与同名无特权、授权提交和回滚后的注册候选、批量边界、完整祖先链、撤权与回滚、会话、授权树和自撤权审计 |
| `controller/admin/AdminTaxonomyListTest`、`controller/admin/AdminTaxonomyApiTest`、`service/article/SpringCacheTest` | 分类和标签的列表、详情、批量操作、标签分页边界、缓存有效期和失效范围 |
| `security/authorization/SaTokenAuthorizationTest`、`security/session/SaTokenRedisTest`、`aspect/RateLimitTest` | 旧路由 404、请求内只查一次授权、直接改库后重查、拒绝通配符、同一权限范围合并和多项权限范围交集、事务提交和回滚、会话有效期及限流 |
| `LayerStructureTest` | 服务和 Mapper 目录、接口内嵌类型、Controller 与嵌套 VO 的实体引用 |
| `assembler/discussion/ConversationAssemblerTest`、`listener/article/ArticleChangedListenerTest` | 对话定位与异常父链、缓存失效顺序与通知失败隔离 |
| `InfrastructureTest`、`config/OssConfigTest`、`handler/TimeFillTest` | 各业务接口与 Spring 实现的装配、基础组件、存储、数据库时间、替换全局格式后的 MVC 与 JSON 读写 |
| `handler/GlobalExceptionHandlerTest` | MVC 响应头、参数校验、认证错误码与 HTTP 状态、异常信息脱敏 |
| `controller/HealthControllerTest` | 应用存活检查 |
| `resolver/SiteOriginResolverTest` | 公开站点与会话来源隔离、重复 Origin 拒绝及 GET 来源页回退 |
| `controller/auth/PersonalCenterApiTest` | 三端本人操作，跨站回调和兑换、授权过期、越权和换号、重复绑定、回滚、并发与审计 |
| `integration/oauth/OAuthClientTest` | 在 HTTP 发送处替换客户端，检查三家平台请求、身份解析、异常与关闭配置 |
| `controller/auth/AuthApiTest` | 图形和邮件码、三端登录、菜单与权限范围、后台写入、换号和退出 |
| [`controller/admin/AdminStatisticsApiTest`](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java) | G01～G05 两端授权、封禁换址、并发删除和回滚、明细与 UTC 报表、排行、网页来源、未知路由计数与握手 |
| [`controller/admin/AdminReviewApiTest`](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java) | F01～F03 双端凭据与换号、权限交集、跨页定位、并发审核与删除、整批父链、缓存与通知、私密预览、只读队列和 UTC 日界 |
| [`controller/admin/AdminContentApiTest`](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminContentApiTest.java) | E01～E06 双端权限与换号、订阅资格、文章搜索和附件范围、并发首发、事务回滚、缓存、通知失败、永久删除、音频覆盖与重解析、并发删曲、全量排序和审计。`batchRestoreArticleAudit` 按当前测试账号核对恢复顺序和数量，`contentAudit` 核对表单审计键和脱敏。配置桶的 CDN 地址另见 `AdminOssFileApiTest.musicCdn` |
| [`controller/admin/AdminSiteApiTest`](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminSiteApiTest.java) | D01～D06 双端权限、配置与名片、图标和展示图、完整排序、审核与绑定冲突、撤权和回滚、异步审计及三站连续读取 |
| `controller/site/CvControllerTest` | 公开经历和技能的分页、类型筛选、展示字段和 Markdown 安全过滤 |
| `controller/analytics/HomeApiTest`、`handler/OnlineWebSocketHandlerTest` | 真实 HTTP 和 WebSocket 地址、跨域、权限、采集、同指纹并发、在途浏览与删号交错、票据、心跳和人数去重 |

[ConcurrentDeleteTrigger](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/ConcurrentDeleteTrigger.java) 在整批核对后用另一个 H2 连接先删除一条目标。分类、标签、菜单、权限、角色、账号和站点资源用例检查本次请求返回 404 并回滚。分类还检查原顺序不变时消除空档，并验证两端再次读取的缓存。站点、内容和审核用例用 2⁵³ 和 2⁵³ + 1 验证精确筛选。审核、访客和日志用例同时检查入库快照和详情允许展示的字段。

后台测试通过 `AdminTestSession` 保存会话、`AdminTestOperation` 描述待核对权限的请求，两者的字符串输出都排除敏感内容。`InfrastructureTest` 检查授权结果的空字段省略、待审队列布尔字段名和大整数的字符串格式。`AdminLogApiTest` 核对表单分组、跨目标字段隔离和状态取值。

新增测试以 `DriftingLeaves-server/src/test/java/com/xuan/` 为根，按被测包放置。以下是优先覆盖的样例，不要求每个类机械配一份测试。

| 建议文件 | 场景 |
| --- | --- |
| `controller/auth/AuthControllerTest.java` | 注册校验、默认角色与事务回滚 |
| `service/article/ArticleServiceTest.java` | 发布权限、事务回滚、回收和恢复 |
| `service/discussion/DiscussionTreeTest.java` | 目标页、父链、后代、删除重叠分支 |
| `controller/admin/AdminFileApiTest.java`、`AdminOssFileApiTest.java`、`validator/media/FileUploadValidatorTest.java`、`service/media/impl/FileStorageServiceImplTest.java` | 文件查询范围、真实上传、格式和体积、头像校验、撤权、存储先删、数据库回滚、缺失对象重试和失败清理 |
| `service/media/FileServiceTest.java`、`MusicServiceTest.java` | 已使用文件删除、对象删除失败、重解析 |
| `service/site/FriendLinkServiceTest.java` | 后续本人申请的上海自然日限额、撤回与跨日 |
| `service/subscription/SubscriptionServiceTest.java` | 换邮、重发、重复退订与邮件受理失败 |

## 5　修改文档时的检查顺序

1. 在 [API 分册](../api/API.md) 明确 HTTP 方法、地址、字段、状态和权限。按“方法 + 路径”查重，路径变量改名不会创建新路由。
2. 同步本目录的业务分册。每个入口只有一个归属，跨端复用同一行。检查 DTO 和 VO 属于哪个包、Service 调用是否存在回路、关联表是否一起更新。
3. 若增加类或改变归属，同步[包树](packages.md)、[表索引](storage.md)和[离线图](index.html)。离线图是随文档提交的快照，浏览器内提供接口差异核对，不会自动写回源文件。
4. 实现后按受影响范围运行测试，最后用仓库根目录的 `mvn verify` 验证工程。文档校验不等于已完成服务联调。

### 离线图如何同步

接口契约放在 `docs/api/`，初始化脚本放在 `db/init/`。打包后确认 server JAR 的 `BOOT-INF/classes/` 下没有接口文档和初始化脚本，核对 `mapper/`、`lua/` 和 `geo/` 的资源与源码一致。授权测试通过测试类路径读取同一份初始化脚本。

打开 [index.html](index.html) 底部的“校对本地 API 分册与当前图的差异”，一次选取七份 `API_*.md`。工具只读本地文件，逐项比较请求方法、路径、参数和返回列。路径变量换名但路由形状相同也会提示。权限、事务以及正文中的条件变化仍需复核分册。

离线图的数据在同一文件的 `<script id="mapdata" type="application/json">` 内。按路由或完整类名搜索就能找到对应行。修改已有记录时尽量沿用原顺序，避免旧书签指向其他条目。

| 变更 | 维护位置 | 检查方法 |
| --- | --- | --- |
| 接口地址、输入或返回 | `routes` 每行依次是分册、方法和路径、名称、控制器、入口方法、输入类型、服务、服务方法、数据源、输出类型、权限与限制、返回列、参数列、API 锚点 | 重新选择分册，点开变更项，核对参数和方法 |
| Java 类新增或移动 | `classes` 每行是目标相对类名、Maven 模块短名、当前相对类名。尚无源码时第三项为空。包根均为 `com.xuan` | 用目标类名反查文件路径。共用的内嵌返回类型还需核对 `nested` |
| 服务接口与实现 | `routes` 使用业务接口名，`classes` 同时登记接口与实现。离线图按业务包和命名规则自动配对 | 从接口和实现类分别反查，二者应列出相同的入口 |
| 数据库与查询归属 | `tables` 记录实体、表名、主键、主要 Mapper 和写入说明，`owners` 记录 Mapper 覆盖的表实体 | 查表名，检查主键与清理规则，确认不会误删其他来源的数据 |
| 共用类或跨模块协作 | `extra` 保存各服务常用的协作类，`infrastructure` 标注可能受影响的基础组件 | 从类详情反查直接入口和间接影响，逐项确认实际用例 |
