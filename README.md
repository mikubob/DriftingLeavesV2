# DriftingLeavesBackend

项目使用 Java 21、Maven 和 Spring Boot 4.1.2。默认启动无需数据库或 Redis。

- `DriftingLeaves-common` 提供统一响应类型、业务异常、全局异常处理器和公共工具。
- `DriftingLeaves-domain` 存放 `com.xuan.entity` 下的 MyBatis-Plus 实体和接口数据模型。
- `DriftingLeaves-server` 提供 Spring MVC 接口和应用入口。

## 构建和启动

在项目根目录执行以下命令。第一条命令会运行回归测试，通过后生成可执行 JAR。

```powershell
mvn verify
java -jar DriftingLeaves-server/target/DriftingLeaves-server-0.0.1-SNAPSHOT.jar
```

也可以在 IDE 中导入根目录的 `pom.xml`，运行 `com.xuan.DriftingLeavesApplication`。

默认端口为 5922。如需修改，可在启动前设置环境变量 `$env:SERVER_PORT = "8080"`。

## 接口地址

HTTP 和 WebSocket 共用 `/api` 前缀。前端 HTTP 客户端使用 `baseURL: '/api'`，业务方法只传 `/site` 等相对路径。开发代理应把 `/api` 原样转发到 `http://127.0.0.1:5922`，并开启 WebSocket 转发。

`GET /api/health` 检查应用能否响应 HTTP，正常返回 `data.status="UP"`。此检查不访问 MySQL 或 Redis。

<a id="taxonomy"></a>

### 分类与标签管理

分类的根路径为 `/api/admin/categories`，标签为 `/api/admin/tags`。表中后缀接在对应的根路径之后。请求需要后台入口权限及相应操作权限。

| 操作 | 分类 | 标签 |
| --- | --- | --- |
| 分页查询 | GET 根路径 | GET 根路径 |
| 查询详情 | `GET /detail/{categoryId}` | `GET /detail/{tagId}` |
| 新增 | `POST /add` | `POST /add` |
| 修改 | `PUT /update/{categoryId}` | `PUT /update/{tagId}` |
| 批量删除 | `POST /BatchDelete` | `POST /BatchDelete` |
| 批量显隐 | `PUT /BatchUpdateStatus` | — |
| 读取排序 | `GET /sort-order` | — |
| 保存排序 | `PUT /BatchUpdateSortOrder` | — |

### Home、CV 与三站公共接口

公共接口需要 MySQL 和 Redis，默认前端基址可通过环境变量覆盖。

| 站点 | 环境变量 | 本地默认基址 |
| --- | --- | --- |
| 主页 | `HOME_BASE_URL` | `http://127.0.0.1:5173` |
| 博客 | `BLOG_BASE_URL` | `http://127.0.0.1:5174` |
| 简历 | `CV_BASE_URL` | `http://127.0.0.1:5175` |

三个来源须独立，基址可含部署路径。浏览器的 `Origin` 须与配置的协议、主机和端口一致，GET 未带来源时使用 `Referer`。反向代理须保留来源并支持 WebSocket 升级。应用以容器识别的远端 IP 做封禁和限流，使用代理时请在容器中配置可信代理。

