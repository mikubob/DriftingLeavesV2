# DriftingLeaves

后端使用 Java 21、Spring Boot 4.1.2、UTF-8 和 Maven。当前已完成公共配置和 MVC 分层，仅提供健康检查。

## 构建与启动

在项目根目录执行以下命令。已验证的环境为 JDK 21.0.9 和 Maven 3.9.11。首次构建需要下载 Maven 依赖。

```powershell
mvn -f Backend/pom.xml clean package
java -jar Backend/DriftingLeaves-server/target/DriftingLeaves-server-0.1.0-SNAPSHOT.jar
```

另开终端检查服务，预期 HTTP 200，响应为 `{"status":"UP"}`。在启动终端按 Ctrl+C 停止服务。

```powershell
curl.exe -i http://127.0.0.1:8080/api/health
```

**启动无需凭据或外部服务。** 默认端口为 8080，可通过 `SERVER_PORT` 修改。健康检查仅验证应用能响应。业务接口需要配置对应的独立资源。

## 模块

使用 IDE 打开 [Backend/pom.xml](Backend/pom.xml)。所有 Java 包均以 `com.xuan` 开头。

| 模块 | 职责 | 项目内依赖 |
|---|---|---|
| `DriftingLeaves-common` | 公共定义与 Hutool 工具 | 无 |
| `DriftingLeaves-pojo` | 实体、DTO、VO，使用 MyBatis-Plus 映射和 Jakarta 校验注解 | common |
| `DriftingLeaves-server` | 唯一可执行模块，提供 Servlet MVC、参数校验、数据访问与第三方集成依赖 | common、pojo |

执行 `mvn -f Backend/pom.xml clean verify` 可运行启动和组件装配测试。执行 `mvn -f Backend/pom.xml dependency:tree` 可核对各模块依赖。

## MVC 分层

[Controller](Backend/DriftingLeaves-server/src/main/java/com/xuan/controller) 按 `admin`、`blog`、`cv`、`home` 分包，类名省略端名前缀。跨包重名时，通过 `@RestController("adminArticleController")` 等显式指定 Bean 名。统一使用 `@RequiredArgsConstructor` 注入 Service。类级路径沿用[四端接口文档](docs/api/index.html)，公共前缀 `/api` 由应用配置统一添加。当前未声明具体接口方法。

共用的 `/auth` 和 `/me` 归入 `blog` 包，`/site`、`/social-links`、`/page-views` 和 `/heartbeat` 归入 `home` 包。其他端直接复用这些路径。

每个实体对应一个 [Mapper](Backend/DriftingLeaves-server/src/main/java/com/xuan/mapper)、[Service 接口](Backend/DriftingLeaves-server/src/main/java/com/xuan/service)和[实现类](Backend/DriftingLeaves-server/src/main/java/com/xuan/service/impl)，分别继承 MyBatis-Plus 的 `BaseMapper`、`IService` 和 `ServiceImpl`。

## 配置与隔离

运行配置集中在 [application.yml](Backend/DriftingLeaves-server/src/main/resources/application.yml)。MySQL 和 Redis 默认使用 `127.0.0.1:1` 作为占位地址。Druid 启动时不预建连接，应用不会自动执行 SQL。通过环境变量指定独立资源，勿提交密钥。

