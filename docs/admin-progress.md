# DriftingLeaves · Admin 开发进度手册

**已完成 20 / 38 项（52.6%）**　·　18 项未开始　·　0 项进行中　·　更新于 2026-12-28

**下一项为 [E01 邮件订阅管理](#group-e)**。A、B、C、D 组已完成。客户端接入前请核对 [A03 分类与标签](#a03-integration)、[B01 权限字典](#b01-integration)、[B02 菜单树与同级排序](#b02-integration)、[B03 角色与权限分配](#b03-integration)、[B04 账号资料、换邮箱与分配角色](#b04-integration)、[B05 批量启停与删除账号](#b05-integration)、[B06 手机设备与强制退出](#b06-integration)、[B07 操作日志查询与清理](#b07-integration)、[C01 文件库与上传](#c01-integration)、[C02 原文件与展示图](#c02-integration)、[C03 音频解析](#c03-integration)、[C04 文件删除](#c04-integration)和 [D01～D06 站点、简历与友链](#d-integration)的对接记录。

[进度维护](#maintenance) · [开发约定](#rules) · [验收记录](#evidence) · [MySQL 授权调整](#mysql-authorization) · [API 总览](api/API.md) · [架构导航](architecture/README.md)

<a id="mysql-authorization"></a>

## MySQL 授权与开发配置

2026-12-27 完成 B01～B05 授权复核。下文原批次记录保留当时的验证范围，现行规则以本节和[系统契约](api/API_SYSTEM.md#roles)为准。

- **开发配置**　新环境只使用当前初始化脚本和 `application.yml`。登录有效期由 [SessionClient](../DriftingLeaves-server/src/main/java/com/xuan/security/session/SessionClient.java) 统一指定。注册角色只在配置文件中设置默认值，留空即关闭。
- **结构与策略**　沿用[初始化脚本](../db/init/drifting_leaves_v2.sql)中的三张多对多关系表和 `data_scope`。初始角色可替换，名称和 ID 不授予权限。[SecurityConst](../DriftingLeaves-server/src/main/java/com/xuan/security/SecurityConst.java) 按码维护 86 项防删、18 项恢复必需和 7 项注册允许权限。见[授权检查](architecture/storage.md#authorization-policy)。
- **写入保护**　[AdminGuard](../DriftingLeaves-server/src/main/java/com/xuan/security/authorization/AdminGuard.java) 先锁定并核齐恢复权限，再锁业务目标。缺少任一项即拒绝。账号、角色、权限变更按整批最终状态检查同一启用账号的全部 `ALL` 授权，允许跨角色合并。停用项必须在事务内恢复，否则返回 `409 LAST_ADMIN` 并回滚。
- **注册边界**　`REGISTRATION_ROLE_CODE` 默认留空。仅预留同事务候选校验，要求启用、`SELF`、无菜单且权限均在允许清单内。停用的危险权限和悬空关联也拒绝。未开放注册，后台新增仍默认无角色。
- **隔离回归**　沿用 [B05 命令](#b05-integration)，每轮使用 H2、只绑定 `127.0.0.1` 随机端口的临时 Redis（`TEST_REDIS_PORT`）和邮件替身。专项 183 项，全量 `mvn -o -B verify` 218 项并打包，两轮均为 0 失败、0 错误、0 跳过。报告在 `DriftingLeaves-server/target/surefire-reports/`。覆盖双端 HTTP、原始种子与错开主键、同名重建无特权、缺行与停用、逐项撤权、并发改权后重验注册候选、会话与审计。
- **MySQL 8.0.34**　临时实例关闭 TCP，使用独立命名管道。分别完整导入参考脚本及本项目脚本（后者只改测试库名）。按 `RoleMapper.xml` 查询验证三组权限码、单账号跨角色合并、缺失与停用、尾随空格、双连接锁等待和提交后当前读。第二笔撤权会导致无人满足，验证程序回滚该笔。旧快照下也拒绝刚提交的菜单、悬空关联及越权授权。HTTP 与完整事务由 H2 验证。
- **范围**　七份 API 分册与离线导航的 172 个 HTTP 操作和 1 个 WebSocket 入口一致。临时实例均已停止。未操作业务库、已有 Redis 或真实外部服务，未修改客户端，未运行浏览器或 Android 真机联调。

## 开发顺序与进度

按任务编号统计，共 37 项开发、1 项回归。表中顺序是建议，具备前置条件的任务可以穿插安排。

| 模块 | 任务范围 | 已完成 / 总数 | 主要交付 |
| --- | --- | ---: | --- |
| [A　登录与接入](#group-a) | A01–A03 | 3 / 3 | 验证码、会话、分类标签回归 |
| [B　用户与系统](#group-b) | B01–B07 | 7 / 7 | 权限、菜单、角色、账号、设备、日志 |
| [C　文件与图片](#group-c) | C01–C04 | 4 / 4 | 上传、预览、展示图、音频解析、存储清理 |
| [D　站点、简历与友链](#group-d) | D01–D06 | 6 / 6 | 配置、名片、社交、经历、技能、友链 |
| [E　内容与订阅](#group-e) | E01–E06 | 0 / 6 | 订阅、文章、回收站、曲库 |
| [F　审核与工作台](#group-f) | F01–F03 | 0 / 3 | 评论、私密留言、待审队列、移动提醒 |
| [G　访客与统计](#group-g) | G01–G05 | 0 / 5 | 封禁、浏览明细、趋势报表、未知路由 |
| [H　个人中心与第三方账号](#group-h) | H01–H04 | 0 / 4 | 资料、邮箱、密码、OAuth 登录与绑定 |

**接口统计**　规划中的 `/admin` 操作有 116 个。分类、标签占其中 10 个规划操作，联调以现有 13 个接口为准，统一归入 A03 回归。其余 106 个后台操作、16 个共享操作和 1 个公开展示图读取操作合计 123 个开发操作。A01、A02 覆盖其中 5 个共享操作，B01～B07 分别覆盖 5 个、6 个、6 个、4 个、2 个、3 个和 4 个后台操作，C01～C04 覆盖 6 个后台操作和 1 个公开展示图操作，D01～D06 分别覆盖 2、2、6、7、6、7 个后台操作，累计完成 72 个开发操作，剩余 51 个。A03 只计回归任务。

各模块末尾可展开查看 HTTP 方法、路径和用途。路径统一省略 `/api`。每项的契约链接列出请求参数、返回字段和权限细节。

<a id="maintenance"></a>

## 进度维护

1. 按编号更新原条目。开始开发时标为“进行中”，实现已落地但验收未结束时标为“待验证”或“待回归”，注明剩余事项。
2. **每完成一项就更新一次**。对应验收通过后，将该项的 `[ ]` 改为 `[x]`，状态改为“已完成”，在[验收记录](#evidence)追加日期、编号和可复核的依据。一次负责多个编号时逐项记录。
3. 同步页首进度、模块计数、剩余操作数和下一项。多人或多窗口协作时先读最新内容，合并其他任务的进度。回归任务只计任务数，避免重复统计现有接口。

<a id="rules"></a>

## 开发约定

代码分层、命名、中文分点注释和验收示例见[后端开发约定](../AGENTS.md)。

- 开工前先核对工作区、当前接口与相关测试，保留其他窗口的改动。延续分类、标签、Home 和 CV 的代码组织、中文注释与日志风格。
- Controller 处理接入，Service 负责业务、事务与权限范围，Mapper 读写数据。按实际用例创建类型。有对应实体的服务统一使用 `IService<T>`、`ServiceImpl<M, T>` 和 `BaseMapper<T>`。单表读写优先用 MyBatis-Plus，联表、加锁和批量排序等复杂 SQL 写在 [MyBatis XML](architecture/storage.md) 中。
- 管理网页和 Android 复用同一组业务接口。角色、菜单、操作权限和 `SELF` / `ALL` 数据范围由数据库决定，分别校验后台入口、具体操作与数据归属。
- 每项核对成功路径、异常、越权及受影响的旧业务，记录实际执行与跳过范围，按需同步接口文档和架构图。详见[开发与测试检查](architecture/changes.md)。

<a id="evidence"></a>

## 验收记录

| 核验日期 | 编号 | 验收依据与范围 |
| --- | --- | --- |
| 2026-12-26 | A01 | [AuthController](../DriftingLeaves-server/src/main/java/com/xuan/controller/auth/AuthController.java) 和 [AuthApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/auth/AuthApiTest.java) 覆盖图形码校验、并发消费、邮件码用途隔离、过期、限流和发送失败。邮件使用测试替身，未实发。 |
| 2026-12-26 | A02 | [AuthController](../DriftingLeaves-server/src/main/java/com/xuan/controller/auth/AuthController.java)、[MeController](../DriftingLeaves-server/src/main/java/com/xuan/controller/me/MeController.java) 和 [AuthApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/auth/AuthApiTest.java) 覆盖两种登录、账号与授权恢复、终端隔离、换号保护和退出当前会话。 |
| 2026-12-26 | A03 | 新增 [AdminTaxonomyApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminTaxonomyApiTest.java) 12 项，覆盖两端登录后的 13 项操作、入口与逐项撤权、只读作者、凭据隔离、换号、冲突、缓存和异步审计。用 103 条分类和 103 条标签检查跨页选项与隐藏项回显，101 条分类检查跨端排序，外键阻止删除时核对整批关联回滚。见[对接记录](#a03-integration)。 |
| 2026-12-26 | B01 | [AdminPermissionController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminPermissionController.java) 和 [PermissionServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/PermissionServiceImpl.java) 接入 5 个操作。[AdminPermissionApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminPermissionApiTest.java) 新增 15 项，覆盖双端权限与换号、输入校验、唯一约束、固定码、菜单引用、整批回滚、角色关联清理、并发保护、多端会话和审计。见[复核与对接记录](#b01-integration)。 |
| 2026-12-26 | B02 | [AdminMenuController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminMenuController.java) 和 [MenuServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/MenuServiceImpl.java) 接入 6 个操作。[AdminMenuApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminMenuApiTest.java) 新增 18 项，覆盖双端鉴权、完整表单、初始化菜单、父子关系和循环、跨端排序、叶子删除、整批回滚、并发写入、B01 引用保护、本人授权树和审计。见[复核与对接记录](#b02-integration)。 |
| 2026-12-26 | B03 | [AdminRoleController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminRoleController.java) 和 [RoleServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RoleServiceImpl.java) 接入 6 个操作。[AdminRoleApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminRoleApiTest.java) 新增 22 项，[SaTokenAuthorizationTest](../DriftingLeaves-server/src/test/java/com/xuan/security/authorization/SaTokenAuthorizationTest.java) 增加 1 项，覆盖双端分权、授权替换、范围、并发与回滚、会话和审计。见[复核与对接记录](#b03-integration)。 |
| 2026-12-27 | B04 | [AdminUserController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminUserController.java) 和 [UserServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/UserServiceImpl.java) 接入 4 个操作，换绑由 [AccountServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/AccountServiceImpl.java) 处理。[AdminUserApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java) 新增 25 项。见[复核与对接记录](#b04-integration)。 |
| 2026-12-27 | B05 | [AdminUserController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminUserController.java) 和 [UserServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/UserServiceImpl.java) 接入批量启停和物理删除。[AdminUserApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java) 新增 17 项，[HomeApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/analytics/HomeApiTest.java) 新增 1 项。见[复核与对接记录](#b05-integration)。 |
| 2026-12-27 | MyBatis-Plus 复核 | [实体与 Mapper](architecture/storage.md) 已核对 26 个 Mapper、14 个实体服务和 10 个 XML。分类接口与缓存专项 15 项、全量 `mvn -o -B verify` 218 项均通过，无失败、错误或跳过。使用 H2、回环随机端口临时 Redis 和邮件替身。 |
| 2026-12-27 | 开发版本清理 | 全量 `mvn -o -B verify` 通过 218 项，失败、错误、跳过均为 0。临时 MySQL 8.0.34 空库建表 32 张，核对留言表 14 个映射字段、留言写入与审核、友链来源约束。未新增开发操作。 |
| 2026-12-27 | B01～B05 复核 | [授权表与权限规则](#mysql-authorization)通过专项 183 项、全量 218 项及临时 MySQL 双连接验证。不新增开发操作。 |
| 2026-12-27 | B06 | [AdminUserController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminUserController.java) 和 [SessionServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/SessionServiceImpl.java) 接入手机会话列表、撤销单台与全部退出。[AdminUserApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java) 新增 12 项，专项 195 项、全量 230 项通过。见[复核与对接记录](#b06-integration)。 |
| 2026-12-27 | B07 | [AdminLogController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminLogController.java) 和 [OperationLogServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java) 接入类型、分页、详情和指定清理。[AdminLogApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminLogApiTest.java) 新增 20 项，专项 215 项、全量 250 项通过。见[复核与对接记录](#b07-integration)。 |
| 2026-12-27 | 全局时间格式复核 | [统一时间配置](#date-time)覆盖登录和本人资料、后台管理、手机会话、日志筛选和在线快照。专项 191 项、全量 251 项通过。未新增开发操作。 |
| 2026-12-27 | B07 代码归属复核 | [OperationLogServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java) 通过私有方法筛选展示参数、统计选中数量和处理错误码。`AdminLogApiTest` 专项 20 项、全量 `mvn -o -B verify` 251 项通过，均无失败、错误或跳过。接口和任务计数不变。 |
| 2026-12-27 | C01 | [AdminFileController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminFileController.java) 和 [FileServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileServiceImpl.java) 接入文件分页、详情和单文件上传。新增 32 项，最终专项 127 项、全量 283 项通过，无失败、错误或跳过。见[复核与对接记录](#c01-integration)。 |
| 2026-12-27 | C01 命名与注释复核 | [IFileStorageService](../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileStorageService.java) 与 [FileStorageServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileStorageServiceImpl.java) 按项目约定配对。专项 132 项、全量 284 项通过，接口和任务计数不变。见[复核记录](#c01-integration)。 |
| 2026-12-27 | 既有代码风格复核 | 统一原有 53 个 DTO、VO 的中文注释，补充业务步骤和测试场景说明，改用显式类型。专项 268 项、全量 284 项通过。[复核记录](#existing-style-review)。接口和任务计数不变。 |
| 2026-12-27 | C02 | [文件读取实现](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileReadServiceImpl.java)接入后台原文件和公开展示图。新增 7 项，专项 139 项通过，失败、错误、跳过均为 0。见[对接记录](#c02-integration)。 |
| 2026-12-27 | C03 | [音频服务](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/AudioMetadataServiceImpl.java)接入上传解析与重解析。新增 15 项，专项 154 项通过，失败、错误、跳过均为 0。见[对接记录](#c03-integration)。 |
| 2026-12-27 | C04 | [文件服务](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileServiceImpl.java)初次接入逐项删除，当前行为以最新 C04 复核为准。C 组最终专项 169 项、全量 321 项通过并打包，均为 0 失败、0 错误、0 跳过。见[验收与双端对接](#c04-integration)。 |
| 2026-12-27 | 数据类与依赖命名复核 | 生产代码中的 14 个 `record` 改为普通类，补全依赖名称。业务专项 277 项、配置专项 14 项、全量 321 项通过。见[复核记录与原查询对照](#data-class-review)。任务和操作计数不变。 |
| 2026-12-28 | C04 存储清理复核 | 调整为先删除实际文件，再逐项清除记录。移除引用登记与删除任务，保留按原 ID 重试。专项复验 169 项、全量 321 项通过。[验收与双端接入](#c04-integration)。任务与操作计数不变。 |
| 2026-12-28 | 开发期兼容逻辑与本地库复核 | 清除审计旧格式读取分支，核对 30 张表与唯一初始化总脚本。专项 244 项、全量 323 项通过。见[复核记录](#development-schema-review)。任务与操作计数不变。 |
| 2026-12-28 | 单表查询、命名与校验复核 | 5 条单表查询改用 MyBatis-Plus，菜单维护与角色授权共用校验规则。专项 294 项、全量 326 项通过。见[复核记录](#mapper-style-review)。任务和操作计数不变。 |
| 2026-12-28 | 业务分包与资源迁移 | [30 个实体和 26 个 Mapper](architecture/packages.md#mapper-index) 按业务归类，IP 解析和两份地址库移入 server。[API 文档](api/API.md)与[初始化脚本](../db/init/drifting_leaves_v2.sql)移出运行资源。专项 162 项、全量 `mvn -o -B verify` 326 项全部通过，失败、错误、跳过均为 0。使用 H2、回环临时 Redis 和邮件替身，实例均已停止。已核对运行包、10 份 XML、3 份 Lua、2 份 XDB 和离线导航的 173 个入口。接口与任务计数不变。 |
| 2026-12-28 | D01 | [AdminConfigController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminConfigController.java) 与 [ConfigServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ConfigServiceImpl.java)。`configVisibility`、`invalidConfigs` 核对三键白名单、JSON 类型与容量、严格日期、策略私有、历史审核结果和三站来源。见[双端验收](#d-integration)。 |
| 2026-12-28 | D02 | [AdminProfileController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminProfileController.java) 与 [OwnerProfileServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/OwnerProfileServiceImpl.java)。`ownerProfile`、`invalidProfile`、`displayImage` 验证首次保存与清空、公开邮箱独立、网址、图片授权和三站连续读取。见[双端验收](#d-integration)。 |
| 2026-12-28 | D03 | [AdminSocialController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminSocialController.java) 与 [SocialServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SocialServiceImpl.java)。`socialVisibility`、`invalidSocial`、`catalogOperations` 验证单收件人邮箱、图标键、隐藏项参与排序和公开资料过滤。见[双端验收](#d-integration)。 |
| 2026-12-28 | D04 | [AdminExperienceController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminExperienceController.java) 与 [ExperienceServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ExperienceServiceImpl.java)。`experienceVisibility`、`experienceLimits`、`batchLimits` 验证三种类型、日期、65535 字节边界、原文和过滤后的 HTML、分页总数及单独排序。见[双端验收](#d-integration)。 |
| 2026-12-28 | D05 | [AdminSkillController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminSkillController.java) 与 [SkillServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SkillServiceImpl.java)。`skillVisibility`、`staleOrderAfterInsert`、`batchRollback` 验证公开分页和同序项、图片、隐藏项、等锁过期排序及外键阻断整批回滚。见[双端验收](#d-integration)。 |
| 2026-12-28 | D06 | [AdminLinkController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminLinkController.java) 与 [FriendLinkServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/FriendLinkServiceImpl.java)。`linkBinding`、`linkAccountDeletion`、`concurrentApplicant` 验证三状态、双来源、筛选、换绑与解绑、并发唯一冲突、删号保留来源和后台操作不改申请次数。见[双端验收](#d-integration)。 |
| 2026-12-28 | 单表读写复核 | 核对 26 个 Mapper、20 个实体服务，7 条单表加锁查询改用 Lambda，4 处写入改用主键方法。专项 277 项、全量 376 项通过。见[复核记录](#mp-crud-review)。任务与操作计数不变。 |

<a id="mp-crud-review"></a>

**单表读写复核**　2026-12-28，三个模块共 260 份生产 Java 源文件。26 个 Mapper 均继承 `BaseMapper`，20 个实体服务的接口与实现使用 `IService` 和 `ServiceImpl`。分类、标签、社交链接、简历经历、技能和友链只查主键并按原有顺序加锁。标签资料和账号邮箱使用 `updateById`，站点配置与站长名片按固定主键使用 `saveOrUpdate`。保留授权查询的缓存刷新、联表、批量排序与写入、访客合并，见[数据访问说明](architecture/storage.md)。

```powershell
mvn -o -B '-Dtest=AdminSiteApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AdminUserApiTest,AdminLogApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AuthApiTest,HomeApiTest,CvControllerTest,SaTokenAuthorizationTest,SpringCacheTest,TimeFillTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **结果**　专项 14 个测试类共 277 项，全量 28 个测试类共 376 项，两轮均为 0 失败、0 错误、0 跳过。新增 [clearOptionalFieldsOnUpdate](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminSiteApiTest.java) 验证配置说明和名片可选字段清空，复查创建时间与公开读取。复验双端权限、邮箱换绑、批量回滚、排序、并发撤权和缓存再次读取。报告在 `DriftingLeaves-server/target/surefire-reports/`。
- **边界**　每轮使用隔离 H2、`TEST_REDIS_PORT` 指向仅绑定 `127.0.0.1` 随机端口的临时 Redis 和邮件替身，结束后只清理本轮实例。已核对运行包与离线导航中的 13 份 Mapper XML，共 27 条映射语句。未在 MySQL 实例上验证锁行为，未访问业务库、已有 Redis 或真实外部服务。接口契约及双端接入方式不变。

<a id="d-integration"></a>

**D01～D06 后台验收与双端接入**　2026-12-28，使用隔离 H2、仅监听 `127.0.0.1` 随机端口且关闭持久化的临时 Redis、`JavaMailSender` 替身、临时本地存储与 OSS SDK 替身。每轮将 `TEST_REDIS_PORT` 指向新实例，在仓库根目录执行，结束后仅停止该实例。

```powershell
mvn -o -B '-Dtest=AdminSiteApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B '-Dtest=AdminSiteApiTest,HomeApiTest,CvControllerTest,AdminUserApiTest,AdminFileApiTest,AdminOssFileApiTest,AdminLogApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **结果**　[AdminSiteApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminSiteApiTest.java) 分阶段独立通过 6、17、33、46 项，再补充审计详情、排序等待和非法表单后共 49 项。最终关联专项通过 219 项，全量 28 个测试类通过 375 项并打包，均为 0 失败、0 错误、0 跳过。以上有重复覆盖，不累加。逐项结果见 `DriftingLeaves-server/target/surefire-reports/`。
- **两端**　管理网页带管理站来源和 Cookie，Android 带 Bearer。30 项共用 `/api/admin` 路径，写请求用当前登录账号 ID 填写 `X-Expected-User-Id`，遗漏 400、换号 409。核验入口、逐项权限、适用的 `ALL` 范围、博客凭据拒绝、等锁后撤权提交与回滚、成功及失败审计。配置日志只展示键和公开标记，友链审核不采集完整表单。
- **读写联动**　配置和名片、社交、经历、技能通过现有公开接口连续读取。公开结果直接查库，响应使用 `no-store`。图片校验沿用文件授权，使用他人图片要求 `blog:file:query` 全部范围。C04 允许删掉使用中的文件，原地址保留，重新保存须换图或清空。图标键按 [`app.icon-keys`](api/API_SITE.md#catalogs) 校验，部署时与客户端注册表核对。
- **批量与并发**　社交、技能取未筛选列表，经历、友链凭查询和编辑权限取 `GET …/order`。四类各验 101 条完整排序、100 条状态与删除、缺项、重复、过期、多余 ID 和同序重排。友链新增及编辑的并发绑定各有一方成功、另一方返回 409。申请人省略保留、显式 `null` 解绑。B05 删号只解除绑定并清除该账号的配额记录。
- **核验边界**　已核对 [API 分册](api/API_SITE.md)、[架构](architecture/site.md)及[离线导航](architecture/index.html)的 172 个 HTTP 操作与 1 个 WebSocket 入口，对照源码检查 JAR 中 6 个后台控制器、14 份 Mapper XML、3 份 Lua 和 2 份 XDB，未打入 API 文档和初始化 SQL。未运行 MySQL 实例、浏览器或 Android 真机，未访问业务库、已有 Redis 或真实外部服务。未修改客户端。公开友链、本人申请和跨日额度执行留待相应入口开发。

**A03 复核**　使用 H2、仅绑定回环随机端口的独立 Redis 和 `JavaMailSender` 测试替身，未实发邮件。设置 `TEST_REDIS_PORT` 指向该测试实例后，在仓库根目录执行以下命令。针对性回归通过 59 项，含新增 12 项、[AdminTaxonomyListTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminTaxonomyListTest.java) 20 项、认证 12 项、授权 12 项和缓存 3 项。全量回归通过 109 项，包含上述 59 项。两次均为 0 失败、0 错误、0 跳过。报告位于 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="b01-integration"></a>

**B01 复核**　2026-12-26 使用 H2、绑定回环随机端口的临时 Redis 和 `JavaMailSender` 替身，未连接业务库或实发邮件。将 `TEST_REDIS_PORT` 指向独立测试实例，在仓库根目录执行以下命令。针对性回归通过 74 项（B01 新增 15 项及 A 组原 59 项），全量通过 124 项，均为 0 失败、0 错误、0 跳过。报告位于 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **原批次保护规则**　当前的共用锁见[授权调整](#mysql-authorization)。[SecurityConst](../DriftingLeaves-server/src/main/java/com/xuan/security/SecurityConst.java) 按 86 个种子权限码精确保护，无需改表。测试从 SQL 读取种子并错开主键，核对清单与预置码一致。[AdminGuard](../DriftingLeaves-server/src/main/java/com/xuan/security/authorization/AdminGuard.java) 当时在同一事务中锁定 `admin` 角色，写入后核验有效账号、`ALL` 范围和 18 项必要权限。失败返回 `409 LAST_ADMIN`，回滚保留原授权和会话。
- **两端对接**　已通过真实 HTTP 登录验证管理网页 Cookie 和 Android Bearer。只读核对旧网页 `Permissions.vue`、`api/permission.js` 及 Android `api/system.ts`、`system-resources.ts`、`MobileSessionModule.kt`。接入 `/api/admin/permissions` 时，列表和授权选项直接取数组，详情用 `?id=…`，编辑需同时提交 `status`，启停改为 `PUT /status`，删除改为 `DELETE ?ids=…`。更新移动端路径白名单，授权变化后受影响账号需重新登录。尚未运行旧网页、Android 实机或模拟器，也未在 MySQL 上复测并发锁。

<a id="b02-integration"></a>

**B02 复核**　2026-12-26 使用独立 H2 内存库、仅绑定本机回环随机端口的临时 Redis 和 `JavaMailSender` 测试替身。设置 `TEST_REDIS_PORT` 指向独立实例，在仓库根目录执行以下命令。专项通过 92 项（B02 新增 18 项及原有 74 项），全量通过 142 项并完成打包，均为 0 失败、0 错误、0 跳过。报告位于 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **验收范围**　两端均通过真实 HTTP 取图、登录和调用 6 项操作，逐项验证入口、操作权限及换号保护。用初始化脚本生成的菜单逐项回存，验证根级和子级从 0 排序、101 项同级完整重排、100 项启停和删除、外键异常时关联回滚。并发用例覆盖反向移动、删除父级时新增子节点、菜单引用与 B01 删除权限竞争。
- **菜单与授权**　维护树包含隐藏和停用节点。后台登录和 `GET /api/me` 只挂接账号拥有完整授权路径的节点。停用上级后整条分支消失，重新启用时保留子节点原状态。删除叶子同时清理角色菜单关联，独立权限、角色权限关系和会话保留。当时菜单写入和 B01 共用管理员角色锁。
- **两端对接**　只读核对旧网页 `api/menu.js`、`Menus.vue`、`ManualOrder.vue`、`router/navigation.js` 和 Android `api/system.ts`、`system-resources.ts`、`MobileSessionModule.kt`。两端使用 `/api/admin/menus`，详情改用 `GET ?id=…` 取数组。编辑一次提交含 `status` 的完整表单，去掉 `menuCode`。批量改用 `PUT /status` 和 `DELETE ?ids=7,12`。从完整维护树提取同级 ID，原 `/sort-order?parentId=…` 读写改为 `PUT /order`，请求体传 `parentId, ids`，根级显式传 `null`。侧栏从 `/api/me` 取 `data.menus`。Android 还需同步原生路径白名单。
- **未实测范围**　组件和图标按旧网页注册表及编辑页选项核对，未运行旧网页、Android 模拟器或实机。并发用例在 H2 的 MySQL 模式下通过，未在 MySQL 上复测锁行为。未连接业务库、业务 Redis 或真实邮件服务。

<a id="b03-integration"></a>

**B03 复核**　2026-12-26 使用独立 H2 内存库、仅绑定回环随机端口的临时 Redis 和 `JavaMailSender` 替身。每轮将 `TEST_REDIS_PORT` 指向新启动的测试实例，在仓库根目录执行对应命令。专项通过 115 项（B03 新增 23 项和原有 92 项），全量通过 165 项并完成打包，均为 0 失败、0 错误、0 跳过。报告位于 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **接口与权限**　通过真实 HTTP 取图登录，管理网页 Cookie 和 Android Bearer 均覆盖六项操作、入口与逐项权限、预期账号和换号。仅提交资料查 `update`，仅提交两组授权查 `grant`，混合提交两者都查。验证旧授权回显、清空说明、空数组撤权、只授接口权限、祖先补齐和上级页面权限，以及每批 100 个角色和两组各 1000 项的边界。
- **保护与并发**　从初始化 SQL 提取角色、权限、菜单和关联，错开内置角色主键回存授权。对管理员的 18 项必要权限逐项撤权，检查 `409 LAST_ADMIN` 与整批回滚。当时 B01、B02、B03 共用管理员角色行锁。验证等待提交后重新核对管理员、权限和父菜单，外键阻止删除或外层事务回滚时保留关系和登录态。无需改表。
- **生效与审计**　验证同一权限跨角色合并、多项权限取交集、`/api/me` 返回的授权树、资料及重复保存保留会话、范围和授权变化后相关账号的网页和手机会话失效。自撤权仍记录操作者，混合 PATCH 记录两项权限。
- **两端对接**　只读核对旧网页 `api/role.js`、`api/resource.js`、`Roles.vue` 和 Android `api/system.ts`、`system-access.tsx`、`system-resources.ts`、`MobileSessionModule.kt`。改用 `/api/admin/roles`，列表与角色选项直接取摘要数组，去掉分页遍历。按 ID 获取详情后回显两组关联。原 `PUT /{id}` 与 `PUT /{id}/grants` 统一为 `PATCH /{roleId}`，单条状态可随资料一起提交。授权时移除已停用项，显式选齐按钮和页面所需权限。批量改用 `PUT /status` 和 `DELETE ?ids=7,12`。Android 需同步调整原生路径和方法白名单。受影响账号会话失效后重新登录。
- **未实测范围**　未启动旧网页、Android 模拟器或实机。锁与并发用例在 H2 的 MySQL 模式下执行，未在 MySQL 上复测。未连接业务数据库、业务 Redis 或真实邮件服务。

<a id="b04-integration"></a>

**B04 复核**　2026-12-27 在根目录执行以下命令。每轮使用独立 H2 内存库、仅绑定 `127.0.0.1` 随机端口的临时 Redis（设置 `TEST_REDIS_PORT`）和 `JavaMailSender` 测试替身。专项通过 145 项（B04 新增 25 项和授权调整后原有 120 项），全量通过 195 项并完成打包，均为 0 失败、0 错误、0 跳过。报告在 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminUserApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **账号与分权**　管理网页 Cookie 与 Android Bearer 均通过 HTTP 取图、登录并调用四项操作。核对入口、预期账号及逐项权限。新增默认无角色，提交 `roleIds` 另查 `assignRole`。PATCH 按字段分权，混合提交同时查 `update` 和 `assignRole`。验证原值、空数组、角色数量、字面筛选、超大 ID、分页和多角色回显，以及密码空白与 UTF-8 上限、唯一冲突、头像校验和脱敏。
- **换绑与订阅**　新增可直接写邮箱。首次补绑和实际换绑均须验码，原地址发码返回 400，仅改大小写不消耗验证码。复用邮箱限流和 Redis Lua，验证双端互用、跨用途和账号隔离、过期、重放、错码与发信失败。验证待确认及有效订阅转为退订、清除验证时间，保留原退订和其他账号记录。订阅写入失败时整次回滚，已用验证码不恢复。当前没有订阅票据兑换入口，验证到旧记录不满足激活条件为止。后续兑换须核对最新申请、账号、邮箱和状态。
- **授权与会话**　与 B01～B03 共用恢复权限行锁。验证同账号合并多角色、同时停用和撤权、等待 B03 提交后按最新授权返回 `409 LAST_ADMIN`。状态或有效授权改变后注销目标账号的管理网页、博客与 Android 会话。重复保存、资料更新、回滚不误注销。自撤权可追溯操作者，混合授权保留两项权限，不记凭据。
- **两端对接**　只读核对网页 `api/user.js`、`api/resource.js`、`Users.vue` 和 Android `api/system.ts`、`system-access.tsx`、`system-detail.tsx`、`system-resources.ts`、`MobileSessionModule.kt`。统一使用 `/api/admin/users`。详情改为 `GET ?id=…`，从 `data.records` 判断有无记录。启用账号选项按 `status=1` 分页，角色选项取 B03 的数组。创建按 201 取账号。旧资料 PUT、单条启停和 `PUT /{id}/roles` 统一改用 `PATCH /{userId}`，仅提交变更字段。分配时提交完整的启用角色 ID 字符串数组，保留原关联时省略该字段。换绑用 `POST /{userId}/email-change-code`，再 PATCH 邮箱及六位字符串码。写入带账号头，Android 同步方法和路径白名单。批量操作和设备管理分别见 [B05](#b05-integration) 和 [B06](#b06-integration)，本人资料仍在规划中。
- **范围**　头像接入外链和展示图校验，公开分区暂约定为 `public/images/`，详见[媒体分册](architecture/media.md)。未使用业务库或已有 Redis，未发送真实邮件，测试实例均已停止。未在 MySQL、真实 OSS/CDN、浏览器、Android 模拟器或真机上联调。未修改客户端。

<a id="b05-integration"></a>

**B05 复核**　2026-12-27 在仓库根目录使用隔离 H2、每轮仅绑定 `127.0.0.1` 随机端口的临时 Redis（`TEST_REDIS_PORT`）和 `JavaMailSender` 测试替身执行。专项通过 178 项，全量通过 213 项并完成打包，均为 0 失败、0 错误、0 跳过。报告在 `DriftingLeaves-server/target/surefire-reports/`。A03 测试在测试事务前准备模拟登录账号，异步审计可读取已提交的账号，原有断言全部保留。

```powershell
mvn -o -B '-Dtest=AdminUserApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest,HomeApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **两端与批量边界**　通过真实 HTTP 登录管理网页和 Android，核对 Cookie、Bearer、博客凭据隔离、后台入口、操作权限、缺少账号头和换号冲突。验证单条与批量、100 个大主键、超限、重复、错误类型、缺失目标、混合状态和重复提交。成功均返回 200、`data=null`，重删返回 404。
- **授权与会话**　先锁恢复权限，再按账号 ID 升序锁整批目标。验证同账号可组合多个 `ALL` 角色、不同账号不能拼接、并发停用后删除最后管理员返回 `409 LAST_ADMIN`。启停只改变化项，实际状态改变和删除在提交后注销目标的管理网页、博客和 Android 会话。原值和回滚保留会话。允许批次包含本人，适用相同保护。
- **删除与审计**　草稿、回收站文章、上传文件、评论、私密留言及两类回复逐项验证整批拒绝。无阻断时清除角色关联、平台绑定、点赞、订阅、友链配额。友链仅解绑，保留他人的文件和头像地址。浏览与操作历史仅解除用户关联。验证在途浏览和异步审计等待删号提交后写空关联，自删在目标快照中保留 `operatorId`。
- **旧客户端对接**　只读核对网页 `Users.vue`、`api/user.js`、`api/resource.js`、`utils/batch.js` 和 Android `api/system.ts`、`system-screen.tsx`、`MobileSessionModule.kt`。旧 `PUT /batch-enable`、`PUT /batch-disable` 合并为 `PUT /api/admin/users/status`，提交 `{"ids":["7","12"],"status":0}`，启用传整数 1。旧 `POST /batch-delete` 改为 `DELETE /api/admin/users?ids=7,12`，单条用 `?ids=7`。写入带 `X-Expected-User-Id`，Android 同步方法和路径白名单。本人被停用或删除后清除本地登录状态。
- **验证范围**　另用全新临时 MySQL 8.0.34、独立命名管道、关闭 TCP，仅导入表结构并构造测试数据。验证 [UserMapper.xml](../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) 的归属检查、关联清理 SQL 及双连接恢复权限锁等待和提交后当前读。HTTP 与完整事务回归使用 H2。七份 API 分册与离线导航的 173 个入口一致，JAR 内 Mapper、SQL、Lua 与源码一致。测试实例已停止。未接触业务库、已有 Redis 或真实外部服务，未修改或运行旧客户端，未在 MySQL 上运行整套 HTTP 测试。

<a id="b06-integration"></a>

**B06 复核**　2026-12-27 在仓库根目录执行以下命令。专项 195 项通过，其中账号接口 54 项。全量 230 项通过并完成打包。两轮均为 0 失败、0 错误、0 跳过。使用隔离 H2 内存库和 `JavaMailSender` 测试替身。每轮新建仅绑定 `127.0.0.1` 随机端口、关闭持久化的临时 Redis，将 `TEST_REDIS_PORT` 指向该端口，用完停止该实例。报告在 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminUserApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest,HomeApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **范围与凭据**　管理网页 Cookie 和 Android Bearer 均通过真实 HTTP 取图、登录及调用三项操作。入口与 `sys:user:update` 均须有效，两者范围取交集。任一项为 `SELF` 时仅能操作本人，越界与账号不存在均返回 404。两个 DELETE 的 `X-Expected-User-Id` 填操作者 ID，缺失返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`。博客、匿名和混合凭据均被拒绝。
- **手机与全部退出**　按目标账号查看有效 Android 会话，最近登录在前，停用或无有效会话时返回 `[]`。重复查看不续期。单台撤销只接受列表中的完整摘要，格式错误返回 400，过期、已撤销、网页和其他账号的摘要均返回 404。全部退出可重复执行。用 `GET /api/me` 核对管理网页、博客网页、多台手机和其他账号的登录状态，并验证撤销后可以重新登录。
- **事务和审计**　撤销先锁恢复权限，重查操作者授权后锁目标账号。等锁期间撤权则拒绝，外层事务回滚保留原会话。两种操作在提交后生效，不改变账号或角色。本人退出后仍能追溯操作者和目标账号，审计区分 `revoke-mobile` 和 `revoke-all`，不记摘要、Cookie 或令牌。
- **管理网页**　只读核对旧 `Users.vue`、`api/user.js`，尚无设备面板。以 `/api/admin/users/{userId}` 为基础路径，`GET /mobile-sessions` 直接取 `data` 数组，按服务端配置的本地时间展示 `authenticatedAt` 和 `expiresAt`，默认格式为 `yyyy-MM-dd HH:mm`。确认后调用 `DELETE /mobile-sessions/{sessionId}` 或 `DELETE /sessions`，均返回 200、`data=null`。单台返回 404 时刷新列表。
- **Android**　只读核对 `system-detail.tsx`、`system-access.tsx`、`MobileSessionModule.kt` 和 `MobileHttp.kt`。保留原生白名单中的 `/users/…` 相对路径，管理请求前缀从 `/api/v1/admin` 改为 `/api/admin`。现有面板显示摘要末 8 位，提交完整 64 位小写十六进制摘要。两端操作本人后先恢复身份，401 时清除本地登录状态，仍在线才刷新设备列表。
- **核对范围**　七份 API 分册与离线导航的 172 个 HTTP 操作和 1 个 WebSocket 入口一致。同步修正导航中角色详情的返回列为 `Role`，未改角色接口。核对 JAR 内 B06 类、Mapper、SQL 和 Lua 与本次构建一致，API 文档按原配置不打入 JAR。未运行 MySQL、浏览器、Android 模拟器或真机联调。未连接业务库、已有 Redis 或真实外部服务，未修改客户端。

<a id="b07-integration"></a>

**B07 复核**　2026-12-27 在仓库根目录运行以下命令。每轮使用隔离 H2、`JavaMailSender` 替身和独立的临时 Redis。Redis 仅绑定 `127.0.0.1` 随机端口，关闭持久化，通过 `TEST_REDIS_PORT` 传给测试，结束时只停止本轮进程。报告在 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=AdminLogApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B '-Dtest=AdminLogApiTest,AdminUserApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest,HomeApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **测试结果**　初跑 18 项，5 项触发登录限流、1 项外键冲突状态码预期有误。按现有测试隔离临时实例内的限流计数，并按统一异常处理核对 400，复跑 18 项通过。补测大 ID 和实际手机撤销后，专项 215 项全部通过，含日志 20 项、账号 54 项。全量 250 项通过并完成打包。专项与全量均为 0 失败、0 错误、0 跳过。
- **权限与终端**　通过真实 HTTP 取图登录，管理网页 Cookie 和 Android Bearer 均覆盖四项操作。验证匿名、博客和混合凭据隔离，入口及操作权限逐项撤销，任意一项降为 `SELF` 即拒绝。查询和清理分权。缺少账号头返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`。
- **查询与详情**　覆盖 12 个类型、七个筛选条件取交集、本地时间筛选与数据库毫秒边界、同一时刻分页、越界空页和大 ID 精度。列表不返回原始参数。详情保留批量目标、数量和自删账号的 `operatorId`。验证历史凭据、嵌套敏感字段、异常原文和损坏快照不回显，实际撤销手机后可追溯目标，详情不含摘要和令牌。
- **清理与留痕**　覆盖仅按 ID 清理、1～100 项、超限与重复、缺失目标、未选项保留和外键冲突回滚。等待授权锁时撤权，写入前重查并拒绝。单条、批量和失败操作各自留痕。用测试表约束单独阻止异步审计插入，核对原删除仍成功。
- **管理网页**　只读核对 `Logs.vue`、`api/log.js`、`api/resource.js`。日志入口使用 `/api/admin/logs`，筛选项取 `GET /types` 数组，列表取 `data.records`。时间选择器按服务端时区提交 `yyyy-MM-dd HH:mm`，空格编码为 `%20`。起点计入、终点排除。数量读列表 `selectedCount`，详情用 `GET /{logId}` 取 `operationData` 对象，允许操作者 ID 为空。
- **Android**　只读核对 `api/system.ts`、`system-screen.tsx`、`system-detail.tsx`、`system-filter-drawer.tsx`、`MobileSessionModule.kt`。同步管理前缀和原生白名单，允许 `GET /logs/types`、`GET /logs`、`GET /logs/{logId}` 和 `DELETE /logs`。两端统一使用 `DELETE /api/admin/logs?ids=7,12`，携带操作者的 `X-Expected-User-Id`。成功返回 200、`data=null`，刷新时可能新增清理审计。
- **核对范围**　七份 API 分册的 172 个 HTTP 操作和 1 个 WebSocket 入口与离线导航一致。已核对 JAR 中的日志类、Mapper XML、SQL 和 Lua，API 文档未打入 JAR。测试实例均已停止，未连接业务库、已有 Redis 或真实外部服务。未实测 MySQL、浏览器、Android 模拟器或真机，未改客户端。

<a id="c01-integration"></a>

**C01 复核**　2026-12-27 在仓库根目录执行。每轮使用独立 H2、邮件替身、临时文件目录和 OSS SDK 替身。临时 Redis 仅绑定 `127.0.0.1` 随机端口，关闭持久化，通过 `TEST_REDIS_PORT` 传入，结束后只停止该轮实例。

```powershell
mvn -o -B '-Dtest=AdminFileApiTest,AdminOssFileApiTest,FileUploadValidatorTest,OssConfigTest,GlobalExceptionHandlerTest,FileStorageServiceImplTest,AdminUserApiTest,AdminLogApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AuthApiTest,SaTokenAuthorizationTest,SpringCacheTest,HomeApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B '-Dtest=AdminFileApiTest,AdminOssFileApiTest,FileUploadValidatorTest,FileStorageServiceImplTest,OssConfigTest,GlobalExceptionHandlerTest,AdminUserApiTest,AdminLogApiTest,SaTokenAuthorizationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **结果**　初测修正了摘要字段计数，补查 AAC 残缺的下一帧。关联专项 253 项、首轮全量 282 项通过。随后补充上传者行锁、并发删号场景和音频截断检查。最终专项 127 项、全量 283 项均为 0 失败、0 错误、0 跳过。新增 [本地 HTTP 14 项](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminFileApiTest.java)、[OSS HTTP 3 项](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminOssFileApiTest.java)、[格式与上限 13 项](../DriftingLeaves-server/src/test/java/com/xuan/validator/media/FileUploadValidatorTest.java)、[本地存储 2 项](../DriftingLeaves-server/src/test/java/com/xuan/service/media/impl/FileStorageServiceImplTest.java)。
- **权限与查询**　管理网页 Cookie、Android Bearer 均通过真实 HTTP 取图登录并调用三项操作。核对匿名、博客和混用凭据，分别撤销入口、查询、上传权限。列表按上传者范围取交集，关键词中字面匹配 `%` 和 `_`。按上传时间和 ID 倒序，越界返回空页。详情越权或不存在返回 404，ID 与字节数使用字符串，时间跟随全局配置。
- **上传与存储**　走 `POST /api/admin/files`，携带当前账号的 `X-Expected-User-Id`，缺失返回 400，换号返回 409。验证三类图片解码、压缩开关、七种静音音频样本、UTF-8 歌词与用途、伪装及体积边界。真实 128 MiB WAV 上传成功，整请求超 129 MiB 返回 413。受限文件 `url=null`，公开图按配置返回 CDN 直链或博客来源下的展示图地址。核验 B04 头像地址、B05 上传者删除保护、并发撤权及删号、本地和 OSS 上传失败清理、异步审计不含文件内容。
- **客户端接入**　只读核对管理网页 `Files.vue`、`api/file.js` 和 Android `api/file.ts`、`MobileSessionModule.kt`。统一使用 `/api/admin/files`，列表读 `data.records`，关键词最多 100 字。普通附件和展示图共用单文件表单 `file, usage?, publicImage?`，旧 `/files/display-images` 改为传 `publicImage=1`，201 响应取 `data.url`。详情直接读 `data.metadata`，不再另调 `/audio-metadata`。移动端同步请求白名单。
- **原批次边界**　C01 验收时只校验音频容器或帧，详情读取已有解析结果，未解析为 `null`。预览、上传解析和删除的后续联动见 [C02](#c02-integration)、[C03](#c03-integration) 和 [C04](#c04-integration)。未改客户端，未实测浏览器、Android 设备、MySQL、真实 OSS 或 CDN。
- **命名与注释复核**　文件存储服务负责本地和 OSS 写入、失败清理，文件记录仍由 `IFileService` 管理。上传及音频校验放在 `validator.media`。2 个 DTO、3 个 VO 共 32 个字段按实体格式补齐中文注释。新增 1 项跨桶清理保护测试，复核服务装配。专项 132 项、全量 284 项均为 0 失败、0 错误、0 跳过。以下为本次复核命令，上方原批次命令的测试类名已同步为现名。

```powershell
mvn -o -B '-Dtest=AdminFileApiTest,AdminOssFileApiTest,FileUploadValidatorTest,FileStorageServiceImplTest,OssConfigTest,GlobalExceptionHandlerTest,AdminUserApiTest,AdminLogApiTest,SaTokenAuthorizationTest,InfrastructureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="c02-integration"></a>

**C02 复核与对接**　2026-12-27 复用 [C01 命名复核](#c01-integration)的专项命令和隔离环境。管理网页 Cookie、Android Bearer 均按上传响应的 `previewUrl` 读取，每段都需携带凭据。本站公开图可匿名 GET 和 HEAD。验证本地整文件、前后区间、越界和多段、公开与私有、权限范围和封禁拦截器接入、存储缺失、OSS 区间与异常关闭。未实测浏览器、设备或真实云服务。

<a id="c03-integration"></a>

**C03 复核与对接**　2026-12-27 复用 [C01 命名复核](#c01-integration)专项命令和隔离环境。用仓库静音样本、临时写入的测试标签和生成的 PNG 验证七种格式与 OGG Opus，覆盖五种状态、毫秒换算、128 MiB WAV、私有封面、歌词、附件登记、存储失败、撤权等待、事务回滚和异步审计。未下载音乐或调用外部服务。

- 管理网页 Cookie、Android Bearer 上传后取详情的 `data.metadata`。重解析调用 `POST /api/admin/files/{fileId}/reparse`，带 `X-Expected-User-Id`，读取 `data` 中的新默认值。查询与上传权限取交集，附件仍归原上传者。失败状态允许手填。
- 隐藏曲目及手填值用 H2 记录核对。重解析更新附件 ID，保留旧文件和曲目。未实现曲库编辑或公开播放，未测浏览器和 Android 设备。

<a id="c04-integration"></a>

**C04 文件删除与存储清理**　2026-12-28 在仓库根目录运行以下命令。专项和全量分别使用 H2、关闭持久化且仅绑定 `127.0.0.1` 随机端口的独立 Redis（`TEST_REDIS_PORT`）、临时文件目录、邮件和 OSS SDK 替身。

```powershell
mvn -o -B '-Dtest=AdminFileApiTest,AdminOssFileApiTest,FileUploadValidatorTest,FileStorageServiceImplTest,OssConfigTest,GlobalExceptionHandlerTest,AdminUserApiTest,AdminLogApiTest,SaTokenAuthorizationTest,InfrastructureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **专项**　首轮 169 项，168 通过、1 失败、0 错误、0 跳过。撤权后详情已返回 403，测试仍期待 200。改为验证拒绝访问，并比较隔离库中撤权前后的整条解析记录。复验 169 项通过，0 失败、0 错误、0 跳过。见[本地 HTTP 测试](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminFileApiTest.java)和 [OSS 替身测试](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminOssFileApiTest.java)。
- **全量**　`mvn -o -B verify` 通过 321 项，0 失败、0 错误、0 跳过，详见 `DriftingLeaves-server/target/surefire-reports/`。核对可执行 JAR 及项目依赖包，未残留旧的引用、删除任务类或 Mapper XML。七份 API 分册与离线导航的 172 个 HTTP 操作和 1 个 WebSocket 入口一致。
- **双端接入**　管理网页 Cookie、Android Bearer 共用 `DELETE /api/admin/files?ids=7,12`，带 `X-Expected-User-Id`。先整批验证 1～100 个不同 ID、权限和上传者范围。批次返回 200 后逐项读 `data.results`。按输入顺序处理，重复删除返回单项 404。中途 401、403 停止并标记剩余项。批次审计保留 ID、状态和首个失败状态码。
- **失败重试**　先在事务外删除本地或 OSS 文件。存储失败返回单项 503，保留记录。对象已不存在时继续删除记录。数据库异常返回单项 500，仅回滚本项数据库变更。实际对象无法回滚，按原 ID 重新删除，仍核验权限与归属。
- **联动**　允许删除已用作头像或曲目内容的文件，业务中保存的地址可能失效。删除原音频同时移除解析结果，保留独立封面和歌词。附件单独删除后详情隐藏对应字段。保留头像校验、删号归属保护、重解析撤权检查和上传失败清理。
- **范围**　临时 MySQL 8.0.34 关闭 TCP，通过独立命名管道在空库执行[初始化脚本](../db/init/drifting_leaves_v2.sql)，核对 30 张表与 30 个实体。临时实例均已清理。HTTP 回归使用 H2，未迁移业务库、未改客户端，未做浏览器、Android 真机、真实 OSS、CDN 或邮件投递联调。

<a id="mapper-style-review"></a>

**单表查询、命名与校验复核**　2026-12-28 以[标签接口](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminTagController.java)和[标签服务](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/TagServiceImpl.java)为参照，核对三个模块的生产代码和测试。

- **数据访问**　26 个 Mapper 均继承 `BaseMapper`。按主键读取账号、历史记录写入前核对账号、查询子菜单、检查权限引用和按指纹读取访客 ID 共 5 条查询改用 Lambda 条件。保留写入前的锁定读取和字段限制。10 份 XML 保留 26 条联表、批量、有序锁定和访客合并语句，见[数据访问说明](architecture/storage.md)。
- **代码风格**　统一后台分页、详情、新增、修改和批量操作的方法名、中文注释及日志。核对 226 个生产 Java 文件、28 个测试文件的类和方法注释。同步[离线导航](architecture/index.html)中 35 个入口的方法名，与控制器、服务接口和实现逐项比对。7 份 API 分册共 173 个入口核对一致。
- **校验规则**　[MenuValidator](../DriftingLeaves-server/src/main/java/com/xuan/validator/system/MenuValidator.java) 校验菜单表单、父链及子节点，角色授权复用父子类型判断。权限、数据范围和锁顺序仍由服务负责。新增 [3 项测试](../DriftingLeaves-server/src/test/java/com/xuan/validator/system/MenuValidatorTest.java)覆盖节点类型、已有循环和隐藏停用的子节点。
- **验收**　首次专项编译发现音频解析结果写入方法未同步改名，修正后在仓库根目录运行以下命令。专项 294 项、全量 326 项通过，均为 0 失败、0 错误、0 跳过。覆盖管理网页 Cookie、Android Bearer、预期账号、权限与并发变更、事务回滚、日志、文件和访客采集。两端 HTTP 契约保持不变。
- **环境**　使用隔离 H2、仅监听 `127.0.0.1` 随机端口的临时 Redis（`TEST_REDIS_PORT`）、独立文件目录、邮件和 OSS SDK 替身。本轮未操作开发库或已有 Redis，未进行真机、真实 OSS 或 MySQL 并发压测。

```powershell
mvn -o -B '-Dtest=MenuValidatorTest,AdminMenuApiTest,AdminUserApiTest,AdminPermissionApiTest,AdminRoleApiTest,AdminLogApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AdminFileApiTest,AdminOssFileApiTest,HomeApiTest,AuthApiTest,SaTokenAuthorizationTest,InfrastructureTest,SpringCacheTest,FileUploadValidatorTest,FileStorageServiceImplTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="development-schema-review"></a>

**开发期兼容逻辑与本地库复核**　2026-12-28 检查三个模块的 225 个生产 Java 文件、配置、Mapper、Lua、建表脚本和相关测试。保留当前客户端使用的 Cookie、Bearer、头像校验、音频重解析和操作审计脱敏。原有禁止访问已移除路由的测试继续执行。

- **操作日志**　[日志服务](../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java)按当前审计切面的格式读取目标。批量 ID 和授权列表只接受十进制字符串数组，单独的计数不再作为列表或详情数量。保留当前菜单表单写入的整数父节点和权限 ID，响应仍用字符串。网页和 Android 的请求路径与字段不变。
- **音频**　重新解析时整行替换本次结果，未提取到的标签返回空值，保留已保存曲目及单独入库的附件。解析器版本仅描述本次解析。
- **本地开发库**　核对后移除空的文件引用表和删除任务表、空留言表中不再使用的编辑时间列。按[初始化总脚本](../db/init/drifting_leaves_v2.sql)同步账号字段和约束、文件用途约束及表字段说明，保留账号和现有数据。另在关闭 TCP 的临时 MySQL 8.0.34 空库执行总脚本，忽略自增起点后 30 张表的 `SHOW CREATE TABLE` 均一致。比对 86 个权限码、83 个菜单码、3 个角色码和 3 个站点配置键，集合一致。源码仅维护一份 SQL。
- **验收**　在仓库根目录执行以下命令。专项 244 项、全量 323 项通过，均为 0 失败、0 错误、0 跳过。新增两项[日志接口测试](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminLogApiTest.java)，核对无效 ID 数组、独立计数和菜单大 ID。全量报告在 `DriftingLeaves-server/target/surefire-reports/`。HTTP 回归使用隔离 H2、仅绑定回环随机端口的临时 Redis（`TEST_REDIS_PORT`）、独立文件目录、邮件和 OSS SDK 替身。未在本地开发库运行回归，未改客户端或调用真实外部服务。

```powershell
mvn -o -B '-Dtest=AdminLogApiTest,AdminMenuApiTest,AdminRoleApiTest,AdminUserApiTest,AdminPermissionApiTest,AdminTaxonomyApiTest,AdminTaxonomyListTest,AdminFileApiTest,AdminOssFileApiTest,SaTokenAuthorizationTest,InfrastructureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="data-class-review"></a>

**数据类与依赖命名复核**　2026-12-27 检查三个模块的生产代码。当时的 32 个表实体均使用普通类。将 [BatchFileResultsVO 及其内部类](../DriftingLeaves-domain/src/main/java/com/xuan/vo/media/BatchFileResultsVO.java)、账号和授权查询结果、在线统计、站点配置、文件校验和音频解析等 14 个 `record` 改为普通类。字段加中文注释，按用途保留只读属性、构造时校验和序列化注解。测试中的会话、操作和验证码图片辅助类型保留原写法。

- **命名**　核对 33 个生产文件中的 69 个依赖字段及其调用，按类型和用途补全名称，例如 `storageProperties`、`fileStorageService` 和 `fileUploadValidator`。同步配置方法的注入参数和注释，见[包树与类清单](architecture/packages.md)。
- **回归**　在仓库根目录执行以下命令。每轮使用 H2、仅监听 `127.0.0.1` 随机端口的临时 Redis（`TEST_REDIS_PORT`）、独立文件目录、邮件和 OSS SDK 替身。核对文件删除结果中的字符串 ID 和项目顺序、账号角色及授权映射、站点配置校验、在线统计和两端鉴权。管理网页与 Android 的请求和响应格式不变，未做真机联调或调用真实外部服务。

```powershell
mvn -o -B '-Dtest=AdminFileApiTest,AdminOssFileApiTest,FileUploadValidatorTest,FileStorageServiceImplTest,OssConfigTest,GlobalExceptionHandlerTest,AdminUserApiTest,AdminLogApiTest,SaTokenAuthorizationTest,InfrastructureTest,AuthApiTest,HomeApiTest,OnlineWebSocketHandlerTest,SiteOriginResolverTest,CvControllerTest,AdminRoleApiTest,AdminPermissionApiTest,AdminMenuApiTest,RateLimitTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B '-Dtest=InfrastructureTest,PaginationTest,SiteOriginResolverTest,TimeFillTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

- **结果**　业务专项两轮各 277 项通过，配置专项 14 项通过，全量 26 个测试类共 321 项通过。每轮失败、错误、跳过均为 0，不累加重复用例。报告见 `DriftingLeaves-server/target/surefire-reports/`。当时核对可执行 JAR 中三个项目模块的 358 个类，无 `record`。
- **原查询对照（历史记录）**　另用关闭 TCP 的临时 MySQL 8.0.34 实例，在可重复读隔离级别下为三张引用相关表各生成 1 万行。用 `EXPLAIN ANALYZE` 和 `performance_schema.data_locks` 检查一个无引用 ID。原查询扫描 1 万行音频元数据，观察到 10,044 条该表的排他记录锁。去掉子查询锁仍扫描 1 万行。在临时表为封面、歌词各建一个索引后，保留锁的查询走两个索引，观察到该表各索引 1 条排他记录锁。只对照查询计划和锁范围，未测生产吞吐量。已清理临时实例。该查询已在后续 C04 调整中移除。

<a id="existing-style-review"></a>

**既有代码风格复核**　2026-12-27 核对三个模块的 249 个 Java 文件和 10 份 Mapper XML。当时为 DTO、VO 补充字段和组件注释，后续统一为[普通类和字段注释](#data-class-review)。复核 21 组服务接口与实现的命名、包路径及装配，保留接口契约和原有 SQL。

在仓库根目录执行以下命令。每轮使用 H2、仅监听 `127.0.0.1` 随机端口的临时 Redis（`TEST_REDIS_PORT`）、邮件替身、独立上传目录及 OSS 测试替身。专项 268 项、全量 284 项均为 0 失败、0 错误、0 跳过，报告见 `DriftingLeaves-server/target/surefire-reports/`。

```powershell
mvn -o -B '-Dtest=*ApiTest,AdminTaxonomyListTest,*ControllerTest,*HandlerTest,InfrastructureTest,SaTokenAuthorizationTest,SaTokenRedisTest,SpringCacheTest,SiteOriginResolverTest,TimeFillTest,RateLimitTest,OssConfigTest,PaginationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="date-time"></a>

**全局时间格式复核**　2026-12-27 移除 6 个 VO 中 12 个时间字段的单独格式和服务层的 UTC 转换。[TimeConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/TimeConfig.java) 读取 `spring.mvc.format.date-time`，由 MVC 和 Jackson 共用格式化器。[TimeFillTest](../DriftingLeaves-server/src/test/java/com/xuan/handler/TimeFillTest.java) 将格式临时改为带毫秒，验证查询参数和 JSON 均跟随配置，并拒绝无效日期。

- **两端对接**　账号、角色、权限、菜单、手机会话、日志和 WebSocket 的 `serverTime` 使用[全局时间格式](../README.md#时间处理)。默认按 `Asia/Shanghai` 展示为 `yyyy-MM-dd HH:mm`，不追加 `Z`。日志查询的 `begin`、`end` 按相同格式提交，包含起点、排除终点。数据库仍按毫秒排序，手机会话有效期仍按真实签发时刻计算。
- **回归**　从仓库根目录使用隔离 H2、仅监听回环随机端口的临时 Redis（`TEST_REDIS_PORT`）和邮件替身运行。首次专项发现无效日期被接受，改为严格解析后复跑通过 191 项。全量通过 251 项并打包，最终两轮均为 0 失败、0 错误、0 跳过。未修改客户端，未进行 MySQL、浏览器或 Android 真机联调。

```powershell
mvn -o -B '-Dtest=AdminLogApiTest,AdminUserApiTest,AdminRoleApiTest,AdminMenuApiTest,AdminPermissionApiTest,AdminTaxonomyListTest,AuthApiTest,HomeApiTest,OnlineWebSocketHandlerTest,TimeFillTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -o -B verify
```

<a id="group-a"></a>

## A　登录与接入

- [x] **A01　图形验证码与邮件验证码** · **已完成** · 2 个操作 · [接口契约](api/API_ACCESS.md#login)
  - 依赖 Redis、限流和邮件服务。
  - 图形码与数学题有效 120 秒，校验一次失效。发码与登录分别取新图，邮件码 5 分钟内仅可使用一次。后台网页和 Android 共用登录用途，与博客隔离。取图与发码分别限流，邮件服务不可用返回 503。

- [x] **A02　登录、恢复身份与退出** · **已完成** · 3 个操作 · [登录](api/API_ACCESS.md#login) · [本人账号](api/API_ACCESS.md#profile)
  - 依赖 A01。
  - 密码与邮箱验证码共用登录入口。管理网页与博客的 Cookie 相互隔离，Android 使用 Bearer。后台要求 `admin:access`，恢复身份时返回有效授权、菜单和数据范围。写入核对预期账号，退出仅撤销当前会话。

- [x] **A03　分类与标签联调回归** · **已完成** · 13 个现有接口 · [现行路径](../README.md#taxonomy) · [规划路径](api/API_ADMIN.md#taxonomy)
  - 依赖 A02。
  - 已用管理网页 Cookie 和 Android Bearer 验证分类 8 项、标签 5 项，核对了管理列表、文章编辑器和筛选栏的源码调用链。[现行接口与规划、旧客户端的差异](#a03-integration)已记录。此项只计一次回归，A03 验收时剩余 118 个开发操作。

<details>
<summary>A 组接口明细 · 5 个开发操作和 13 个回归接口</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| A01 | `GET /auth/captcha` | 获取验证码 |
| A01 | `POST /auth/email-codes` | 发送邮件码 |
| A02 | `POST /auth/login` | 登录 |
| A02 | `GET /me` | 恢复当前身份与授权 |
| A02 | `POST /auth/logout` | 退出当前设备 |
| A03 | `GET /admin/categories` | 分类分页 |
| A03 | `GET /admin/categories/detail/{categoryId}` | 分类详情 |
| A03 | `POST /admin/categories/add` | 新增分类 |
| A03 | `PUT /admin/categories/update/{categoryId}` | 修改分类 |
| A03 | `POST /admin/categories/BatchDelete` | 批量删除分类 |
| A03 | `PUT /admin/categories/BatchUpdateStatus` | 批量显隐 |
| A03 | `GET /admin/categories/sort-order` | 读取排序 |
| A03 | `PUT /admin/categories/BatchUpdateSortOrder` | 保存排序 |
| A03 | `GET /admin/tags` | 标签分页 |
| A03 | `GET /admin/tags/detail/{tagId}` | 标签详情 |
| A03 | `POST /admin/tags/add` | 新增标签 |
| A03 | `PUT /admin/tags/update/{tagId}` | 修改标签 |
| A03 | `POST /admin/tags/BatchDelete` | 批量删除标签 |

</details>

<a id="a03-integration"></a>

### A03　分类与标签对接记录

**验收范围**　用随机端口启动 Spring Boot，经取图、密码登录和真实 MVC 鉴权链，分别以管理网页 Cookie 和 Android Bearer 调用下表全部操作。相邻项目 `DriftingLeavesV2` 仅做源码核对。未运行旧网页、Android 模拟器或实机，未调用尚未实现的文章详情和保存接口。编辑器回显通过 H2 文章关联与接口返回的选项按 ID 匹配验证。

**路径和权限**　现行根路径为 `/api/admin/categories` 和 `/api/admin/tags`。下表仅写根路径后的部分，旧客户端使用 `/api/v1/admin/categories` 和 `/api/v1/admin/tags`，服务端不提供 `/v1` 兼容路由。规划共 10 项（分类 6 项、标签 4 项），列表兼顾按 ID 取详情和读取分类顺序。现行单列两个详情和分类排序读取，共 8 + 5 项。所有请求先查 `admin:access`，再查对应的 `blog:category:*` 或 `blog:tag:*` 具体权限。

| 操作 | 规划 | Web 和 Android 旧调用 | 现行接口 | 操作权限与返回 |
| --- | --- | --- | --- | --- |
| 两类列表 | GET 根路径，数组 | GET 根路径，分页 | GET 根路径 | `query`，返回分页对象 |
| 两类详情 | 列表带 `id` | `GET /{id}` | `GET /detail/{id}` | `query`，返回单条对象 |
| 两类新增 | POST 根路径，201 | POST 根路径 | `POST /add` | `create`，200 和新增对象，无 `Location` |
| 两类修改 | `PUT /{id}` | `PUT /{id}` | `PUT /update/{id}` | `update`，返回修改后对象 |
| 两类删除 | DELETE 根路径，查询串 | `POST /batch-delete` | `POST /BatchDelete` | `delete`，提交 `{ids}`，返回 `null` |
| 分类显隐 | `PUT /status` | `PUT /batch-status` | `PUT /BatchUpdateStatus` | `update`，提交 `{ids,status}`，返回 `null` |
| 分类读顺序 | 复用列表 | `GET /sort-order` | `GET /sort-order` | 同时有 `query` 和 `update`，返回 `{id,label,sortOrder}[]` |
| 分类写顺序 | `PUT /order` | `PUT /sort-order` | `PUT /BatchUpdateSortOrder` | `update`，提交完整 `{ids}`，返回 `null` |

**字段与分页**

- 成功均返回 HTTP 200，响应含 `code="OK"`、`msg`、`data`、`errors=[]`。分页的 `data` 含整数 `page, pageSize`、十进制字符串 `total, totalPages` 和数组 `records`。两类均按名称筛选 `keyword`，分类可再传 `status=0/1`。分类按排序值、ID 升序，标签按 ID 升序。默认每页 10 条，最多 100 条。
- 主键 `categoryId, tagId`、排序项 `id` 及批量 `ids` 元素保持正整数字符串。分类写入 `categoryName, slug, description, sortOrder`，新增可传 `status`，默认展示。修改必须显式传说明，`null` 清空，变更状态另调显隐。标签只写 `tagName, slug`。重名或别名重复返回 `409 UNIQUE_CONFLICT` 和对应字段。两类维护时间为数据库本地时间 `yyyy-MM-dd HH:mm`，与后台账号和操作日志共用全局格式。
- 显隐和删除每批 1～100 个不同 ID。完整排序含隐藏项，不受 100 条限制，缺项或重复整批拒绝。改序后从 0 排列。删除分类清空文章分类，删除标签解除对应关联，保留文章及未选关联。

**相邻客户端需要调整的地方**

- 共用 `GET /api/auth/captcha?type=image`、`POST /api/auth/email-codes`（`purpose=LOGIN`）、`POST /api/auth/login` 和 `GET /api/me`。取图返回 UUID 和纯 PNG Base64，替换 Web 的 43 位标识校验，两端展示时补图片前缀。登录从 `data.account` 取用户、授权和菜单，恢复时直接读 `data`，合并旧的本人、能力和菜单请求。写请求传 `X-Expected-User-Id=account.user.userId`，缺失返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`，刷新身份后由用户确认操作。旧端的 `UNAUTHENTICATED` 分支需识别当前 `401 UNAUTHORIZED`。
- Web 的 `Front/Front-Admin/src/api/category.js`、`tag.js` 经 `resource.js`、`utils/request.js` 发请求，管理列表用 `useList → getPage`，默认每页 10 条。改用 `/api` 和 HTTPS 同站代理，开启凭据传递，保留 `__Host-dl-admin-session` Cookie 和管理站 `Origin`，GET 缺少来源可用 `Referer`。同步调整旧 `/admin/auth` 的登录免账号头判断。跨域时去掉额外的 `Cache-Control` 请求头，现有预检未放行。除 API 封装外，`Categories.vue`、`Tags.vue` 的详情地址、批量工具栏、单条状态同步和 `ManualOrder.vue` 的保存地址也要对应调整。
- Android 的 `App-Android/src/api/category.ts`、`tag.ts` 供 `categories-screen.tsx`、`tags-screen.tsx` 每页加载 20 条。同步调整 `MobileHttp.kt` 的前缀、`MobileSessionModule.kt` 的路径白名单及登录结果解析。取图、发码、登录用 `X-Client: android` 代替旧 `mobile-admin` 路径。分类和标签菜单组件 `content/category/index`、`content/tag/index` 与初始化脚本一致。原生层从 `data.token` 和 `data.account.user.userId` 建立会话，后续仅用 Bearer 和账号头，不混用网页 Cookie 或来源。新增按 200 解包，移除旧 201 和版本化 `Location` 校验。
- Web 的 `ArticleEditor.vue` 和 `Articles.vue` 经 `getOptionsList → getResourceOptions → getOptions`，Android 的 `article-editor-screen.tsx → article-settings.tsx` 和 `article-filter-drawer.tsx` 经 `api/article.ts` 的 `readArticleOptions → nativeSession().read`。两端按各自查询权从第 1 页以每页 100 条合并至 `totalPages`，不筛掉隐藏分类。用 `categoryId → categoryName` 和 `tagIds[] → tagId/tagName` 回显。Android 用文章的 `category, tags` 补齐缺项，Web 无查询权时禁用控件，仍需补齐已选名称并保留原 ID。

<a id="group-b"></a>

## B　用户与系统

- [x] **B01　权限字典** · **已完成** · 5 个操作 · [接口契约](api/API_SYSTEM.md#permissions) · [2026-12-26 验收与对接](#b01-integration)
  - 依赖 A02。
  - 权限码不可改，后端按码保护全部内置权限，禁止删除。菜单占用时拒绝删除。整批变更后仍要保留最后一个有效管理员，提交后注销受影响账号的会话。

- [x] **B02　菜单树与同级排序** · **已完成** · 6 个操作 · [接口契约](api/API_SYSTEM.md#menus) · [2026-12-26 验收与对接](#b02-integration)
  - 依赖 A02、B01。
  - 校验目录、页面、按钮的父子关系，拒绝成环或跨级排序。停用父级隐藏子树，保留独立接口授权。只允许删除叶子。

- [x] **B03　角色与权限分配** · **已完成** · 6 个操作 · [接口契约](api/API_SYSTEM.md#roles) · [2026-12-26 验收与对接](#b03-integration)
  - 依赖 B01、B02。
  - 所有角色统一维护，保留最后一个具备完整管理能力的启用账号。仅改资料时保留原有授权，改授权时一起替换权限和菜单。同一权限合并范围，多项权限取交集。

- [x] **B04　账号资料、换邮箱与分配角色** · **已完成** · 4 个操作 · [接口契约](api/API_SYSTEM.md#users) · [2026-12-27 验收与对接](#b04-integration)
  - 依赖 A01、B03。
  - 新增默认无角色，分配角色独立鉴权。换绑校验操作者、目标账号和邮箱，旧邮箱订阅同步失效。授权不足整次回滚。

- [x] **B05　批量启停与删除账号** · **已完成** · 2 个操作 · [接口契约](api/API_SYSTEM.md#users) · [2026-12-27 验收与对接](#b05-integration)
  - 依赖 B04。
  - 检查整批最终状态，停用撤销全部会话。有文章、文件或发言归属时拒删，保留浏览及审计历史并解除用户关联。

- [x] **B06　手机设备与强制退出** · **已完成** · 3 个操作 · [接口契约](api/API_SYSTEM.md#users) · [2026-12-27 验收与对接](#b06-integration)
  - 依赖 A02。
  - 列表只返回不可用于登录的设备会话摘要。撤销一台手机不影响其他设备，撤销全部会话覆盖网页与 Android。

- [x] **B07　操作日志查询与清理** · **已完成** · 4 个操作 · [接口契约](api/API_SYSTEM.md#logs) · [2026-12-27 验收与对接](#b07-integration)
  - 依赖 A02，复用现有异步审计。
  - 入口和操作权限均须为 `ALL`。支持类型、组合分页和脱敏详情，保留批量目标。只清理指定 ID，失败时整批回滚，清理本身异步留痕。

<details>
<summary>B 组接口明细 · 30 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| B01 | `GET /admin/permissions` | 列表或指定权限 |
| B01 | `POST /admin/permissions` | 新增 |
| B01 | `PUT /admin/permissions/{permissionId}` | 编辑 |
| B01 | `PUT /admin/permissions/status` | 批量启停 |
| B01 | `DELETE /admin/permissions` | 删除 |
| B02 | `GET /admin/menus` | 整棵树或指定节点 |
| B02 | `POST /admin/menus` | 新增节点 |
| B02 | `PUT /admin/menus/{menuId}` | 编辑节点 |
| B02 | `PUT /admin/menus/status` | 批量启停 |
| B02 | `PUT /admin/menus/order` | 同级排序 |
| B02 | `DELETE /admin/menus` | 删除叶子节点 |
| B03 | `GET /admin/roles` | 角色列表与用户选项 |
| B03 | `GET /admin/roles/{roleId}` | 查看单个角色及授权 |
| B03 | `POST /admin/roles` | 新增角色 |
| B03 | `PATCH /admin/roles/{roleId}` | 修改角色或授权 |
| B03 | `PUT /admin/roles/status` | 批量启停 |
| B03 | `DELETE /admin/roles` | 删除角色 |
| B04 | `GET /admin/users` | 列表或指定账号 |
| B04 | `POST /admin/users` | 新增账号 |
| B04 | `PATCH /admin/users/{userId}` | 保存资料、状态或角色 |
| B04 | `POST /admin/users/{userId}/email-change-code` | 向新邮箱发码 |
| B05 | `PUT /admin/users/status` | 批量启停 |
| B05 | `DELETE /admin/users` | 删除账号 |
| B06 | `GET /admin/users/{userId}/mobile-sessions` | 查看手机会话 |
| B06 | `DELETE /admin/users/{userId}/mobile-sessions/{sessionId}` | 撤销一台手机 |
| B06 | `DELETE /admin/users/{userId}/sessions` | 撤销全部会话 |
| B07 | `GET /admin/logs/types` | 筛选项 |
| B07 | `GET /admin/logs` | 查询日志 |
| B07 | `GET /admin/logs/{logId}` | 查看参数 |
| B07 | `DELETE /admin/logs` | 清理指定记录 |

</details>

<a id="group-c"></a>

## C　文件与图片

- [x] **C01　文件库与上传** · **已完成** · 3 个操作 · [接口契约](api/API_MEDIA.md#files) · [2026-12-27 验收与对接](#c01-integration)
  - 依赖 A02。
  - 已接入分页、详情和单文件上传。按上传者限制查询范围，校验文件类型、实际格式和大小。区分公开图和受限文件，覆盖本地及 OSS 存储，供各业务校验和保存地址。

- [x] **C02　原文件预览与公开展示图** · **已完成** · [验收记录](#c02-integration) · 2 个操作 · [接口契约](api/API_MEDIA.md#read)
  - 依赖 C01。
  - 后台原文件按上传者范围读取。公开图支持 `HEAD`，未公开返回 404。单段 `Range` 合法返回 206，越界返回 416。

- [x] **C03　音频解析与重新解析** · **已完成** · [验收记录](#c03-integration) · 1 个操作 · [音频解析](api/API_MEDIA.md#metadata) · [文件库](api/API_MEDIA.md#files)
  - 依赖 C01。
  - 上传音频时提取标签、封面和歌词，保留失败状态。重新解析时更新默认值，保留曲目手填值。

- [x] **C04　文件删除与存储清理** · **已完成** · [验收记录](#c04-integration) · 1 个操作 · [接口契约](api/API_MEDIA.md#files)
  - 依赖 C01、C03。
  - 先核验整批权限，再逐项删除存储对象和数据库记录。允许删除业务使用中的文件，失败时按原 ID 重试。

<details>
<summary>C 组接口明细 · 7 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| C01 | `GET /admin/files` | 查找文件 |
| C01 | `GET /admin/files/{fileId}` | 查看文件和已解析音频 |
| C01 | `POST /admin/files` | 上传单个文件 |
| C02 | `GET /admin/files/{fileId}/content` | 原文件 |
| C02 | `GET /blog/display-images/{fileId}` | 展示图 |
| C03 | `POST /admin/files/{fileId}/reparse` | 重新解析音频 |
| C04 | `DELETE /admin/files` | 删除文件 |

</details>

<a id="group-d"></a>

## D　站点、简历与友链

- [x] **D01　站点与互动配置** · 已完成 · 2 个操作 · [接口契约](api/API_SITE.md#site)
  - 依赖 A02。
  - 仅允许 `site`、`comment`、`message` 三种配置。互动策略固定私有，Home 和博客只读公开站点配置，CV 的 `site` 始终为空。

- [x] **D02　站长名片** · 已完成 · 2 个操作 · [接口契约](api/API_SITE.md#site)
  - 依赖 A02、C02。
  - 站长名片要求 `ALL` 范围，公开邮箱独立于账号邮箱。修改后 Home 与 CV 经 `/site` 读取新名片，头像更新校验图片地址。

- [x] **D03　社交链接** · 已完成 · 6 个操作 · [接口契约](api/API_SITE.md#socials)
  - 依赖 A02、C02。
  - 支持邮箱链接、图标键和展示图。全量排序包含隐藏项，缺项或重复时整批拒绝。Home 与 CV 只展示启用项。

- [x] **D04　简历经历** · 已完成 · 7 个操作 · [接口契约](api/API_SITE.md#experiences)
  - 依赖 A02、C02。
  - 管理端保留 Markdown，校验起止日期和三种类型。完整排序独立于分页。CV 仅返回清理后的 HTML，隐藏记录不计入总数。

- [x] **D05　简历技能** · 已完成 · 6 个操作 · [接口契约](api/API_SITE.md#skills)
  - 依赖 A02、C02。
  - 管理端用未筛选列表取全量顺序，支持图标键与公开图片。显隐和排序后复查 CV 的分页总数与同序项。

- [x] **D06　友链维护、审核与排序** · 已完成 · 7 个操作 · [接口契约](api/API_SITE.md#links)
  - 依赖 A02、C02。
  - 区分后台创建和用户申请，换绑不改变来源。每个账号至多绑定一条。下架保留绑定，删除或解绑释放名额，排序覆盖所有状态。

<details>
<summary>D 组接口明细 · 30 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| D01 | `GET /admin/configs` | 配置列表或指定键 |
| D01 | `PUT /admin/configs/{configKey}` | 保存配置 |
| D02 | `GET /admin/profile` | 查看名片 |
| D02 | `PUT /admin/profile` | 保存名片 |
| D03 | `GET /admin/socials` | 社交链接列表与当前顺序 |
| D03 | `POST /admin/socials` | 新增社交链接 |
| D03 | `PUT /admin/socials/{socialId}` | 编辑社交链接 |
| D03 | `PUT /admin/socials/status` | 批量显隐 |
| D03 | `PUT /admin/socials/order` | 拖动排序 |
| D03 | `DELETE /admin/socials` | 删除社交链接 |
| D04 | `GET /admin/experiences` | 经历列表 |
| D04 | `POST /admin/experiences` | 新增经历 |
| D04 | `PUT /admin/experiences/{experienceId}` | 编辑经历 |
| D04 | `PUT /admin/experiences/status` | 批量显隐 |
| D04 | `GET /admin/experiences/order` | 读取完整顺序 |
| D04 | `PUT /admin/experiences/order` | 拖动排序 |
| D04 | `DELETE /admin/experiences` | 删除经历 |
| D05 | `GET /admin/skills` | 技能列表与当前顺序 |
| D05 | `POST /admin/skills` | 新增技能 |
| D05 | `PUT /admin/skills/{skillId}` | 编辑技能 |
| D05 | `PUT /admin/skills/status` | 批量显隐 |
| D05 | `PUT /admin/skills/order` | 拖动排序 |
| D05 | `DELETE /admin/skills` | 删除技能 |
| D06 | `GET /admin/links` | 友链列表 |
| D06 | `POST /admin/links` | 新增友链 |
| D06 | `PUT /admin/links/{linkId}` | 编辑友链 |
| D06 | `PUT /admin/links/status` | 批量审核或下架 |
| D06 | `GET /admin/links/order` | 读取完整顺序 |
| D06 | `PUT /admin/links/order` | 拖动排序 |
| D06 | `DELETE /admin/links` | 删除友链 |

</details>

<a id="group-e"></a>

## E　内容与订阅

- [ ] **E01　邮件订阅管理** · 未开始 · 3 个操作 · [接口契约](api/API_ADMIN.md#subscriptions)
  - 依赖 A02。
  - 要求 `ALL` 范围。只允许激活账号启用、邮箱已验证且未变更的订阅。后台不能代用户确认或重复发信。

- [ ] **E02　文章列表、详情与附件预览** · 未开始 · 3 个操作 · [文章](api/API_ADMIN.md#articles) · [文件读取](api/API_MEDIA.md#read)
  - 依赖 A03、C02。
  - 列表与回收站共用查询。`SELF` 仅限本人，即使指定其他作者也不扩大范围。越权详情返回 404。预览须同时核验文章、文件权限及关联。

- [ ] **E03　文章保存、发布与下架** · 未开始 · 3 个操作 · [接口契约](api/API_ADMIN.md#articles)
  - 依赖 E01、E02。
  - 正文、标签、分类和附件地址在同一事务保存。编辑已发布文章或切换发布状态另查发布权。仅首次发布且当次公开时通知订阅者，重发保留首发时间。

- [ ] **E04　回收、恢复与永久删除** · 未开始 · 3 个操作 · [接口契约](api/API_ADMIN.md#articles)
  - 依赖 E03。
  - 恢复后为下架状态。永久删除仅限回收站，要求 `delete` 和 `purge`。清理正文和互动关联，解除浏览关联，保留文件、统计和审计历史。

- [ ] **E05　曲库与手动覆盖** · 未开始 · 3 个操作 · [曲目](api/API_MEDIA.md#music) · [音频解析](api/API_MEDIA.md#metadata)
  - 依赖 C02、C03。
  - 合并音频默认值和手动覆盖值。区分未修改、显式清空和恢复默认，校验歌词格式。多首曲目引用同一音频时互不覆盖。

- [ ] **E06　曲目显隐、排序与移除** · 未开始 · 4 个操作 · [接口契约](api/API_MEDIA.md#music)
  - 依赖 E05。
  - 重新展示时复核文件用途和可用性，排序含隐藏曲目。移出曲库保留源文件。

<details>
<summary>E 组接口明细 · 19 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| E01 | `GET /admin/subscriptions` | 列表与详情 |
| E01 | `PUT /admin/subscriptions/status` | 激活或退订 |
| E01 | `DELETE /admin/subscriptions` | 删除记录 |
| E02 | `GET /admin/articles` | 列表与回收站 |
| E02 | `GET /admin/articles/{articleId}` | 打开编辑器 |
| E02 | `GET /admin/articles/{articleId}/files/{fileId}/content` | 后台文章 |
| E03 | `POST /admin/articles` | 新建草稿或直接发布 |
| E03 | `PUT /admin/articles/{articleId}` | 编辑，可同时发布或下架 |
| E03 | `PUT /admin/articles/status` | 列表批量发布或下架 |
| E04 | `DELETE /admin/articles` | 移入回收站 |
| E04 | `PUT /admin/articles/restore` | 恢复为下架状态 |
| E04 | `DELETE /admin/articles/trash` | 永久删除 |
| E05 | `GET /admin/music` | 曲库 |
| E05 | `POST /admin/music` | 添加曲目 |
| E05 | `PUT /admin/music/{musicId}` | 保存曲目 |
| E06 | `PUT /admin/music/status` | 批量显隐 |
| E06 | `GET /admin/music/order` | 读取完整顺序 |
| E06 | `PUT /admin/music/order` | 拖动排序 |
| E06 | `DELETE /admin/music` | 移出曲库 |

</details>

<a id="group-f"></a>

## F　审核与工作台

- [ ] **F01　评论审核与对话定位** · 未开始 · 4 个操作 · [接口契约](api/API_ADMIN.md#review)
  - 依赖 A02 和文章归属查询。
  - 按文章作者限定范围，首次打开定位目标回复所在页。审核只改选中项，删除连同子树。Android 审核取查询权与审核权的交集。

- [ ] **F02　留言审核与后台回复** · 未开始 · 5 个操作 · [接口契约](api/API_ADMIN.md#review)
  - 依赖 A02、D01。
  - 留言管理要求 `ALL`。批量通过按整批最终父链校验，后台回复检查留言板开关和父链状态、继承私密范围并以操作者署名。

- [ ] **F03　工作台、待审队列与移动提醒** · 未开始 · 2 个操作 · [接口契约](api/API_STATS.md#dashboard)
  - 依赖 F01、F02 和当日 PV 查询（见 G03）。
  - Web 与 Android 共用摘要和队列。区分无权限与零待审，私密内容不生成预览。工作台只提供提醒和定位，审核、删除、回复由各业务接口处理。

<details>
<summary>F 组接口明细 · 11 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| F01 | `GET /admin/comments` | 评论列表或详情 |
| F01 | `GET /admin/comments/{commentId}/conversation` | 定位评论对话 |
| F01 | `PUT /admin/comments/status` | 审核评论 |
| F01 | `DELETE /admin/comments` | 删除评论分支 |
| F02 | `GET /admin/messages` | 留言列表或详情 |
| F02 | `GET /admin/messages/{messageId}/conversation` | 定位留言对话 |
| F02 | `PUT /admin/messages/status` | 审核留言 |
| F02 | `DELETE /admin/messages` | 删除留言分支 |
| F02 | `POST /admin/messages/{messageId}/replies` | 后台回复留言 |
| F03 | `GET /admin/dashboard` | 工作台摘要 |
| F03 | `GET /admin/review-queue` | 待审预览 |

</details>

<a id="group-g"></a>

## G　访客与统计

- [ ] **G01　访客与手动封禁** · 未开始 · 3 个操作 · [接口契约](api/API_STATS.md#visitors)
  - 依赖 A02，复用现有 `IBlockService`。
  - 封禁与解封分权。手动封禁只影响公开站点的 HTTP 和 WebSocket 握手，到期自动失效。删除前须先解封，删除后保留浏览记录。

- [ ] **G02　浏览明细与清理** · 未开始 · 2 个操作 · [接口契约](api/API_STATS.md#visitors)
  - 依赖 A02，复用现有浏览采集。
  - 按站点、访客、账号、文章和时间查询。时间含起点不含终点，删除 PV 不扣减文章阅读量。

- [ ] **G03　概览与访问趋势** · 未开始 · 2 个操作 · [接口契约](api/API_STATS.md#reports)
  - 依赖 A02，复用现有浏览采集。
  - 按站点和日期筛选访问数据，区分 PV、周期去重 UV 和首次访问。按日、月或年补齐空期。工作台与概览共用 UTC 当日 PV 口径。

- [ ] **G04　地区、文章和来源排行** · 未开始 · 3 个操作 · [接口契约](api/API_STATS.md#reports)
  - 依赖 G03。
  - 省份按访客统计，文章按区间浏览明细统计，来源同时返回浏览量与去重访客数。核对排行上限和无数据情形。

- [ ] **G05　网页未知路由上报** · 未开始 · 1 个操作 · [接口契约](api/API_STATS.md#views)
  - 依赖 A02，复用现有 `IBlockService`。
  - 仅受理 Blog 和 Admin 网页的未知路由上报，与服务端未知路径共用 IP 计数。普通资源不存在不计入，已有封禁不延长。

<details>
<summary>G 组接口明细 · 11 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| G01 | `GET /admin/visitors` | 访客列表或详情 |
| G01 | `PUT /admin/visitors/block` | 封禁或解封 |
| G01 | `DELETE /admin/visitors` | 删除访客 |
| G02 | `GET /admin/page-views` | 浏览明细 |
| G02 | `DELETE /admin/page-views` | 删除浏览记录 |
| G03 | `GET /admin/statistics/overview` | 后台概览 |
| G03 | `GET /admin/statistics/trends` | 访问和新增趋势 |
| G04 | `GET /admin/statistics/provinces` | 省份分布 |
| G04 | `GET /admin/statistics/articles` | 按区间的文章排行 |
| G04 | `GET /admin/statistics/referers` | 来源排行 |
| G05 | `POST /security/not-found` | 报告网页未知路由 |

</details>

<a id="group-h"></a>

## H　个人中心与第三方账号

- [ ] **H01　本人资料与换绑邮箱** · 未开始 · 2 个操作 · [接口契约](api/API_ACCESS.md#profile)
  - 依赖 A01、A02、C02。
  - 只修改当前账号。头像可清空，邮箱不可清空。换绑须验证新地址并终止旧邮箱订阅，复用 B04 的换绑规则。

- [ ] **H02　设置、修改与清除密码** · 未开始 · 2 个操作 · [接口契约](api/API_ACCESS.md#profile)
  - 依赖 A02。
  - 验证近期身份，已有密码时校验原密码。首次设密、改密和清除分别校验，清除后保留可用登录方式，改密使受影响会话失效。

- [ ] **H03　第三方登录与网页绑定** · 未开始 · 4 个操作 · [接口契约](api/API_ACCESS.md#oauth)
  - 依赖 A02。
  - 按启用平台支持 GitHub、Gitee、QQ。核对站点、浏览器、平台和操作，回调至固定页面，票据限时一次兑换，未绑定不自动注册。

- [ ] **H04　绑定列表与解绑** · 未开始 · 2 个操作 · [接口契约](api/API_ACCESS.md#oauth)
  - 依赖 H03。
  - Web 和 Android 均可查看和解绑，新增绑定走网页。解绑前验证近期身份，保留最后一种可用登录方式。

<details>
<summary>H 组接口明细 · 10 个操作</summary>

| 编号 | 方法与路径 | 用途 |
| --- | --- | --- |
| H01 | `PATCH /me` | 更新资料 |
| H01 | `POST /me/email-change-code` | 验证新邮箱 |
| H02 | `PUT /me/password` | 设置或修改密码 |
| H02 | `DELETE /me/password` | 清除密码 |
| H03 | `GET /auth/oauth/providers` | 可用平台 |
| H03 | `POST /auth/oauth/{source}/authorize` | 开始登录或绑定 |
| H03 | `GET /auth/oauth/{source}/callback` | 平台回调 |
| H03 | `POST /auth/oauth/exchange` | 兑换一次性票据 |
| H04 | `GET /me/oauth-bindings` | 查看本人绑定 |
| H04 | `DELETE /me/oauth-bindings/{source}` | 解除本人绑定 |

</details>
