# DriftingLeaves 后端开发约定

适用于本仓库的 Java 21、Spring Boot 和 MyBatis-Plus 代码。开始前先看 `git status`、[开发进度手册](docs/admin-progress.md)、相关接口和测试。以当前磁盘上的代码为准，保留其他人尚未提交的修改。

## 1. 代码放在哪里

- `DriftingLeaves-common` 放各模块共用的异常、枚举和工具。只在一个业务中使用的方法就近放在对应类中。domain 可调用 common，二者都不依赖 server。
- `DriftingLeaves-domain` 已有数据库实体。先查 `com.xuan.entity.<业务包>`，公共时间字段沿用 `entity.base.BaseEntity`，请求参数用 DTO，响应数据用 VO。Controller 返回类型和 VO 字段不得包含表实体。DTO 保留自身校验，跨表单的 ID 解析、邮箱归一化复用 IdUtil、EmailUtil。不要为同一张表重复建实体，也不要把密码哈希等内部字段带进响应。
- `DriftingLeaves-server` 的 Controller 负责接收请求、校验参数和返回结果。调用 Service 的业务方法，避免直接访问 Mapper 或调用通用增删改查绕过权限检查。
- `service.<业务>` 只放 `IXxxService`，`service.<业务>.impl` 只放 `XxxServiceImpl`。接口只声明业务方法，实现类负责权限范围、业务判断、事务、缓存和审计。其他类通过构造器注入服务接口。
- Service 和 Mapper 接口不声明内部数据类。跨类复用的内部模型放在 domain 的 `model.<业务>`，依赖 Web 框架的模型留在 server。单个实现私有的逻辑优先用私有方法，专属数据可保留为内部类。
- 配置类负责装配。复用现有的授权、校验、响应组装和 JSON 处理组件。文章与留言的提交后处理使用事务事件，保留回滚不触发、失败隔离和先失效缓存再通知的顺序。
- Controller 按访问入口放置。`admin` 管后台操作，`auth` 管登录与认证，`me` 管当前账号自己的资源，`blog` 管博客内容及公开文件，`site` 管站点与简历展示，`analytics` 管访问采集与在线统计。
- `security` 提供凭证识别、密码校验、权限判定和授权缓存。`service.auth` 编排登录、验证码、本人账号和会话业务。后台修改他人账号由 `service.system` 负责。
- `mapper.<业务>` 只放 Mapper 接口，按主实体的业务包划分，例如 `entity.article` 对应 `mapper.article`。需要手写 SQL 时，在 `src/main/resources/mapper` 下创建同名 XML，`namespace` 填接口全名。

## 2. 先用 MyBatis-Plus，复杂查询再写 XML

服务接口只声明业务方法，实现类通过构造器注入具体 Mapper。Mapper 的泛型与对应实体一致。以分类为例，以下声明分别放在各自的 Java 文件中。

```java
public interface ICategoryService {
    // 声明分类业务方法。
}

@Mapper
public interface CategoryMapper extends BaseMapper<BlogCategory> {
    // 需要自定义 SQL 时再声明方法。
}

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements ICategoryService {

    private final CategoryMapper categoryMapper;
    private final ArticleMapper articleMapper;
}
```

1. 单表读写优先用具体 Mapper 的 `selectById`、`selectList`、`selectPage`、`insert`、`update`、`deleteByIds` 等方法。筛选、排序和按条件更新用 Lambda 条件，字段写成 `BlogCategory::getCategoryId`。
2. 主表和关联表都按类型命名依赖，例如 `private final ArticleTagMapper articleTagMapper;`。Lambda 条件逐行排列。不要为一条普通查询再写一套接口和 SQL，也不用创建空 XML。
3. 多表关联、批量排序、一次写入多条关联等操作，手写 SQL 更清楚时放进 XML。核对 `namespace`、语句 ID、参数名和返回字段。数据值用 `#{...}` 绑定。
4. 复合主键表要写清操作范围。例如移除一个账号的角色时按账号 ID 删除关联，移除一条指定关系时同时匹配账号 ID 和角色 ID。不要随意挑一列标为 `@TableId`。批量写入前先处理空集合。
5. 登录、验证码、限流等没有独立实体的服务只声明业务方法。按当前需求开发，避免为了旧开发版本保留备用字段、配置或路由。

