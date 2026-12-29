# DriftingLeaves 后端开发约定

使用 Java 21、Spring Boot 和 MyBatis-Plus。动手前运行 `git status`，保留他人未提交的改动。

## 1. 模块与分层

- `common` 放跨模块共用的异常、枚举和工具。单个业务使用的逻辑就近放置。domain 可调用 common，二者都不依赖 server。
- `domain` 复用已有实体，公共时间字段继承 `BaseEntity`。请求用 DTO，响应用 VO。Controller 返回类型和 VO 字段不得包含表实体，禁止返回密码哈希等内部字段。DTO 保留自身校验，跨表单的 ID 解析、邮箱归一化复用 IdUtil、EmailUtil。
- `server` 的 Controller 按访问入口分包，只负责接收、校验和返回结果，通过构造器注入 Service 接口。
- `service.<业务>` 只放 `IXxxService`，`service.<业务>.impl` 只放 `XxxServiceImpl`。接口只声明业务方法，实现类负责权限范围、业务判断、事务、缓存和审计。
- Service 和 Mapper 接口不声明内部数据类。跨类复用的内部模型放在 domain 的 `model.<业务>`，依赖 Web 框架的模型留在 server。单个实现私有的逻辑优先用私有方法，专属数据可保留为内部类。
- 配置类负责装配。复用现有的授权、校验、响应组装和 JSON 处理组件。文章与留言的提交后处理使用事务事件，保留回滚不触发、失败隔离和先失效缓存再通知的顺序。

## 2. 数据访问

- 实现类通过构造器注入具体 Mapper。`mapper.<业务>` 只放 Mapper 接口，Mapper 与实体按业务分包，`BaseMapper<T>` 的泛型与实体一致。
- 单表操作优先用 MyBatis-Plus，条件和排序用 Lambda 方法引用。复杂联表、批量排序等用 XML，`namespace` 填接口全名，参数用 `#{...}` 绑定。
- 复合主键按业务范围限定条件，不随意指定单列 `@TableId`。批量操作先处理空集合。

## 3. 编码规范

- 使用 UTF-8、4 空格缩进和显式类型。类名用大驼峰，方法和变量用小驼峰，常量用大写下划线。
- 生产和测试代码均使用普通 Java 类，禁止 `record`。数据类优先用 Lombok `@Data`，字段用 `private`，只读字段加 `final`。区分未传、显式 `null` 和空集合，避免自动生成的 setter 绕过校验。
- 业务取时注入 `Clock`。复用统一的时间格式、ID 校验与序列化、缓存名和有效期。
- 查询和高频采集用 `debug`，后台写入成功用 `info`。审计采集表单时显式设置 `fieldsKey`。日志和 `toString()` 排除密码、验证码、令牌和会话摘要。

## 4. 中文注释

- 类和接口简述职责。业务方法用中文 Javadoc 说明参数、调用规则和特殊返回值，数据字段注明含义、可空条件和状态值。
- 多步骤逻辑用编号说明顺序和原因。复杂 SQL 说明联表、筛选或排序的目的。测试说明场景和预期。省略对简单代码的逐行复述。

## 5. 重构与验证

- 改动包名、类型或方法后，联查 XML 映射、序列化、缓存兼容性、审计表达式和测试，同步 `docs/architecture/` 分册与离线索引。
- `LayerStructureTest` 检查包结构和响应类型，`InfrastructureTest` 验证服务注入。运行 `mvn verify` 时只将 `TEST_REDIS_PORT` 指向独立测试实例。
