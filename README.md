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

## 离线 IP 归属地

通过构造器注入 `com.xuan.utils.IpUtil`。调用 `ipUtil.getClientIp(request)` 获取容器识别的客户端 IP。部署在代理后时，需要在可信代理及容器端配置转发头处理。

- `ipUtil.getIpLocation("223.5.5.5")` 返回 `浙江省 杭州市`，缺少省市时回退到国家。
- `ipUtil.getGeoInfo(ip)` 返回包含 `country`、`province`、`city` 的 Map，缺失字段为空字符串。

默认将 common 模块中的 IPv4、IPv6 地址库加载到内存。可用环境变量 `IP2REGION_IPV4` 和 `IP2REGION_IPV6` 指定相同格式的外部库，例如 `file:D:/data/ip2region_v4.xdb`，替换后重启服务。归属地是地址库中的近似区域，无法定位到街道或门牌号。
