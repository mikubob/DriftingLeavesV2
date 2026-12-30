# DriftingLeaves

当前后端为 Spring Boot 4.1.2 工程骨架，使用 Java 21、UTF-8 和 Maven。仅提供健康检查，业务接口仍在设计阶段。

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

**启动无需凭据或外部服务。** 默认端口为 8080，可通过 `SERVER_PORT` 修改。健康检查仅验证应用能响应。当前没有 Mapper，启动时出现未发现 Mapper 的提示属于预期。

## 模块

使用 IDE 打开 [Backend/pom.xml](Backend/pom.xml)。所有 Java 包均以 `com.xuan` 开头。

| 模块 | 职责 | 项目内依赖 |
|---|---|---|
| `DriftingLeaves-common` | 公共定义与 Hutool 工具 | 无 |
| `DriftingLeaves-pojo` | 实体、DTO、VO，使用 MyBatis-Plus 映射和 Jakarta 校验注解 | common |
| `DriftingLeaves-server` | 唯一可执行模块，提供 Servlet MVC、参数校验、数据访问与第三方集成依赖 | common、pojo |

执行 `mvn -f Backend/pom.xml clean verify` 可运行启动和组件装配测试。执行 `mvn -f Backend/pom.xml dependency:tree` 可核对各模块依赖。

## 配置与隔离

运行配置集中在 [application.yml](Backend/DriftingLeaves-server/src/main/resources/application.yml)。MySQL 和 Redis 默认使用 `127.0.0.1:1` 作为占位地址。Druid 启动时不预建连接，应用不会自动执行 SQL。后续联调时只通过环境变量指定独立资源，勿提交密钥。

| 用途 | 预留环境变量 |
|---|---|
| MySQL 与 Druid | `DL_DB_URL`（完整 JDBC 地址）、`DL_DB_USERNAME`、`DL_DB_PASSWORD`、`DL_DB_MAX_ACTIVE` |
| Redis 与 Sa-Token 会话 | `DL_REDIS_HOST`、`DL_REDIS_PORT`、`DL_REDIS_DATABASE`、`DL_REDIS_USERNAME`、`DL_REDIS_PASSWORD` |
| 阿里云 OSS | `DL_OSS_ENDPOINT`、`DL_OSS_REGION`、`DL_OSS_BUCKET`、`DL_OSS_ACCESS_KEY_ID`、`DL_OSS_ACCESS_KEY_SECRET` |
| JustAuth | 分别以 `DL_GITHUB_` 和 `DL_GITEE_` 为前缀，后接 `CLIENT_ID`、`CLIENT_SECRET`、`REDIRECT_URI` |

登录、第三方回调和 OSS 上传尚未实现。后续任务见[从零开发计划](docs/从零开发计划.md)，接口草案见[接口文档](docs/api/index.html)。
