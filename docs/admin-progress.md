# DriftingLeaves · Admin 开发进度手册

**已完成 20 / 38 项（52.6%）**　·　18 项未开始　·　0 项进行中　·　更新于 2026-12-28

**下一项为 [E01 邮件订阅管理](#group-e)**。A、B、C、D 组已完成。客户端接入前请核对 [A03 分类与标签](#a03-integration)、[B01 权限字典](#b01-integration)、[B02 菜单树与同级排序](#b02-integration)、[B03 角色与权限分配](#b03-integration)、[B04 账号资料、换邮箱与分配角色](#b04-integration)、[B05 批量启停与删除账号](#b05-integration)、[B06 手机设备与强制退出](#b06-integration)、[B07 操作日志查询与清理](#b07-integration)、[C01 文件库与上传](#c01-integration)、[C02 原文件与展示图](#c02-integration)、[C03 音频解析](#c03-integration)、[C04 文件删除](#c04-integration)和 [D01～D06 站点、简历与友链](#d-integration)的对接记录。

[进度维护](#maintenance) · [开发约定](#rules) · [验收记录](#evidence) · [写入与并发验收](#ordinary-writes) · [MySQL 授权调整](#mysql-authorization) · [API 总览](api/API.md) · [架构导航](architecture/README.md)

<a id="mysql-authorization"></a>

## MySQL 授权与开发配置

现行规则见[并发处理指南](write-concurrency.md)和[系统契约](api/API_SYSTEM.md#roles)。

- **开发配置**　新环境只使用当前初始化脚本和 `application.yml`。登录有效期由 [SessionClient](../DriftingLeaves-server/src/main/java/com/xuan/security/session/SessionClient.java) 统一指定。注册角色只在配置文件中设置默认值，留空即关闭。
- **结构与策略**　沿用[初始化脚本](../db/init/drifting_leaves_v2.sql)中的三张多对多关系表和 `data_scope`。初始角色可替换，名称和 ID 不授予权限。[SecurityConst](../DriftingLeaves-server/src/main/java/com/xuan/security/SecurityConst.java) 按码维护 86 项防删、18 项恢复必需和 7 项注册允许权限。见[授权检查](architecture/storage.md#authorization-policy)。
- **写入保护**　[AdminGuard](../DriftingLeaves-server/src/main/java/com/xuan/security/authorization/AdminGuard.java) 只在账号、角色和权限字典变更后，按本事务可见的整批结果检查同一启用账号能否通过启用角色取得全部 18 项 `ALL` 授权，允许跨角色合并。字典缺项、仍有停用项或无人满足时返回 `409 LAST_ADMIN` 并回滚。
- **注册边界**　`REGISTRATION_ROLE_CODE` 默认留空。仅预留同事务候选校验，要求启用、`SELF`、无菜单且权限均在允许清单内。停用的危险权限和悬空关联也拒绝。未开放注册，后台新增仍默认无角色。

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

**接口统计**　`/admin` 下共 119 个操作。分类、标签的 13 个现有接口统一归入 A03 回归。其余 106 个后台操作、16 个共享操作和 1 个公开展示图读取操作合计 123 个开发操作。A01、A02 覆盖其中 5 个共享操作，B01～B07 分别覆盖 5 个、6 个、6 个、4 个、2 个、3 个和 4 个后台操作，C01～C04 覆盖 6 个后台操作和 1 个公开展示图操作，D01～D06 分别覆盖 2、2、6、7、6、7 个后台操作，累计完成 72 个开发操作，剩余 51 个。A03 只计回归任务。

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
- Controller 处理接入，Service 负责业务、事务与权限范围，Mapper 读写数据。按实际用例创建类型。有对应实体的服务统一使用 `IService<T>`、`ServiceImpl<M, T>` 和 `BaseMapper<T>`。单表读写优先用 MyBatis-Plus，联表和批量排序等复杂 SQL 写在 [MyBatis XML](architecture/storage.md) 中。
- 现有模块改造和 E～H 组开发遵循[业务写入与并发处理指南](write-concurrency.md)。采用 RuYu 的普通查询与事务写法，取消业务查询显式加锁。[本轮验收](#ordinary-writes)记录现行行为。此前各批次的锁顺序、等待与重验仅描述当时实现。
- 管理网页和 Android 复用同一组业务接口。角色、菜单、操作权限和 `SELF` / `ALL` 数据范围由数据库决定，分别校验后台入口、具体操作与数据归属。
- 每项核对成功路径、异常、越权及受影响的旧业务，记录实际执行与跳过范围，按需同步接口文档和架构图。详见[开发与测试检查](architecture/changes.md)。

<a id="evidence"></a>

## 验收记录

| 核验日期 | 编号 | 验收依据与范围 |
| --- | --- | --- |
| 2026-12-26 | A01 | [AuthController](../DriftingLeaves-server/src/main/java/com/xuan/controller/auth/AuthController.java) 和 [AuthApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/auth/AuthApiTest.java) 覆盖图形码校验、并发消费、邮件码用途隔离、过期、限流和发送失败。邮件使用测试替身，未实发。 |
| 2026-12-26 | A02 | [AuthController](../DriftingLeaves-server/src/main/java/com/xuan/controller/auth/AuthController.java)、[MeController](../DriftingLeaves-server/src/main/java/com/xuan/controller/me/MeController.java) 和 [AuthApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/auth/AuthApiTest.java) 覆盖两种登录、账号与授权恢复、终端隔离、换号保护和退出当前会话。 |
| 2026-12-26 | A03 | [分类与标签接口](#a03-integration)覆盖双端鉴权、隐藏项回显、完整排序、分页边界、唯一约束、整批回滚、缓存和异步审计。 |
| 2026-12-26 | B01～B03 | [权限](#b01-integration)、[菜单](#b02-integration)和[角色](#b03-integration)覆盖双端授权、菜单树、引用保护、最后管理员、提交和回滚。 |
| 2026-12-27 | B04～B07 | [账号资料](#b04-integration)、[批量操作](#b05-integration)、[设备会话](#b06-integration)和[操作日志](#b07-integration)覆盖分权、邮箱、归属保护、会话隔离及审计。 |
| 2026-12-27 | C01～C03 | [上传](#c01-integration)、[文件读取](#c02-integration)和[音频解析](#c03-integration)覆盖本地存储、OSS 替身、访问范围、分段读取与失败补偿。 |
| 2026-12-28 | C04 | [逐项删除](#c04-integration)覆盖对象缺失、存储失败、数据库回滚及按原 ID 重试。 |
| 2026-12-28 | D01 | [AdminConfigController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminConfigController.java) 与 [ConfigServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ConfigServiceImpl.java)。`configVisibility`、`invalidConfigs` 核对三键白名单、JSON 类型与容量、严格日期、策略私有、历史审核结果和三站来源。见[双端验收](#d-integration)。 |
| 2026-12-28 | D02 | [AdminProfileController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminProfileController.java) 与 [OwnerProfileServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/OwnerProfileServiceImpl.java)。`ownerProfile`、`invalidProfile`、`displayImage` 验证首次保存与清空、公开邮箱独立、网址、图片授权和三站连续读取。见[双端验收](#d-integration)。 |
| 2026-12-28 | D03 | [AdminSocialController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminSocialController.java) 与 [SocialServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SocialServiceImpl.java)。`socialVisibility`、`invalidSocial`、`catalogOperations` 验证单收件人邮箱、图标键、隐藏项参与排序和公开资料过滤。见[双端验收](#d-integration)。 |
| 2026-12-28 | D04 | [AdminExperienceController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminExperienceController.java) 与 [ExperienceServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/ExperienceServiceImpl.java)。`experienceVisibility`、`experienceLimits`、`batchLimits` 验证三种类型、日期、65535 字节边界、原文和过滤后的 HTML、分页总数及单独排序。见[双端验收](#d-integration)。 |
| 2026-12-28 | D05 | [AdminSkillController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminSkillController.java) 与 [SkillServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/SkillServiceImpl.java)。`skillVisibility`、`staleOrderAfterInsert`、`batchRollback` 验证公开分页和同序项、图片、隐藏项、等锁过期排序及外键阻断整批回滚。见[双端验收](#d-integration)。 |
| 2026-12-28 | D06 | [AdminLinkController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminLinkController.java) 与 [FriendLinkServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/site/impl/FriendLinkServiceImpl.java)。`linkBinding`、`linkAccountDeletion`、`concurrentApplicant` 验证三状态、双来源、筛选、换绑与解绑、并发唯一冲突、删号保留来源和后台操作不改申请次数。见[双端验收](#d-integration)。 |
| 2026-12-28 | A～D 写入复核 | [移除显式加锁查询](#ordinary-writes)，验证[访客 ID 回读与并发删除](#write-recheck)。 |

### 文档与测试清理 · 2026-12-28

分类和标签的接口分册、架构说明和离线导航统一使用控制器的 13 个操作。七份分册共 175 个 HTTP 操作和 1 个 WebSocket 入口，包含规划中的功能。任务进度不变。

分页边界的 4 个用例并入 [AdminTaxonomyListTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminTaxonomyListTest.java)，时间填充测试直接注入项目的标签 Mapper。首次专项 42 项中有 4 项的通配符断言失败，改为核对每页条数和逐项 ID 后，专项 4 类 42 项、全量 `mvn -o -B verify` 27 类 381 项全部通过，两轮均为 0 失败、0 错误、0 跳过。临时 Redis 已停止。

<a id="write-recheck"></a>

### 访客回读与并发删除回归 · 2026-12-28

- **修复范围**　访客采集、8 类单条编辑与 9 类批量状态修改使用读已提交。账号、角色、权限、菜单、社交链接、简历经历、技能和友链编辑更新 0 行时复查目标。批量改状态还覆盖分类，发现缺项返回 404，整批回滚。保留原值保存和重复启停。没有更改全局隔离级别，也没有新增互斥机制。
- **接口回归**　修复前 3 个用例均失败。采集事务未显式指定读已提交，技能编辑与批量显隐在并发删除后仍返回 200。修复后 3 项通过，另在网页和手机用例中复查四类站点资料的原值保存和重复启停。按[指南](write-concurrency.md)使用 H2、独立临时 Redis 和邮件替身，专项 16 类 335 项、全量 `mvn -o -B verify` 28 类 381 项通过，均为 0 失败、0 错误、0 跳过。
- **MySQL 对照**　关闭 TCP 的临时 MySQL 8.0.34，使用初始化表结构和访客 Mapper SQL 做双连接验证。可重复读下，先读账号的事务在同指纹合并无变化时读不到访客 ID，技能更新 0 行后还能读到已删除行。读已提交下，两处回读结果均正确。另验证批量少一行时回滚能恢复其余状态，原值更新 0 行仍能查到目标。临时库已清理，临时 Redis 均已停止。MySQL 只做 SQL 级对照，HTTP 回归使用 H2。
- **边界**　未改动音频重解析与删除的并发处理，也未调整删号与历史关联写入的策略。复查无法识别同一条记录的旧表单覆盖。

<a id="ordinary-writes"></a>

### 普通查询与事务改造 · 2026-12-28

对照 `83eab3e`，生产 Java 的 19 个、Mapper XML 的 10 个显式加锁查询全部移除或改为普通查询。共 29 个查询、34 个加锁子句降至 0，含注册候选、内容归属子查询和条件拼接。原 44 个业务方法和预留注册检查不再等待恢复权限记录。未增加其他互斥机制。接口字段、批量结果和任务进度不变。

- **授权与会话**　请求内复用 Sa-Token 授权，已提交撤权影响下一个请求。账号、角色和权限字典共 12 个写操作由 `AdminGuard.checkLastAdmin()` 校验。菜单、会话、日志、文件和站点独立核对权限及业务目标。回滚保留会话，提交成功才注销。WebSocket 连接同步、验证码原子消费、限流与去重保留。
- **回归方式**　按[指南中的命令](write-concurrency.md)从仓库根目录执行，每轮使用隔离 H2、仅监听 `127.0.0.1` 且关闭持久化的独立 Redis（`TEST_REDIS_PORT`）、邮件替身和测试存储。用明确的提交和回滚取代阻塞线程断言。覆盖两端鉴权与换号、授权变更和最后管理员、菜单父链、隐藏项增删与旧排序、缓存再读、文件落盘后撤权或删号、附件补偿、历史保留与访客明细回滚。保留友链并发绑定、双端音频重解析，新增同指纹并发采集。
- **并发边界**　已通过鉴权的请求可能继续完成。两笔同时撤销不同管理员的事务可能各自通过，替换管理员时先验证新账号再撤旧授权。完整排序只能核对当时可见的 ID，无法识别同集合重排或核对后的增删。并发编辑可能覆盖，菜单父链、权限引用、文件与账号关联也可能在核对后变化。删号会清空可匹配的历史关联，写历史时查不到账号则存空 ID。存在性检查和插入交错、旧快照仍可见账号时，可能留下旧 ID。

### 双端接入与复核

网页使用管理站来源和 Cookie，Android 使用 Bearer。写操作携带操作者的 `X-Expected-User-Id`。双端测试通过真实 HTTP 请求验证接口，未进行浏览器或 Android 真机联调。专项命令见[隔离回归说明](write-concurrency.md)，用例位置见[测试清单](architecture/changes.md)。

<a id="b01-integration"></a>

**B01　权限字典**　[AdminPermissionApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminPermissionApiTest.java) 核对权限码唯一、内置权限防删、菜单引用和整批回滚。权限码不可编辑，启停保留角色关联。

<a id="b02-integration"></a>

**B02　菜单树**　[AdminMenuApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminMenuApiTest.java) 核对父链、类型、同级排序和叶子删除。维护树包含隐藏及停用节点。停用上级隐藏整条授权分支，重新启用时保留子节点原状态。菜单不授予操作权限。

<a id="b03-integration"></a>

**B03　角色**　[AdminRoleApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminRoleApiTest.java) 核对授权替换、注册候选、最后管理员与自撤权审计。只改资料时保留原有授权，同一权限跨角色合并，多项权限取交集。

<a id="b04-integration"></a>

**B04　账号编辑**　[AdminUserApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java) 核对资料与角色分权、头像和邮箱换绑。首次补绑和实际换绑须验码。旧邮箱待确认及有效订阅转为退订，写入失败时整次回滚，已用验证码不恢复。

<a id="b05-integration"></a>

**B05　批量启停与删除**　每批 1～100 个不同账号。停用或删除后按整批结果检查最后管理员。删除前检查目标账号名下的文章、上传文件、评论、留言及回复。删号保留浏览与操作历史，解除友链绑定。会话注销在提交后执行。

<a id="b06-integration"></a>

**B06　设备会话**　按目标账号列出有效 Android 会话，查看不续期。单台撤销只接受列表中的完整摘要，过期、已撤销、网页及其他账号的摘要返回 404。全部退出可重复执行。

<a id="b07-integration"></a>

**B07　操作日志**　[AdminLogApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminLogApiTest.java) 核对组合筛选、本地时间边界、大 ID 精度、敏感字段过滤、指定清理与事务回滚。异步审计失败不改变已提交的操作结果。

<a id="c01-integration"></a>

**C01　上传**　[AdminFileApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminFileApiTest.java) 和 [AdminOssFileApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminOssFileApiTest.java) 核对上传者范围、图片解码、音频格式、歌词、体积限制和失败清理。

<a id="c02-integration"></a>

**C02　读取**　读取后台原文件使用上传结果的 `previewUrl`，每次分段请求均携带凭据。本站公开展示图支持匿名 GET 和 HEAD。检查完整读取、前后区间、越界和多段请求。

<a id="c03-integration"></a>

**C03　音频**　上传后从详情的 `data.metadata` 读取内嵌信息。重解析同时检查查询与上传权限，附件归原上传者。解析失败仍可手填。重解析保留已保存的曲目和独立附件。

<a id="c04-integration"></a>

**C04　文件删除**　整批核对权限和上传者范围后按顺序处理，客户端逐项读取 `data.results`。存储失败返回单项 503 并保留记录。对象已删除而数据库回滚时按原 ID 重试。删除原音频同时移除解析结果，保留独立封面和歌词。

<a id="d-integration"></a>

**D01～D06　站点、简历与友链**　[AdminSiteApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminSiteApiTest.java) 验证管理网页和 Android 的 30 个操作。

- **读写联动**　配置和名片、社交、经历、技能通过现有公开接口连续读取。公开结果直接查库，响应使用 `no-store`。图片校验沿用文件授权，使用他人图片要求 `blog:file:query` 全部范围。C04 允许删掉使用中的文件，原地址保留，重新保存须换图或清空。图标键按 [`app.icon-keys`](api/API_SITE.md#catalogs) 校验，部署时与客户端注册表核对。
- **批量与并发**　社交、技能取未筛选列表，经历、友链凭查询和编辑权限取 `GET …/order`。四类各验 101 条完整排序、100 条状态与删除、缺项、重复、过期、多余 ID 和同序重排。友链新增及编辑的并发绑定各有一方成功、另一方返回 409。申请人省略保留、显式 `null` 解绑。B05 删号只解除绑定并清除该账号的配额记录。

<a id="group-a"></a>

## A　登录与接入

- [x] **A01　图形验证码与邮件验证码** · **已完成** · 2 个操作 · [接口契约](api/API_ACCESS.md#login)
  - 依赖 Redis、限流和邮件服务。
  - 图形码与数学题有效 120 秒，校验一次失效。发码与登录分别取新图，邮件码 5 分钟内仅可使用一次。后台网页和 Android 共用登录用途，与博客隔离。取图与发码分别限流，邮件服务不可用返回 503。

- [x] **A02　登录、恢复身份与退出** · **已完成** · 3 个操作 · [登录](api/API_ACCESS.md#login) · [本人账号](api/API_ACCESS.md#profile)
  - 依赖 A01。
  - 密码与邮箱验证码共用登录入口。管理网页与博客的 Cookie 相互隔离，Android 使用 Bearer。后台要求 `admin:access`，恢复身份时返回有效授权、菜单和数据范围。写入核对预期账号，退出仅撤销当前会话。

- [x] **A03　分类与标签联调回归** · **已完成** · 13 个现有接口 · [现行路径](../README.md#taxonomy) · [接口字段](api/API_ADMIN.md#taxonomy)
  - 依赖 A02。
  - 网页 Cookie 和 Android Bearer 均覆盖 8 个分类操作和 5 个标签操作。见[对接记录](#a03-integration)。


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

[AdminTaxonomyApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminTaxonomyApiTest.java) 验证登录与实际请求链路。[AdminTaxonomyListTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminTaxonomyListTest.java) 核对分页、筛选、编辑、排序、关联保护和审计。请求参数和返回值见[分类与标签](api/API_ADMIN.md#taxonomy)。

文章编辑器按查询权限从第 1 页取到 `totalPages`，每页最多 100 条，保留隐藏分类和已选 ID。没有查询权限时保留已选名称和 ID，禁用对应控件。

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
