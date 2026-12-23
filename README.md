# DriftingLeavesBackend

项目使用 Java 21、Maven 和 Spring Boot 4.1.2。默认启动无需数据库或 Redis。

- `DriftingLeaves-common` 提供统一响应类型和公共工具。
- `DriftingLeaves-domain` 存放 `com.xuan.entity` 下的 MyBatis-Plus 实体和接口数据模型。
- `DriftingLeaves-server` 提供 Spring MVC 接口和应用入口。

## 构建和启动

在项目根目录执行以下命令。第一条命令会运行 HTTP 集成测试并生成可执行 JAR。

```powershell
mvn verify
java -jar DriftingLeaves-server/target/DriftingLeaves-server-0.0.1-SNAPSHOT.jar
```

也可以在 IDE 中导入根目录的 `pom.xml`，运行 `com.xuan.DriftingLeavesApplication`。

默认端口为 5922。如需修改，可在启动前设置环境变量 `$env:SERVER_PORT = "8080"`。

## 健康检查

使用默认端口启动后，在另一个 PowerShell 窗口执行以下命令。

```powershell
Invoke-RestMethod http://localhost:5922/api/v1/health
```

正常情况下返回 HTTP 200，响应中的 `code` 为 `OK`，`data.status` 为 `UP`。

## MySQL 和 Redis

健康检查不访问外部服务。使用持久化或会话功能前，请配置以下环境变量。

- MySQL 使用 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，默认连接本机 3306 的 `driftingleaves` 库。
- Sa-Token 使用 Redis 保存会话。通过 `REDIS_HOST`、`REDIS_PORT`、`REDIS_DATABASE`、`REDIS_PASSWORD` 配置，默认连接本机 6379 的 0 号库。

建表脚本位于 `DriftingLeaves-server/src/main/resources/sql/drifting_leaves_v2.sql`，适用于空库，应用启动时不会自动执行。脚本包含初始管理员数据，部署前请更换初始凭据。

单列主键使用 `@TableId`。复合主键表须使用包含全部键列的条件或自定义 SQL，不可直接调用 `selectById`、`updateById` 或 `deleteById`。

## 时间自动填充

MyBatis-Plus 插入实体时自动补齐空的 `createTime` 和 `updateTime`。调用 `updateById(entity)` 或 `update(entity, wrapper)` 时，数据库中的创建时间保持不变，更新时间自动刷新。时间采用上海时区，精度为毫秒。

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

客户端发送 `Authorization: <token>`，无需 Bearer 前缀。服务端只从请求头读取 Token。

- `SA_TOKEN_TIMEOUT` 默认 86400 秒，固定有效期，不随访问续期。
- 允许多端登录，每次生成独立的 64 位随机字符串。`SA_TOKEN_MAX_LOGIN_COUNT` 默认 -1，表示不限制登录数量。
- 本项目使用 Redis 7 及以上版本。Sa-Token 默认的 Redis 存储实现通过 `SET ... XX KEEPTTL` 更新已有会话并保留到期时间。运行 `SaTokenRedisTest` 时，通过 `TEST_REDIS_PORT` 指定本机独立、无密码的测试实例。

管理端 `/api/v1/admin/**` 默认要求登录并拥有 `admin:access`。预留 `/api/v1/admin/admin/login`、`/api/v1/admin/admin/sendCode` 供匿名访问，`/api/v1/admin/admin/logout` 只校验登录。以上为拦截规则，业务控制器需单独实现。未登录返回 HTTP 401，权限不足返回 HTTP 403。

已启用 `@SaCheckLogin`、`@SaCheckRole` 和 `@SaCheckPermission` 注解拦截。当前仅配置鉴权规则，尚未通过 `StpInterface` 接入数据库角色和权限。接入前，登录用户也无法通过 `admin:access` 校验。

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

在 Spring MVC 控制器方法上使用 `com.xuan.annotation.RateLimit`。未标注的方法不参与限流。以下示例允许每个 IP 在该接口突发请求 8 次，随后每 12 秒恢复 1 次额度。

```java
@GetMapping("/articles")
@RateLimit(type = RateLimit.Type.IP, tokens = 5, burstCapacity = 8, timeWindow = 60)
public Result<?> articles() {
    return Result.ok(articleService.list());
}
```

- `IP` 按控制器方法和客户端 IP 分桶，默认使用此模式。代理部署参见下方 IP 配置。
- `ENDPOINT` 让同一控制器方法的所有客户端共享额度。
- `GLOBAL` 让所有标注该模式的方法共用一个桶，请使用相同的容量与补充速率。

默认容量为 20，每秒均匀补充 10 个令牌。可通过 `tokens`、`timeWindow` 和 `timeUnit` 指定补充速率，时间窗口至少为 1 毫秒。每次放行消耗一个令牌。超限返回 HTTP 429 和以秒为单位的 `Retry-After`，可用 `message` 自定义提示。Redis 不可用时受限接口返回 HTTP 503。

应用复用 `spring.data.redis` 连接。同一 Redis 库中的实例共享 `drifting-leaves:rate-limit:` 前缀的桶，桶回满后自动过期。运行 `RateLimitTest` 时将环境变量 `TEST_REDIS_PORT` 设为本机独立、空白、无密码的测试 Redis 端口，未设置时跳过这些测试。

## 离线 IP 归属地

通过构造器注入 `com.xuan.utils.IpUtil`。调用 `ipUtil.getClientIp(request)` 获取容器识别的客户端 IP。部署在代理后时，需要在可信代理及容器端配置转发头处理。

- `ipUtil.getIpLocation("223.5.5.5")` 返回 `浙江省 杭州市`，缺少省市时回退到国家。
- `ipUtil.getGeoInfo(ip)` 返回包含 `country`、`province`、`city` 的 Map，缺失字段为空字符串。

默认将 common 模块中的 IPv4、IPv6 地址库加载到内存。可用环境变量 `IP2REGION_IPV4` 和 `IP2REGION_IPV6` 指定相同格式的外部库，例如 `file:D:/data/ip2region_v4.xdb`，替换后重启服务。归属地是地址库中的近似区域，无法定位到街道或门牌号。