| 用途 | 环境变量 |
|---|---|
| MySQL 与 Druid | `DL_DB_URL`（完整 JDBC 地址）、`DL_DB_USERNAME`、`DL_DB_PASSWORD`、`DL_DB_MAX_ACTIVE`、`DL_DB_WAIT_MS` |
| Redis 与 Sa-Token 会话 | `DL_REDIS_HOST`、`DL_REDIS_PORT`、`DL_REDIS_DATABASE`、`DL_REDIS_USERNAME`、`DL_REDIS_PASSWORD` |
| 阿里云 OSS | `DL_OSS_ENDPOINT`、`DL_OSS_REGION`、`DL_OSS_BUCKET`、`DL_OSS_ACCESS_KEY_ID`、`DL_OSS_ACCESS_KEY_SECRET` |
| JustAuth | 分别以 `DL_GITHUB_` 和 `DL_GITEE_` 为前缀，后接 `CLIENT_ID`、`CLIENT_SECRET`、`REDIRECT_URI` |
| 会话与限流 | `DL_ENV` 隔离会话和限流计数，`DL_SESSION_SECONDS` 默认 7200 秒 |
| 跨域 | `DL_ORIGINS` 填写完整来源，多个来源用逗号分隔，留空时只允许同源访问 |
| 邮件 | `DL_MAIL_HOST`、`DL_MAIL_PORT`（默认 587）、`DL_MAIL_USERNAME`、`DL_MAIL_PASSWORD` |
| 日志 | `DL_LOG_FILE`、`DL_LOG_LEVEL` |

## 实体与公共字段

[实体目录](Backend/DriftingLeaves-pojo/src/main/java/com/xuan/entity) 对应[初始化脚本](SQL/drifting_leaves.sql)中的 32 张表。自增主键沿用全局配置，业务主键使用 `IdType.INPUT`。复合主键表按全部键列组合查询和删除。脚本仅在全新的独立 MySQL 空库执行一次。

同时具有创建时间和通用更新时间的实体可继承 [BaseEntity](Backend/DriftingLeaves-pojo/src/main/java/com/xuan/entity/BaseEntity.java)。[MyMetaObjectHandler](Backend/DriftingLeaves-server/src/main/java/com/xuan/handler/MyMetaObjectHandler.java) 按北京时间填充空的 `createTime` 和 `updateTime`，更新实体时只刷新 `updateTime`。仅有创建时间的实体可单独给该字段标注 `@TableField(fill = FieldFill.INSERT)`。

文章修改时间由保存操作维护，文章实体不继承该基类。阅读计数、发布时间、封禁到期时间和审计时间各自按表结构与业务规则处理。

## Redis 序列化

[RedisConfig](Backend/DriftingLeaves-server/src/main/java/com/xuan/config/RedisConfig.java) 为业务缓存提供 `RedisTemplate<String, Object>`。键和 Hash 字段名使用 UTF-8 字符串，值和 Hash 字段值使用 Jackson 3 JSON。限流计数沿用 `StringRedisTemplate`，Sa-Token 会话沿用插件的序列化方式和 `dl:<环境>:session:` 前缀。

## 权限与限流

[SaTokenConfig](Backend/DriftingLeaves-server/src/main/java/com/xuan/config/SaTokenConfig.java) 统一配置访问规则。请求使用 `Authorization: Bearer <token>`，后台先校验 `admin:access`，具体操作用 `@SaCheckPermission` 声明权限。

`StpInterface` 的角色和权限查询暂时返回空列表，已登录用户也无法通过后台权限校验。角色和权限模块完成后，在 `SaTokenConfig` 的两处 TODO 复用对应的 Mapper。

在控制器方法上添加 `@AccessLimit(seconds = 60, maxCount = 10)`，即可限制同一 IP 每分钟访问该接口 10 次。超限返回 429。计数使用 Spring Boot 提供的 `StringRedisTemplate`，只对标注的方法生效。部署反向代理时，需在受信任的代理链上配置客户端地址转发，否则同一代理后的用户会共用限额。

## 操作日志

在后台写接口上添加 `@LogOperation(action = "编辑", targetType = "文章")`。[操作日志切面](Backend/DriftingLeaves-server/src/main/java/com/xuan/aspect/OperationLogAspect.java) 默认从路径变量 `id` 读取目标标识，可用 `targetVariable` 指定其他变量名。日志独立写入，保留业务失败原因，不采集完整请求、响应或原始异常。登录日志由后续登录流程记录。

OSS 客户端按需创建，访问节点与地域需匹配。登录、第三方回调、邮件发送和文件上传尚未实现，接口约定见[四端文档](docs/api/index.html)。