- [公共资料](DriftingLeaves-server/src/main/resources/API/API_SITE.md#public)使用 `GET /api/site`，简历站的 `site` 始终为空。
- [简历经历与技能](DriftingLeaves-server/src/main/resources/API/API_SITE.md#public)仅接受简历站来源。`GET /api/cv/experiences` 可按 `experienceType` 筛选教育（0）、工作或实习（1）、项目（2）。`GET /api/cv/skills` 查询技能。两者都使用 `page` 和 `pageSize` 分页，默认第 1 页、每页 10 条。
- [浏览采集](DriftingLeaves-server/src/main/resources/API/API_STATS.md#views)使用 `POST /api/analytics/page-views`。主页和简历匿名记录。博客仅识别 `__Host-dl-blog-session` Cookie 中终端类型为 `blog` 的有效 Sa-Token 会话。博客文章路径为博客基址下的 `/articles/{slug}`。
- [实时在线](DriftingLeaves-server/src/main/resources/API/API_STATS.md#online)使用 `POST /api/analytics/online-tickets` 取得 30 秒票据。连接 `/api/ws/online` 后 5 秒内发送 `{"type":"join","ticket":"..."}`，每 25 秒发送 `{"type":"ping"}`。连接 75 秒没有心跳会被移除。

使用默认端口和已初始化的数据库验证主页资料与简历展示。

```powershell
Invoke-RestMethod http://127.0.0.1:5922/api/site -Headers @{Origin='http://127.0.0.1:5173'}
$cv = @{Origin='http://127.0.0.1:5175'}
Invoke-RestMethod 'http://127.0.0.1:5922/api/cv/experiences?experienceType=2&pageSize=10' -Headers $cv
Invoke-RestMethod http://127.0.0.1:5922/api/cv/skills -Headers $cv
```

运行真实 HTTP 和 WebSocket 测试时，将 `TEST_REDIS_PORT` 设为本机独立无密码测试 Redis 的端口，测试会写入该实例的 0 号库。业务表使用 H2 内存库。

```powershell
mvn test "-Dtest=CvControllerTest,HomeApiTest,OnlineWebSocketHandlerTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## MySQL 和 Redis

使用持久化或会话功能前，请配置以下环境变量。

- MySQL 使用 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，默认连接本机 3306 的 `driftingleaves` 库。
- Sa-Token 使用 Redis 保存会话。通过 `REDIS_HOST`、`REDIS_PORT`、`REDIS_DATABASE`、`REDIS_PASSWORD` 配置，默认连接本机 6379 的 0 号库。

建表脚本位于 `DriftingLeaves-server/src/main/resources/sql/drifting_leaves_v2.sql`，适用于空库，应用启动时不会自动执行。脚本包含初始管理员数据，部署前请更换初始凭据。

单列主键使用 `@TableId`。复合主键表须使用包含全部键列的条件或自定义 SQL，不可直接调用 `selectById`、`updateById` 或 `deleteById`。

## 时间处理

MyBatis-Plus 插入实体时自动补齐空的 `createTime` 和 `updateTime`。调用 `updateById(entity)` 或 `update(entity, wrapper)` 时，数据库中的创建时间保持不变，更新时间自动刷新。时间精确到毫秒。

数据库时区由 `DB_TIME_ZONE` 统一指定，默认 `Asia/Shanghai`。自定义 `DB_URL` 时请保持连接时区与已有数据一致。DTO 和 VO 中的时间点直接使用 `LocalDateTime`，JSON 和查询参数统一使用本地时间，格式为 `yyyy-MM-dd HH:mm`（如 `2026-10-29 10:00`）。`LocalDate` 使用 `yyyy-MM-dd`，`LocalTime` 使用 `HH:mm:ss`。格式集中在 `application.yml` 的 `spring.mvc.format` 中配置。

仅使用 Wrapper 且不传实体时不会触发实体填充。对于直接执行的 SQL，建表脚本中的 MySQL 默认值和 `ON UPDATE` 规则仍然有效。

## 全局异常处理

Spring MVC 通过 `GlobalExceptionHandler` 统一返回 JSON，使用 `Result` 的 `code`、`msg`、`data`、`errors` 字段。错误响应的 `data` 为 null，字段校验失败时 `errors` 列出字段名和提示信息。

| 异常 | HTTP 状态 | 响应码 |
| --- | --- | --- |
| 可向用户展示的 `BaseException` | 200 | `BUSINESS_ERROR` |
| 参数校验失败 | 400 | `VALIDATION_ERROR` |
| 参数缺失、格式错误、上传超限、数据库约束冲突 | 400 | `BAD_REQUEST` |
| 未登录、权限不足 | 401、403 | `UNAUTHORIZED`、`FORBIDDEN` |
| 路径、请求方法、响应类型或请求内容类型不支持 | 404、405、406、415 | 对应的 HTTP 状态名称 |
| 未处理异常 | 500 | `INTERNAL_SERVER_ERROR` |

普通业务异常沿用 HTTP 200 约定，客户端应同时检查 `code` 是否为 `OK`。`BaseException` 的消息会直接返回客户端，请勿传入底层异常原文。

## Sa-Token 会话与权限

分类和标签管理通过 `Authorization: <token>` 请求头读取令牌，无需 Bearer 前缀。

- `SA_TOKEN_TIMEOUT` 默认 86400 秒，固定有效期，不随访问续期。
- 允许多端登录，每次生成独立的 64 位随机字符串。`SA_TOKEN_MAX_LOGIN_COUNT` 默认 -1，表示不限制登录数量。
- 本项目使用 Redis 7 及以上版本。Sa-Token 默认的 Redis 存储实现通过 `SET ... XX KEEPTTL` 更新已有会话并保留到期时间。运行 `SaTokenRedisTest` 时，通过 `TEST_REDIS_PORT` 指定本机独立、无密码的测试实例。

### 路径与操作权限

`config` 包中的 Spring 配置类统一以 `Config` 结尾。鉴权逻辑放在 `security.authorization`，授权缓存放在 `security.cache`，两者共用的 `Grants` 和 `DataScope` 放在 `security.model`。

`SecurityConst` 集中维护路径和后台入口权限码，`SaTokenConfig` 按前台登录、后台入口、退出和注解四个步骤注册拦截器。下表省略应用前缀 `/api`，各路径为预留规则，配置本身不创建业务接口。

| 路径 | 访问要求 |
| --- | --- |
| `/admin/admin/login`、`/admin/admin/sendCode` | 允许匿名访问 |
| `/user/logout`、`/admin/admin/logout` | 持有有效会话，允许已失去后台权限的用户退出 |
| `/*/auth/**`、`/blog/*/auth/**` | 登录且账号启用，例如 `/article/auth/me` |
| `/admin/**`、`/sys/**`、`/menu/**`、`/role/**`、`/permission/**` | 除上述例外外，账号须启用且拥有 `admin:access` |
| 其他路径 | 默认公开，仍执行控制器上的鉴权注解 |

登录校验使用 `@SaCheckLogin`，角色校验使用 `@SaCheckRole("author")`。具体操作需显式标注权限，例如编辑文章使用 `@SaCheckPermission("blog:article:update")`。后台入口和操作权限须同时满足。无有效会话返回 HTTP 401，账号停用或授权不足返回 HTTP 403。

### 授权数据来源

1. 登录成功时，`SaTokenAuthorization.doLogin` 触发缓存加载，按本站 `sys_user.user_id` 执行 `sql/sa_token_grants.sql`，把账号状态、角色码及每项权限的数据范围写入 Redis 中的账号级 SaSession。多端共享授权，各自保留独立的令牌。
2. `SaTokenAuthorization` 实现 `StpInterface`。首次鉴权读取账号会话并核对 Redis 授权版本，同一请求内复用结果。命中缓存时无需查询 MySQL。角色码不加 `ROLE_` 前缀，菜单可见性和管理员角色名均不直接授予操作权限。
3. 授权版本有效期由 `AUTHORIZATION_CACHE_TTL` 控制，默认 `5m`。版本过期、被清除或旧会话没有缓存时，下次鉴权重新查库。刷新授权不会延长登录时间。

### 授权变更的接入方式

- 分配用户角色、变更权限、停用角色或修改数据范围时，在写入事务内调用 `saTokenGrantCache.invalidateAfterCommit(affectedUserIds)`。删除关联前先收集受影响的用户 ID。提交后批量清除授权版本，回滚时保留原缓存，无事务时立即清除。
- 禁用或删除账号时调用 `saTokenGrantCache.revokeAccount(userId)`，立即注销该用户的全部终端并清理授权版本。已撤销的令牌不会因数据库回滚而恢复。
- 以上两个方法由后续管理业务调用。直接修改数据库不会触发通知，旧权限可能保留至版本过期，直接改库也不会主动注销会话。

涉及数据归属时，调用 `saTokenAuthorization.dataScope("blog:article:update")`。只有明确授予该操作的角色具有 `ALL` 范围时，才可操作全部数据。返回 `SELF` 时，业务查询和写入条件还需按当前用户 ID 限制数据。此配置不会自动改写 SQL。

`SaTokenAuthorizationTest` 使用 H2 和独立 Redis 测试实例，端口通过 `TEST_REDIS_PORT` 指定。

## 阿里云 OSS

未设置 `ALIOSS_ENDPOINT` 时不创建 OSS 客户端和上传工具。需要上传时，在运行环境配置以下变量并重启应用。密钥不要写入仓库。

| 环境变量 | 说明 |
| --- | --- |
| `ALIOSS_ENDPOINT` | Bucket 所在地域的服务域名，如 `oss-cn-hangzhou.aliyuncs.com`，不含 Bucket 名 |
| `ALIOSS_ACCESS_KEY_ID` | 有目标 Bucket 上传权限的 AccessKey ID |
| `ALIOSS_ACCESS_KEY_SECRET` | 对应的 AccessKey Secret |
| `ALIOSS_BUCKET_NAME` | 已创建的 Bucket 名称 |
| `ALIOSS_REGION` | V4 签名地域，如 `cn-hangzhou`。标准地域 Endpoint 可省略 |
| `ALIOSS_CDN_DOMAIN` | 可选的 CDN 访问域名，如 `cdn.example.com` |

启用后可通过构造器注入 `com.xuan.utils.AliOssUtil`，调用 `aliOssUtil.upload(bytes, "png", "cover.png")` 上传到 `image/cover.png`。调用方应校验文件内容、类型和大小，使用唯一文件名避免覆盖。上传失败会抛出 SDK 异常。

返回的 HTTPS 地址优先使用 CDN 域名，未配置时使用 Bucket 直链。地址不附带签名，私有 Bucket 需另行配置访问授权。使用内网 Endpoint 时，请配置可供外部用户访问的 CDN 域名。

## Redis 令牌桶限流

在 Spring MVC 控制器的公开、非 `final` 方法上使用 `com.xuan.annotation.RateLimit`。MVC 完成鉴权和参数解析后，Spring AOP 切面在方法执行前扣减令牌。未标注的方法和类内直接调用不触发切面。以下示例允许每个 IP 在该接口突发请求 8 次，随后每 12 秒恢复 1 次额度。

```java
@GetMapping("/articles")
@RateLimit(type = RateLimit.Type.IP, tokens = 5, burstCapacity = 8, timeWindow = 60)
public Result<?> articles() {
    return Result.ok(articleService.list());
}
```

- `IP` 按控制器方法和客户端 IP 分桶，默认使用此模式。代理部署参见下方 IP 配置。
- `USER` 按控制器方法和 Sa-Token 登录账号分桶，同一账号跨设备、跨 IP 共享额度。公开接口未识别到登录账号时按 IP 限流。仅允许登录访问的接口还需配置登录校验，例如同时添加 `@SaCheckLogin` 和 `@RateLimit(type = RateLimit.Type.USER)`。
- `ENDPOINT` 让同一控制器方法的所有客户端共享额度。
- `GLOBAL` 让所有标注该模式的方法共用一个桶，请使用相同的容量与补充速率。

默认容量为 20，每秒均匀补充 10 个令牌。可通过 `tokens`、`timeWindow` 和 `timeUnit` 指定补充速率，时间窗口至少为 1 毫秒。每次放行消耗一个令牌。超限返回 HTTP 429 和以秒为单位的 `Retry-After`，可用 `message` 自定义提示。Redis 不可用时受限接口返回 HTTP 503。

应用复用 `spring.data.redis` 连接。同一 Redis 库中的实例共享 `drifting-leaves:rate-limit:` 前缀的桶，桶回满后自动过期。运行 `RateLimitTest` 时将环境变量 `TEST_REDIS_PORT` 设为本机独立、空白、无密码的测试 Redis 端口，未设置时跳过这些测试。

## 离线 IP 归属地

通过构造器注入 `com.xuan.utils.IpUtil`。调用 `ipUtil.getClientIp(request)` 获取容器识别的客户端 IP。部署在代理后时，需要在可信代理及容器端配置转发头处理。

- `ipUtil.getIpLocation("223.5.5.5")` 返回 `浙江省 杭州市`，缺少省市时回退到国家。
- `ipUtil.getGeoInfo(ip)` 返回包含 `country`、`province`、`city` 的 Map，缺失字段为空字符串。

默认将 common 模块中的 IPv4、IPv6 地址库加载到内存。可用环境变量 `IP2REGION_IPV4` 和 `IP2REGION_IPV6` 指定相同格式的外部库，例如 `file:D:/data/ip2region_v4.xdb`，替换后重启服务。归属地是地址库中的近似区域，无法定位到街道或门牌号。

## 运行日志

默认在控制台输出日志，控制器的查询日志为 DEBUG，写操作成功日志为 INFO。业务日志只记录 ID、数量、状态等摘要。操作审计由独立的异步服务保存到 `sys_operation_log`。

启用 `prod` 环境后，控制台和 `application.log` 输出 INFO 及以上级别的日志，`error.log` 单独保存 ERROR 日志。日志目录默认为工作目录下的 `logs`，可通过环境变量 `LOGGING_FILE_PATH` 修改。每天或单个文件达到 10 MB 时滚动压缩，最多保留 30 天。应用和错误归档分别限制为 1 GB 和 500 MB。