可对照 [分类接口](DriftingLeaves-server/src/main/java/com/xuan/service/article/ICategoryService.java)、[分类实现](DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/CategoryServiceImpl.java)、[分类 Mapper](DriftingLeaves-server/src/main/java/com/xuan/mapper/article/CategoryMapper.java) 和 [分类 XML](DriftingLeaves-server/src/main/resources/mapper/CategoryMapper.xml)。

## 3. 命名和写法

### 数据类与 Lombok

- 全项目使用普通 Java 类，禁止声明 Java `record`。此约定覆盖 common、domain、server 的生产代码、内部类、局部类型和测试辅助类。
- DTO、VO、实体和内部数据类优先使用 Lombok `@Data`，字段声明为 `private`。按需使用 `@AllArgsConstructor`、`@NoArgsConstructor`、`@Builder` 或 `@SuperBuilder`。只读字段用 `final`，独立的嵌套数据类声明为 `static`。可对照 [OAuthExchangeVO](DriftingLeaves-domain/src/main/java/com/xuan/vo/auth/OAuthExchangeVO.java) 和 [ReviewQueueVO](DriftingLeaves-domain/src/main/java/com/xuan/vo/stats/ReviewQueueVO.java)。
- 涉及字段缺省、显式清空或自定义校验时，用 `@Getter`、`@Setter` 或明确类型的访问方法控制读写。不要让自动生成的 setter 绕过校验或改变请求契约。服务和组件按职责使用 `@RequiredArgsConstructor` 等注解。
- 数据类字段用中文 Javadoc 说明业务含义、可空条件和状态值。通过标准的 `getXxx()`、`isXxx()` 访问属性。调整类型时同步检查构造调用、JSON 字段名和类型、空值省略、Redis 读写、MyBatis 属性绑定及测试。
- 对密码、验证码、令牌、授权地址和会话摘要等敏感字段使用 `@ToString.Exclude` 或显式指定可输出的字段。响应能否返回某个字段由 VO 和序列化配置决定。

### 复用统一配置

- 业务取时注入 `TimeConfig` 提供的 `Clock`，数据库时区只在 `app.database-zone` 配置。工作台和报表共用 `StatisticsCalendar` 将 UTC 统计日换算为数据库查询区间，日期对象和 Mapper 不接收额外时区参数。
- 接口日期、时间和日期时间使用对应的 Java 时间类型。MVC 与 Jackson 共用 `spring.mvc.format`，动态 JSON 需要解析时复用 `ApiTimeFormats`。数据库固定格式和第三方协议在读写边界转换。不要在 DTO、VO 或业务方法重复声明格式和默认时区。
- 正整数 ID 字符串共用 `@DecimalId`，必填和集合大小由各接口约束。响应中的 ID、计数和字节数由 `JacksonConfig` 统一输出十进制字符串，避免重复添加 `@JsonFormat`。调整规则时核对分页、音频时长、审计和缓存的实际类型。
- 缓存名由 `CacheNames` 统一维护，有效期在 `RedisConfig` 中配置。共用默认有效期的缓存直接复用默认配置。重复的缓存清理范围可按业务合并，保留事务提交、回滚和再次读取的行为。
- 新增配置前先检查 `application.yml` 和对应配置类。修改公共规则时，至少用一组非默认配置验证调用方，保留接口对缺省、显式空值和敏感字段的不同要求。

### 业务代码

- 延续同包风格，使用 UTF-8、4 个空格缩进、显式类型和明确的泛型。类名用大驼峰，方法和变量用小驼峰，常量用大写字母加下划线。集合名称体现内容，例如 `roleIds`、`enabledUsers`。区分记录、ID 和变更前后的集合，例如 `originalRoles` 和 `selectedRoleIds`。
- 方法名说明要做什么。优先用简单判断提前处理异常和空结果。一个方法里有多段独立业务时，按用途拆成私有方法。不要为几行简单逻辑增加通用工具类或多层转发。
- 沿用项目的返回对象、错误码、参数校验和日志写法。区分未传字段、显式传入 `null` 和空列表。查询用 `debug`，后台写入成功用 `info`。高频浏览采集和在线票据签发保留 `debug`。采集表单字段时必须显式设置 `fieldsKey`。按业务目标筛选审计表单和授权码，按实际表单校验状态取值。参数改名时同步核对 SpEL 和展示白名单。日志只记录排查需要的信息，不记录密码、验证码、令牌或完整敏感请求。

## 4. 中文注释怎么写

1. 类和接口用一句话说明职责。业务方法写中文 Javadoc，接口说明调用规则，实现类说明关键处理。写清每个 `@param` 的含义，返回值有特殊情况时在 `@return` 中说明。无返回值的方法省略 `@return`。
2. 多步骤方法在对应代码上方用 `// 1. ...`、`// 2. ...` 分点说明。每点只讲一个动作，优先解释为什么要按这个顺序做、失败时保留什么、哪些数据不能动。
3. 用短句和日常说法。例如写“先查受影响的账号，删掉关联后就查不到了”。简单赋值、普通 getter 和一眼能看懂的判断不用逐行翻译。
4. XML 在复杂语句和复用片段前说明联表、筛选或排序的原因。长字段列表逐列换行，较长的 GROUP BY、ORDER BY 和固定值列表分行排列，JOIN 和 ON 分行，CASE、子查询与动态标签按层级缩进。测试注释说明场景和预期。修改规则时同步更新附近的注释，避免保留过时的版本说明。

例如，批量修改账号状态时可以这样说明关键步骤。

```java
/**
 * 批量启用或停用账号。
 *
 * @param userIds 要修改的账号 ID 列表
 * @param status 目标状态，1 启用，0 停用
 */
@Override
@Transactional(isolation = Isolation.READ_COMMITTED)
public void batchUpdateUserStatus(List<Long> userIds, Integer status) {
    // 1. 核齐整批账号，跳过状态已经相同的账号，保留它们的更新时间和登录状态。
    List<Long> changedUserIds = requireUsers(userIds).stream()
            .filter(user -> !status.equals(user.getStatus()))
            .map(SysUser::getUserId)
            .toList();
    if (!changedUserIds.isEmpty()) {
        int updated = userMapper.update(SysUser.builder()
                .status(status)
                .build(),
                new LambdaUpdateWrapper<SysUser>()
                        .in(SysUser::getUserId, changedUserIds));
        // 跳过原本就符合的记录时，也要确认整批目标仍然存在。
        if (updated < userIds.size()) {
            requireUsers(userIds);
        }
    }

    // 2. 按整批修改后的结果检查管理员，通过后才安排注销。
    adminGuard.checkLastAdmin();
    saTokenGrantCache.revokeAfterCommit(changedUserIds);
}
```

## 5. 业务保护与验收

- 改动包名、类型或方法后，联查 XML 映射、序列化、缓存兼容性、审计表达式和测试，同步 `docs/architecture/` 分册与离线索引。
- `LayerStructureTest` 检查包结构和响应类型，`InfrastructureTest` 验证服务注入。运行 `mvn verify` 时只将 `TEST_REDIS_PORT` 指向独立测试实例。

- 后台入口、操作权限和数据归属分别检查。菜单只控制入口展示，不能授予操作权限。角色名称和固定 ID 不授予特权。
- 按[业务写入与并发处理指南](docs/write-concurrency.md)开发。沿用 Sa-Token 请求鉴权，业务读写使用普通查询、条件更新和唯一约束。需要一起成功的多步操作放在同一事务内。业务查询不加 `FOR UPDATE`，不让普通写入等待管理权限记录，也不改用其他互斥手段串行化业务。
- 账号、角色和权限变更按本事务能看到的整批结果检查最后管理员。涉及注销时等事务成功提交后再执行。已有 WebSocket 连接同步、验证码原子消费、限流和去重各自保留。
- 修改表字段时同步核对[初始化 SQL](db/init/drifting_leaves_v2.sql)、domain 实体、查询字段、测试数据和接口说明。不要直接在业务库或已有 Redis 上做回归。
- 先跑相关专项，再从仓库根目录运行 `mvn -o -B verify`。使用隔离 H2、仅监听回环地址的临时 Redis 和邮件替身。通过 `TEST_REDIS_PORT` 指定临时端口，结束后只清理本次启动的实例。
- 核对正常、异常、越权和受影响的已有流程。涉及缓存时检查第二次读取，涉及并发写入时检查撤权、回滚和提交后的结果。需要复现特定顺序时，用有超时的测试同步点或 H2 触发器控制时序，并断言中间状态和最终结果。竞争连接只允许打开当前测试内存库，核对实际影响行数。保留有效断言，记录实际通过、失败和跳过的项目。
- 验收通过后按改动范围更新 [README](README.md)、[API 分册](docs/api/API.md)、[架构及离线导航](docs/architecture/README.md) 和开发进度手册。提交前检查差异和文件清单，排除构建产物、本地配置与凭证。
