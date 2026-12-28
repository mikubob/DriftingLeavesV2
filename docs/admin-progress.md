# DriftingLeaves · Admin 开发进度手册

**已完成 38 / 38 项（100%）**　·　0 项未开始　·　0 项进行中　·　0 项待验证　·　更新于 2026-12-29

**本手册范围已完成**。A～H 组验收通过。注册创建等手册外操作仍按 [API 分册](api/API.md)标注的范围规划。客户端接入前请核对 [A03 分类与标签](#a03-integration)、[B01 权限字典](#b01-integration)、[B02 菜单树与同级排序](#b02-integration)、[B03 角色与权限分配](#b03-integration)、[B04 账号资料、换邮箱与分配角色](#b04-integration)、[B05 批量启停与删除账号](#b05-integration)、[B06 手机设备与强制退出](#b06-integration)、[B07 操作日志查询与清理](#b07-integration)、[C01 文件库与上传](#c01-integration)、[C02 原文件与展示图](#c02-integration)、[C03 音频解析](#c03-integration)、[C04 文件删除](#c04-integration)、[D01～D06 站点、简历与友链](#d-integration)、[E01～E06 内容与订阅](#e-integration)、[F01～F03 审核与工作台](#f-integration)、[G01～G05 访客与统计](#g-integration)和 [H01～H04 个人中心与第三方账号](#h-integration)的对接记录。

[进度维护](#maintenance) · [开发约定](#rules) · [代码风格复核](#style-review) · [验收记录](#evidence) · [写入与并发验收](#ordinary-writes) · [MySQL 授权调整](#mysql-authorization) · [API 总览](api/API.md) · [架构导航](architecture/README.md)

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
| [E　内容与订阅](#group-e) | E01–E06 | 6 / 6 | 订阅、文章、回收站、曲库 |
| [F　审核与工作台](#group-f) | F01–F03 | 3 / 3 | 评论、私密留言、待审队列、移动提醒 |
| [G　访客与统计](#group-g) | G01–G05 | 5 / 5 | 封禁、浏览明细、趋势报表、未知路由 |
| [H　个人中心与第三方账号](#group-h) | H01–H04 | 4 / 4 | 资料、邮箱、密码、OAuth 登录与绑定 |

**接口统计**　`/admin` 下共 119 个操作。分类、标签的 13 个现有接口统一归入 A03 回归。其余 106 个后台操作、16 个共享操作和 1 个公开展示图读取操作合计 123 个开发操作。A01、A02 覆盖其中 5 个共享操作，B01～B07 分别覆盖 5 个、6 个、6 个、4 个、2 个、3 个和 4 个后台操作，C01～C04 覆盖 6 个后台操作和 1 个公开展示图操作，D01～D06 分别覆盖 2、2、6、7、6、7 个后台操作，E01～E06 分别覆盖 3、3、3、3、3、4 个后台操作，F01～F03 分别覆盖 4、5、2 个后台操作。G01～G04 分别覆盖 3、2、2、3 个后台操作，G05 覆盖 1 个共享操作。H01～H04 分别覆盖 2、2、4、2 个共享操作。累计完成 123 / 123 个开发操作，剩余 0 个。A03 只计回归任务。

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
- Controller 处理接入，Service 负责业务、事务与权限范围，Mapper 读写数据。按实际用例创建类型。服务接口只声明业务方法，实现类通过构造器注入具体 Mapper。单表读写优先用 MyBatis-Plus，联表和批量排序等复杂 SQL 写在 [MyBatis XML](architecture/storage.md) 中。
- 现有模块改造和 F～H 组开发遵循[业务写入与并发处理指南](write-concurrency.md)。采用 RuYu 的普通查询与事务写法，取消业务查询显式加锁。[本轮验收](#ordinary-writes)记录现行行为。此前各批次的锁顺序、等待与重验仅描述当时实现。
- 管理网页和 Android 复用同一组业务接口。角色、菜单、操作权限和 `SELF` / `ALL` 数据范围由数据库决定，分别校验后台入口、具体操作与数据归属。
- 每项核对成功路径、异常、越权及受影响的旧业务，记录实际执行与跳过范围，按需同步接口文档和架构图。详见[开发与测试检查](architecture/changes.md)。

<a id="style-review"></a>

### 代码样例与逐文件检查

分派任务时附上下表中的样例。交接时按 `git status -uall` 核对修改和新增文件，逐文件说明检查结果和未完成项。功能回归和代码风格分别记录，两项都通过再报告完成。

| 检查位置 | 对照样例与检查内容 |
| --- | --- |
| Controller | [AdminTagController](../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminTagController.java)　类和方法用多行中文 Javadoc。简述动作后空一行，逐个说明 `@param`，有返回值时写 `@return`。对照注解、参数、日志和结果返回方式，查询用 `debug`，写成功后用 `info`，只记必要的 ID、数量或状态。 |
| Service 接口与实现 | [CategoryServiceImpl.updateCategory](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/CategoryServiceImpl.java)　方法名写明动作和业务对象，例如 `updateArticle(Long articleId, ArticleFormDTO articleFormDTO)`。接口说明调用规则，实现说明关键处理。用显式类型和 4 空格缩进，Lambda 条件逐行排列，多步逻辑分段并用 `// 1.`、`// 2.` 说明顺序和原因。 |
| 依赖与关联引用 | [TagServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/TagServiceImpl.java)　按类型写明依赖名称，例如 `private final ArticleTagMapper articleTagMapper;`。改名后核对审计 SpEL、日志字段、Mapper 和 XML 绑定、测试及架构导航。保留各业务的 HTTP 契约、权限范围和事务提交后的处理时机。 |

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
| 2026-12-28 | [E01](#e-integration) | [SubscriptionServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/SubscriptionServiceImpl.java)　`subscriptions` 核对启用、当前邮箱、验证时间、唯一占用、退订和删除。激活不代确认、不发信。换绑和删号联测见 [AdminUserApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java)。 |
| 2026-12-28 | [E02](#e-integration) | [FileReadServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileReadServiceImpl.java)　`articleEditor`、`articleSearchAndOrdering` 和 `attachmentScope` 验证普通列表、回收站、隐藏分类标签、点赞数和作者限制。文件另查上传者范围、用途、实际引用及 Range，跨文章拒绝。 |
| 2026-12-28 | [E03](#e-integration) | [ArticleServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleServiceImpl.java)　`limits`、`authorScopes`、`publicationRollback`、`concurrentPublish` 和 `deliveryFailure` 覆盖权限交集、正文与关联回滚、缓存二次读取、并发首发及[提交后投递](../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/NotificationServiceImpl.java)。 |
| 2026-12-28 | [E04](#e-integration) | [ArticleServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleServiceImpl.java)　`recycleAndPurge`、`authorScopes`、`coverAndFileRetention` 核对别名占用、下架恢复、永久删除的权限交集、评论分支清理、浏览解绑和文件保留。 |
| 2026-12-28 | [E05](#e-integration) | [MusicServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MusicServiceImpl.java)　`musicOverrides`、`limits` 和 [AdminOssFileApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminOssFileApiTest.java) 的 `musicCdn` 核对外链、本站、CDN、歌词配对、共用音频的独立覆盖与重新解析。 |
| 2026-12-28 | [E06](#e-integration) | [MediaReferences](../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MediaReferences.java)　`musicOrder`、`staleMusicOrder`、`concurrentTrackDeletion` 和 `musicOverrides` 验证展示失败整批回滚、含隐藏项的 101 条排序、过期集合拒绝、并发删除返回 404 和移出后保留文件。 |
| 2026-12-28 | [F01](#f-integration) | [AdminReviewApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java)　`reviewDetails`、`commentCounts`、`concurrentCommentCounts`、`concurrentRemoval`、`intersectScopes` 和 `emptyWindowsAndIsolation` 验证回收站、跨页定位、文章归属、手机交集、跨文章隔离、可见计数、重叠删除及提交后缓存。 |
| 2026-12-28 | [F02](#f-integration) | [AdminReviewApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java)　`messageReview`、`privateReply`、`displayGrants`、`concurrentApproval`、`concurrentRejection`、`notificationEligibility` 和 `notificationRollback` 验证批量最终父链、私密限制、署名、审计、订阅、并发和邮件失败。 |
| 2026-12-28 | [F03](#f-integration) | [AdminReviewApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java)　`dashboardWindows`、`intersectScopes`、`emptyWindowsAndIsolation`、`invalidRequests` 和 `batchLimitsAndRevocation` 验证 UTC 日界、跨日提醒、20 条上限、私密预览、只读范围、零与空值、换号和撤权。 |
| 2026-12-28 | [G01](#g-integration) | [AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java)　`visitorLifecycle`、`validatesBlockAndRollsBack`、`rollsBackConcurrentBlock` 和 `deletesDuringCollection` 验证地域、到期、固定地址、缺项或状态变化整批回滚以及在途明细解绑。 |
| 2026-12-28 | [G02](#g-integration) | [AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java)　`filtersAndClearsViews` 验证本地半开区间、字面匹配、匿名及解绑、核齐明细、阅读量保留和异步删除审计。 |
| 2026-12-28 | [G03](#g-integration) | [AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java)　`overviewAndTrends`、`matchesDashboard`、`calendarBoundaries` 核对默认 UTC 今天、闰日、跨年、367 天、3 年和 10 年边界、独立去重和累计。 |
| 2026-12-28 | [G04](#g-integration) | [AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java)　`ranksVisits`、`rankingLimits` 核对空省份、直接访问、解绑、文章并列、默认 10、上限 100、无数据和二次读取。 |
| 2026-12-28 | [G05](#g-integration) | [AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java)　`countsMissingRoutes`、`keepsBansIndependent` 与 `HomeApiTest` 核对两网页来源、服务端未知路径、正常 404、封禁触发、剩余时长与握手。 |

### 全项目规范复查 · 2026-12-29

进度保持 38 / 38。按 [AGENTS.md](../AGENTS.md) 复查 396 个 Java 文件，包括 common 7 个、domain 158 个、server 生产 195 个和测试 36 个。以下按相同结论合并列出文件，接口的权限、事务边界、JSON 外层和分页字段保持原约定。

| 文件 | 复核结果 |
| --- | --- |
| [DecimalIdBinder](../DriftingLeaves-server/src/main/java/com/xuan/config/DecimalIdBinder.java)、DecimalId、IdListDTO、BatchIdsDTO、PageViewCreateDTO、GlobalExceptionHandler | 当前路径和查询中的 Long 均为主键。单值与列表分别绑定，ID 格式和去重沿用表单规则，18 个批量入口通过 Size 约束共用上限。字符串形式的采集主键仍由 DecimalId 校验。绑定失败返回字段校验错误。 |
| JacksonConfig、ArticleDetailVO、RoleVO、UserRowVO、LogVO | 标签、权限、菜单和角色使用 Long 列表，审计选中数量保留数值类型，输出时按响应契约转成十进制字符串。核对空数组、数值顺序、超大 ID 和忽略字段。 |
| CaptchaVO、MobileSessionVO、InfrastructureTest | 日志中的对象摘要不含验证图片、验证码标识和会话摘要。响应仍保留客户端需要的字段。 |
| OperationLogAspect、SaTokenAuthorization、OperationType、AuthException、OAuthProperties、WebMvcConfig | 审计按数值主键判断自删除，快照仍保存字符串 ID。登录回调统一读取账号授权。补充错误码、平台配置和字段说明，核对公开路径。 |
| ArticleMapper、StatisticsMapper、DashboardServiceImpl | 文章查询参数与 XML 对齐。工作台使用 PageViewMapper.selectCount，沿用报表的 UTC 边界和全站范围，包含匿名及已解绑的访问。 |
| IFileService、IMusicService、IExperienceService、ISkillService、IOperationLogService、IPageViewService、ISubscriptionService 及各自实现 | 文件、曲目、公开与后台经历、公开技能、日志、浏览记录和订阅的 8 个分页方法使用 IPage.convert。Java 调用方按 IPage 接收，HTTP 分页字段和类型不变。 |
| IArticleService、ICategoryService、ITagService、IFriendLinkService、ISocialService 及各自实现，DiscussionTree、PermissionServiceImpl、RoleServiceImpl、UserServiceImpl、AnalyticsServiceImpl | 查询对象按用途命名，分类和标签的缓存表达式同步改名。移除主键的重复转换，账号与友链仍按整页批量回查。浏览采集按页面路径核对文章。 |
| ArticleRefresh、MessageServiceImpl、SiteIconValidator、SkillServiceImpl | 补充事务提交后回调的失败边界。技能展示与写入共用图标键格式，校验注册状态仍只用于写入。 |
| AdminTaxonomyListTest、AdminLogApiTest | 独立 MVC 测试引入实际的 ID 绑定器。验证前导零、越界、空项、重复参数、合法的多参数批次和仅删除所选目标。 |
| AdminArticleController、AdminCategoryController、AdminCommentController、AdminExperienceController、AdminFileContentController、AdminFileController、AdminLinkController、AdminLogController、AdminMenuController、AdminMessageController、AdminMusicController、AdminPageViewController、AdminPermissionController、AdminRoleController、AdminSkillController | 核对请求参数、业务方法、日志、SpEL 和分页返回值。路径与查询主键直接传入服务。 |
| AdminSocialController、AdminSubscriptionController、AdminTagController、AdminUserController、AdminVisitorController、CvController、FileContentController | 核对请求参数、业务方法、日志、SpEL 和分页返回值。路径与查询主键直接传入服务。 |
| AdminArticleQueryDTO、AdminCommentQueryDTO、AdminLinkDTO、AdminMessageQueryDTO、ArticleFormDTO、ArticleRankingQueryDTO、BatchIdsDTO、CatalogQueryDTO、CategoryAddDTO、CategoryPageQueryDTO、ConfigDTO、ConversationQueryDTO、ExperienceDTO、ExperienceQueryDTO、FileQueryDTO | 核对筛选条件、缺省值、空值和字段说明。审核表单只允许提交 1 通过或 2 驳回。 |
| FileUploadDTO、LinkQueryDTO、LogQueryDTO、MenuUpdateDTO、MessageReplyDTO、MusicFormDTO、MusicQueryDTO、OAuthAuthorizeDTO、OAuthCallbackDTO、PageQueryDTO、PageViewCreateDTO、PageViewQueryDTO、PasswordClearDTO、PasswordSetDTO、PermissionQueryDTO | 核对筛选条件、缺省值、空值和字段说明。审核表单只允许提交 1 通过或 2 驳回。 |
| PublicExperienceQueryDTO、RefererRankingQueryDTO、ReviewQueueQueryDTO、ReviewStatusDTO、RoleQueryDTO、SkillDTO、SocialDTO、StatsQueryDTO、SubscriptionQueryDTO、TagPageQueryDTO、TicketDTO、UserQueryDTO、VisitorQueryDTO | 核对筛选条件、缺省值、空值和字段说明。审核表单只允许提交 1 通过或 2 驳回。 |
| AccountVO、AdminLinkVO、AdminTrackVO、ArticleDetailVO、ArticleMetricVO、ArticleRowVO、AudioMetadataVO、BatchFileResultsVO、CaptchaVO、CategorySortVO、CommentReviewVO、ConfigVO、ConversationVO、DashboardVO、ExperienceVO | 补齐或简化响应字段说明，明确无权限、无记录、空值和各状态的含义。 |
| FileDetailVO、FileVO、LogDetailVO、LogTypeVO、LogVO、MenuNodeVO、MenuVO、MobileSessionVO、OnlineTicketVO、OverviewVO、OwnMessageVO、PermissionVO、PreviewVO、ProfileVO、ProvinceVO | 补齐或简化响应字段说明，明确无权限、无记录、空值和各状态的含义。 |
| PublicExperienceVO、PublicSkillVO、PublicSocialVO、PublicUserVO、RefererMetricVO、ReplyTargetVO、ReviewVO、RoleSummaryVO、RoleVO、SessionVO、SiteVO、SkillVO、SocialVO、SubscriptionRowVO、TrackingVO | 补齐或简化响应字段说明，明确无权限、无记录、空值和各状态的含义。 |
| UserRowVO、UserVO、ViewVO、VisitorVO | 补齐或简化响应字段说明，明确无权限、无记录、空值和各状态的含义。 |
| BaseEntity、BlogArticle、BlogArticleContent、BlogArticleLike、BlogArticleTag、BlogAudioMetadata、BlogCategory、BlogComment、BlogFile、BlogFriendLink、BlogFriendLinkQuota、BlogMessage、BlogMusic、BlogPageView、BlogRssSubscription | 简化类说明，保留关联含义和数据库字段映射，复合主键未单独标记其中一列。 |
| BlogSiteConfig、BlogTag、BlogVisitor、CvExperience、CvSkill、HomeSocialLink、SiteOwnerProfile、SysMenu、SysOperationLog、SysPermission、SysRole、SysRoleMenu、SysRolePermission、SysUser、SysUserOAuth | 简化类说明，保留关联含义和数据库字段映射，复合主键未单独标记其中一列。 |
| SysUserRole | 简化类说明，保留关联含义和数据库字段映射，复合主键未单独标记其中一列。 |

**SQL 与导航**　复核全部 19 个 Mapper XML 的命名空间、语句和参数绑定、动态标签及注释。Article、Comment、Message、Visitor 的 ID 直接绑定 Long。ArticleTag、Comment、Menu、Message、Statistics、User、Visitor 的多列排序分行，工作台的单表计数已移出 StatisticsMapper.xml。其他 11 个文件保留联表、批量关系、排序和条件片段。合计 39 条业务语句、8 个复用片段和 4 个结果映射。离线导航覆盖 360 个生产文件，渲染 620 个视图，7 份 API 分册的 176 个入口一致，含规划项。

**代码检查**　Java 21 语法树未发现 record 声明。domain 的 846 个非静态字段都有 Javadoc。已有方法注释的参数和返回标签与签名一致，4 个工具或常量类的私有空构造器保留原样。未发现业务层使用通用 Service、baseMapper 或 getBaseMapper()，也未在 Controller 中发现 Mapper 依赖。

**功能回归**　初次编译发现序列化器类型不匹配。修正后，ID 绑定和错误码专项分轮出现 13、5、1、1 项失败。逐项修正默认数字转换回退、列表拆分、独立测试装配和校验错误映射，保留原断言。扩展专项 375 项通过，补充敏感字段和批量边界后专项 278 项通过，分页专项 209 项通过，各轮存在重叠。根目录两轮 `mvn -o -B verify` 各通过 32 类 511 项，均为 0 失败、0 错误、0 跳过。使用隔离 H2、仅监听回环地址的临时 Redis 和邮件替身，已停止临时实例。服务包内的依赖与 Mapper XML 核对一致。

### 统一配置复查 · 2026-12-28

进度保持 38 / 38。按[统一配置约定](../AGENTS.md#复用统一配置)复查 common 7 个、domain 158 个、server 生产 194 个和测试 36 个 Java 文件。重点核对 [TimeConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/TimeConfig.java)、[StatisticsCalendar](../DriftingLeaves-server/src/main/java/com/xuan/service/stats/impl/StatisticsCalendar.java)、[DecimalId](../DriftingLeaves-domain/src/main/java/com/xuan/validation/DecimalId.java) 和 [RedisConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/RedisConfig.java)。

| 文件 | 复核结果 |
| --- | --- |
| BlockServiceImpl、JacksonConfig、SessionServiceImpl、TimeConfig、VisitorBlockDTO、WebMvcConfig | MVC 查询参数与 JSON 共用严格的日期、时间和日期时间格式。手机会话沿用数据库时区，手动封禁区分未传、永久和指定截止时间。另核对 `logback-spring.xml` 的控制台、文件和归档时区。 |
| DashboardServiceImpl、StatisticsCalendar、StatisticsServiceImpl、StatsDateQueryDTO、StatsRange | 按同一 UTC 统计日计算工作台和报表。首尾日界分别换算，查询区间含起点、不含终点。日期标签由全局配置输出。 |
| ConfigServiceImpl、ExperienceDTO、SiteConfigJson、SiteServiceImpl | 建站日期以 ISO 日期入库，前后台按接口格式显示。简历直接接收日期类型。 |
| DecimalId、FileServiceImpl、MediaReferences、OperationLogServiceImpl、SessionCredentials | 统一十进制 ID 写法。批量去重、Long 上限、账号核对、文件路径匹配及审计原有的错误处理各自保留。 |
| AdminArticleQueryDTO、AdminCommentQueryDTO、AdminMessageQueryDTO、CatalogQueryDTO、ExperienceQueryDTO、FileQueryDTO、IdListDTO、LinkQueryDTO、LogQueryDTO、MusicQueryDTO、PageViewCreateDTO、PageViewQueryDTO、PermissionQueryDTO、SubscriptionQueryDTO、UserQueryDTO、VisitorQueryDTO | 查询和采集对象共用 26 处 ID 校验。ID 列表仍按原顺序读取。 |
| AdminArticleController、AdminCategoryController、AdminCommentController、AdminExperienceController、AdminFileContentController、AdminFileController、AdminLinkController、AdminLogController、AdminMenuController、AdminMessageController、AdminMusicController、AdminPageViewController、AdminPermissionController、AdminRoleController、AdminSkillController、AdminSocialController、AdminSubscriptionController、AdminTagController、AdminUserController、AdminVisitorController、FileContentController | 路径参数和列表元素共用 49 处 ID 校验。 |
| AdminLinkVO、AdminProfileVO、AdminTrackVO、ArticleDetailVO、ArticleMetricVO、ArticleRowVO、AudioMetadataVO、BatchFileResultsVO、BlogCategory、BlogTag、CategorySortVO、CommentReviewVO、ConversationVO、DashboardVO、ExperienceVO、FileVO、LogVO、MenuVO、OrderItemVO、OverviewVO、OwnMessageVO、PermissionVO、PreviewVO、ProvinceVO、PublicExperienceVO、PublicSkillVO、PublicSocialVO、PublicUserVO、RefererMetricVO、ReviewQueueVO、ReviewVO、RoleSummaryVO、SubscriptionRowVO、TrendVO、UserRowVO、UserVO、ViewVO、VisitorVO | 去掉 80 处重复的数字格式声明。Jackson 负责响应中的大整数，保留页码、音频时长和内部数据的数值类型。 |
| ArticleRefresh、CategoryServiceImpl、RedisConfig、TagServiceImpl | 六个缓存名和默认策略由 RedisConfig 管理。五处分类写入、三处标签写入分别复用各自的失效范围，文章刷新仍等事务提交。 |
| AdminTaxonomyApiTest、AdminUserApiTest、InfrastructureTest、TimeFillTest | 覆盖非默认日期格式、夏令时、建站日期往返、封禁空值、大整数输出、登录时间精度和六个缓存的有效期。 |

**检查结果**　395 个 Java 文件未发现 `record` 声明。19 份 Mapper XML 包含 40 条业务语句、8 个复用片段和 4 个结果映射，核对了命名空间、语句 ID 和参数绑定。359 个生产类路径与架构图一致，脚本渲染 619 个视图，7 份 API 分册的 176 个入口与导航一致，含规划项。

**专项回归**　时间与响应类型首轮 218 项，扩展账号和自定义格式后 277 项。站点和时间 73 项、ID 与统计 132 项、缓存和文章 47 项，均通过。各轮存在重复用例。单独以纽约为 JVM 默认时区，核对应用时区切换为 UTC、上海时的控制台与文件时间戳和归档规则。

**全量回归**　根目录 `mvn -o -B verify` 在缓存调整前通过 509 项。新增缓存有效期测试后再次通过 32 类 510 项，0 失败、0 错误、0 跳过。使用隔离 H2、仅监听回环地址的临时 Redis 和邮件替身，已停止各轮临时实例。三个模块的 JAR 和测试字节码均无 `java.lang.Record` 引用，服务包内两个模块的依赖包和 19 份 Mapper XML 与本次构建一致。

### 普通数据类与审计复查 · 2026-12-28

进度保持 38 / 38。本轮按[数据类与 Lombok 约定](../AGENTS.md#数据类与-lombok)替换生产代码中 10 个、测试中 14 个 Java `record` 声明。Java 21 语法树复查了 392 个源文件，含 common 7 个、domain 157 个、server 生产 192 个和测试 36 个。未发现残留声明或已有方法注释的参数名、返回标签不匹配。

| 文件 | 复核结果 |
| --- | --- |
| BindingVO、ProviderVO、OAuthAuthorizeVO、OAuthExchangeVO、SysUserOAuth、OAuthController、OAuthServiceImpl | 改用普通类和 Lombok，保留授权结果的空字段省略、Redis 授权状态和兑换信息读写。授权地址、会话摘要和平台身份标识不进入对象字符串 |
| DashboardVO、ReviewQueueVO、StatsRange、StatisticsServiceImpl、InfrastructureTest | 提醒和分页使用静态内部类，保留大整数的字符串格式和 `canReview` 字段名。统计区间使用只读字段和标准 getter，核对 UTC 日期边界及 Mapper 绑定 |
| OperationLog、OperationLogAspect、OperationLogServiceImpl、AdminLogApiTest | 采集表单使用固定分组。详情按目标隔离授权码、普通状态、审核和封禁表单，排除越界值。个人中心忽略错误快照。补测混合快照、分组及状态边界 |
| IUserService、IRoleService、IMenuService、IPermissionService 及实现，IExperienceService、IFriendLinkService、ISkillService、ISocialService | 补齐启停、显隐、友链待审和整批失败规则，区分所选角色 ID、原角色和同级菜单 ID |
| SessionCredentials、AccountServiceImpl、AuthServiceImpl、DiscussionTree、CommentServiceImpl、OnlineServiceImpl、CategoryServiceImpl、TagServiceImpl | 说明验证顺序和失败边界，区分初次统计与复核值、登录账号与匿名浏览器 |
| ConfigServiceImpl、ExperienceServiceImpl、FriendLinkServiceImpl、MusicServiceImpl，Article、Statistics、Subscription、User、Visitor 的 Mapper XML | 整理 Lambda 与 Stream 换行、排序、分组、权限列表和封禁筛选。保留复用的统计区间和批量 SQL |
| AdminTestSession、AdminTestOperation、AdminFileApiSupport、AdminFileApiTest、AdminOssFileApiTest、AdminMenuApiTest、AdminPermissionApiTest、AdminRoleApiTest、AdminTaxonomyApiTest、AdminUserApiTest、AuthApiTest、PersonalCenterApiTest | 后台会话和权限请求由测试包共享，认证用例单独保存验证码和授权状态，敏感内容不进入断言输出 |
| ConcurrentDeleteTrigger、AdminContentApiTest、AdminSiteApiTest、AdminReviewApiTest、AdminStatisticsApiTest | 竞争连接只打开当前 H2 库并核对一条写入。评论计数用有超时的同步点控制两端提交顺序，检查独立分支及父子评论的中间值和最终值 |

**检查结果**　核对 19 份 XML、40 条业务语句、8 个复用片段和 4 个结果映射。356 个生产类路径与架构图一致。脚本渲染 616 个视图，7 份 API 分册的 176 个入口与导航一致，含规划项。

**回归**　专项 9 类 205 项通过。根目录 `mvn -o -B verify` 通过 32 类 504 项，两轮均为 0 失败、0 错误、0 跳过。三个模块的 JAR 和测试字节码均未发现 `java.lang.Record` 引用，服务包内依赖及 19 份 XML 与本次构建一致。使用隔离 H2、仅监听回环地址的临时 Redis、邮件和外部服务替身，临时 Redis 均已停止。未接入真实 MySQL、已有 Redis、第三方账号、邮件或 OSS，未操作真实客户端。

### A～H 规范整改与回归 · 2026-12-28

本轮沿用已验收的路由和权限，不增加开发操作，进度仍为 38 / 38。按磁盘核对 common 7 个、domain 157 个、server 192 个生产 Java 文件和 34 个测试源码文件。下表按同类文件列出本轮整改和复核范围，省略 Java 扩展名。

| 文件 | 复核结果 |
| --- | --- |
| AGENTS.md、LikeUtil、InfrastructureTest、OnlineTicketVO、MusicFormDTO | 统一用构造器注入具体 Mapper，通用接口由对应 Mapper 继承。同步 LIKE 工具类名和引用，票据排除在字符串输出外。音乐的类型化 setter 保留提交标记，区分未传、显式清空和恢复默认值 |
| BindingVO、ProviderVO、OAuthAuthorizeVO、OAuthExchangeVO、OAuthServiceImpl、CaptchaServiceImpl | 说明授权字段的用途、登录和绑定的空值边界，核对验证码步骤和依赖名称 |
| AdminArticle、AdminCategory、AdminTag、AdminComment、AdminMessage、AdminMusic、AdminSubscription、AdminVisitor、AdminExperience、AdminLink、AdminSkill、AdminSocial、AdminMenu、AdminPermission、AdminRole、AdminUser 各 Controller，OperationLogAspect、OperationLogServiceImpl | 核对业务参数、日志和 SpEL。81 处审计中 41 处采集表单字段，均明确指定快照键。详情按目标读取审核或封禁状态，保留数值 0，排除其他表单和类型不符的值 |
| 分类、标签、菜单、权限、角色、账号、经历、技能、社交链接、友链的 Service 接口与实现 | 核对 10 张主表删除数，缺项返回 404，本事务的关联变更一并回滚。分类即使顺序不变也从 0 连续编号。保留最后管理员检查和提交后的会话处理 |
| ArticleServiceImpl、MusicServiceImpl、SubscriptionServiceImpl、上述站点资源实现、ICommentService、IMessageService 及实现、DiscussionTree、ReviewDisplay | 单表按已校验的数值 ID 筛选。联表只转换参数，避免相邻大 ID 混淆。核对讨论树的分支、阅读范围和署名展示，写入评论数后复核可见父链 |
| FileContentController、FileReadServiceImpl、FileServiceImpl、AnalyticsServiceImpl、BlockServiceImpl、PageViewServiceImpl、StatisticsServiceImpl、IVisitorService、VisitorServiceImpl、StatisticsMapper、UserMapper | 复核参数含义、查询和写入步骤、显式类型、Lambda 条件换行及日志范围 |
| Article、ArticleTag、Comment、Message、Statistics、Subscription、User、Visitor 的 Mapper XML | 按语句补齐关联、过滤、排序、聚合、缓存或复用条件说明，整理长字段列表和动态分支。订阅资格复用同一段条件 |
| Category、Experience、FriendLink、Menu、Music、Role、RoleMenu、RolePermission、Skill、Social、UserRole 的 Mapper XML | 核对完整排序、授权范围、批量关系写入和集合绑定。保留适合一次执行的 SQL。19 份 XML 共 40 条语句、8 个复用片段、4 个结果映射，命名空间、语句和引用均能对应 |
| ConcurrentDeleteTrigger、AdminTaxonomyApiTest、AdminMenuApiTest、AdminPermissionApiTest、AdminRoleApiTest、AdminUserApiTest、AdminSiteApiTest | 另一连接先提交删除，再检查当前请求的 404 和回滚，覆盖 10 张主表。另测原顺序重排和站点大 ID 筛选 |
| AdminContentApiTest、AdminReviewApiTest、AdminLogApiTest、AdminStatisticsApiTest | 覆盖相邻大 ID、同文不同分支和父子并发审核、审核与封禁快照及详情白名单 |

**保留的约定**　TagPageQueryDTO 作为标签分页的接口类型沿用公共校验。ProfileFieldsDTO 继续共享资料字段与提交标记。复合主键关联表不任选单列标注 `@TableId`，不使用单主键方法。未引入业务查询锁。

**导航复核**　已核对 [API 分册](api/API.md)、[并发处理](write-concurrency.md) 和[架构导航](architecture/index.html)。356 个生产类路径和 141 个已实现的业务 HTTP 方法能对应。脚本渲染 616 个视图，7 份分册的 175 个 HTTP 操作及 1 个 WebSocket 与导航一致，含规划项。

**功能回归**　首轮专项 470 项中 10 项失败。H2 触发器不能用默认连接地址另开连接，改为按当前内存库名连接并禁止新建库。补充访客审计用例后专项 23 类 471 项全部通过。额外尝试的 `clean` 因根目录 target 下已有测试目录被占用而中止，保留该目录。随后在根目录运行 `mvn -o -B verify`，32 类 499 项全部通过，失败、错误、跳过均为 0。最后补充评论和第三方授权注释后，重新编译并复测 AdminReviewApiTest、PersonalCenterApiTest 和 OAuthClientTest，54 项全部通过。打包后核对三模块生产类清单、服务包内的公共模块和领域模块，以及全部 19 份 XML，均与最终构建一致。

**验证边界**　使用隔离 H2、回环地址临时 Redis、邮件和外部服务替身。临时 Redis 已关闭。未连接真实 MySQL、已有 Redis、第三方账号、邮件或 OSS，未运行真实客户端。工作区共 298 条未提交记录，含开工前已有的改动。

### 全项目数据访问和表单复核 · 2026-12-28

- **数据库访问**　23 个服务实现通过构造器注入具体 Mapper。已替换 61 处主表简写和 98 处通用服务调用。29 个 Mapper 继续继承 MyBatis-Plus 的通用接口。16 份 [Mapper XML](architecture/storage.md) 共 26 条业务语句，另有 4 个复用片段、2 个结果映射。文章列表分页后按文章 ID 联查标签，避免标签数量影响分页。
- **输入和错误**　重复的字段类型判断交给 [JacksonConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/JacksonConfig.java)。按字段保留必传、可空、空列表和未知字段规则。唯一键冲突只向客户端返回可公开的字段名和提示。审计按白名单和固定表单键读取。
- **回归**　首轮专项 385 项中 384 项通过，1 项换绑验证码错误码断言失败。修复后相关 90 项和入口复测 136 项均通过。最终专项 22 类 386 项、根目录 `mvn -o -B verify` 全量 28 类 410 项均通过，失败、错误、跳过均为 0。使用隔离 H2、随机回环端口的临时 Redis、邮件和 OSS 替身及临时文件目录。Redis 已关闭。本轮未使用真实 MySQL、邮件、OSS 或客户端。
- **核对范围**　核对了 109 个业务 HTTP 方法与[离线检索图](architecture/index.html)的对应关系，脚本渲染 606 个导航视图。此次不增加功能进度，仍为 26 / 38 项和 91 / 123 个开发操作。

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

<a id="e-integration"></a>

**E01～E06　内容与订阅**　[AdminContentApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminContentApiTest.java) 覆盖 19 个 HTTP 操作。`credentialsAndGrants` 核对凭据、换号与撤权，`contentAudit` 复查审计脱敏。按[认证契约](api/API_ACCESS.md)使用管理站 Cookie 和合法来源，Android 使用 Bearer。两端写入都带 `X-Expected-User-Id`，换号后先刷新身份。

- **双端差异**　只读比对相邻项目的管理网页和 Android 请求封装。旧版 `/api/v1`、`/rss-subscriptions`、`POST …/batch-*`、单曲详情和 `/music/sort-order` 需要按[本组明细](#group-e)切换。统一前缀 `/api`，以下省略。批量状态用 `PUT …/status` 传 `ids, status`，删除用查询串 `?ids=7,12`。
- **E01**　`GET /admin/subscriptions?id=7` 从 `records` 取详情。激活和退订传 1 和 2，待验证不能强制激活。
- **E02**　回收站传 `trash=1`。存受限附件前先建草稿取得 ID，正文保存[博客文章地址](api/API_MEDIA.md#read)，编辑器改用该文章的后台预览路径，每次分段读取都要鉴权。
- **E03**　保存完整表单，编辑省略状态时沿用原值。仅首次发布且当时公开才在提交后异步通知。私密转公开、下架重发和恢复重发均不补发。通知链接按 V2 博客路由使用站点基址下的 `/articles/{slug}`。另一版前端的 `/article/{slug}` 与此不同，上线前需核对实际部署路由。投递失败不回滚文章，未提供持久队列或自动重试。
- **E04**　`DELETE /admin/articles` 回收，`PUT /admin/articles/restore` 传 `ids` 恢复为下架，`DELETE /admin/articles/trash` 永久删除。
- **E05**　`GET /admin/music?id=7` 同样返回分页。省略 `overrideFields` 沿用覆盖项，已覆盖的可空字段传 `null` 清空，列表传 `[]` 重新采用本站音频默认值。歌词地址与格式成对提交。
- **E06**　`GET /admin/music/order` 要求查询和编辑两项权限。`PUT` 同路径提交完整 `ids`，含隐藏项。集合变化后重新拉取。[并发指南](write-concurrency.md)允许同一集合后保存的顺序覆盖之前的顺序。已使用文件仍可被删除，保存、发布或重新展示时会复核。

**E 组测试记录 · 2026-12-28**

1. 仓库根目录运行 `mvn -o -B '-Dtest=AdminContentApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test`。首次缺少 `UniqueElements`，编译未通过，改用集合判重后首批 6 项通过。扩大到 12 项时通过 11、失败 1、错误 0、跳过 0。提交后异步清缓存仍可能读到旧值，改用 `invalidate()` 后复测 19 项通过。加入 `AdminOssFileApiTest` 后两类 35 项通过。上述通过轮次均无失败、错误和跳过。
2. 最终专项 `mvn -o -B '-Dtest=Admin*Test,SaTokenAuthorizationTest,AuthApiTest,HomeApiTest,CvControllerTest,SpringCacheTest,OnlineWebSocketHandlerTest,FileStorageServiceImplTest,FileUploadValidatorTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` 19 类 381 项通过。涵盖账号换绑和删除、分类标签、文件读写与音频、登录授权、缓存和站点资料。
3. `mvn -o -B verify` 全量 28 类 407 项通过，构建及打包成功。最终两轮均为 0 失败、0 错误、0 跳过。使用隔离 H2、临时目录、邮件和 OSS 替身，`TEST_REDIS_PORT` 指向随机空闲端口、仅监听 `127.0.0.1` 且关闭持久化的临时 Redis，测试结束后按进程和端口核对并关闭。未连接业务库或真实外部服务，未做 MySQL、浏览器和真机联调。公开文章、公开播放和本人订阅仍为规划。

<a id="e-style-review"></a>

### E01～E06 代码风格复核 · 2026-12-28

按[代码样例](#style-review)复核 E 组 19 个操作。HTTP 方法、路径、参数和响应保持不变。本次只修正既有任务，进度仍为 26 / 38 项，开发操作仍为 91 / 123 个。

| 文件 | 复核结果 |
| --- | --- |
| `AdminArticleController`、`AdminMusicController`、`AdminSubscriptionController`、`AdminFileContentController` | 6 个查询入口使用 `debug`，13 个写入口在成功后使用 `info`。方法用动作加业务对象，删除仍接收 `ids`，分别绑定 `articleIds`、`musicIds` 和 `subscriptionIds`。 |
| `IArticleService`、`ArticleServiceImpl` | 统一 `pageArticles`、`getArticleById`、`addArticle`、`updateArticle` 等名称。依赖使用 `articleTagMapper`、`articleContentMapper` 等完整名称。核对作者范围、状态条件、分段注释、提交后缓存刷新和首发通知。 |
| `ISubscriptionService`、`SubscriptionServiceImpl`、`INotificationService`、`NotificationServiceImpl` | 区分订阅管理和首发投递。核对激活前后的账号校验及异步通知，不记录收件地址。 |
| `IMusicService`、`MusicServiceImpl`、`MediaReferences` | 手填字段与解析默认值分开处理。核对覆盖项、附件引用、上传者范围和全量排序。 |
| `IFileService`、`FileServiceImpl`、`IFileReadService`、`FileReadServiceImpl` | 核对封面、正文、附件预览的命名和调用顺序。核验文章与文件权限后再处理 Range。 |
| `ArticleMapper`、`ArticleTagMapper`、`SubscriptionMapper`、`MusicMapper` 及同名 XML | 逐项核对 6 条自定义语句的命名空间、方法名、参数及集合绑定。`ArticleContentMapper`、`CommentMapper` 沿用单表操作。 |
| `ArticleFormDTO`、`MusicFormDTO`、`AdminArticleQueryDTO`、`MusicQueryDTO`、`SubscriptionQueryDTO`、`PublishStatusDTO`、`SubscriptionStatusDTO` | 复核中文注释和参数名。保留对外查询字段 `id`、表单原有类型约束及未传、显式空值与空列表的区别。 |
| `ArticleRowVO`、`ArticleDetailVO`、`AdminTrackVO`、`SubscriptionRowVO` | 调整类注释和字段排版，保留原字段名及 ID 序列化方式。 |
| `OperationLogAspect`、`OperationLogServiceImpl` | 完整表单使用固定审计键 `form`，重命名 Java 参数后仍按白名单展示。`SaTokenAuthorization`、`GlobalExceptionHandler` 沿用原权限检查和错误映射。 |
| `AdminContentApiTest`、`AdminOssFileApiTest`、`AdminFileApiSupport`、`AdminFileApiTest` | 复核测试命名、注释及隔离环境。新增 `batchRestoreArticleAudit`，保留 `contentAudit` 对审计字段和脱敏的断言。 |

首次内容与 OSS 专项 38 项中通过 37 项，错误 1 项。新增用例查询全站日志时读到了其他测试账号的批量操作，按当前测试账号筛选后 38 项全部通过。按上方 E 组测试命令重跑扩大专项，19 类 382 项通过。根目录 `mvn -o -B verify` 全量 28 类 408 项通过，打包成功。复测各轮均为 0 失败、0 错误、0 跳过。使用隔离 H2、回环随机端口临时 Redis、邮件和 OSS 替身，临时实例均已关闭。未做真实 MySQL、浏览器或 Android 真机联调。

[文章与订阅](architecture/admin.md)、[曲库和附件](architecture/media.md)与[离线导航](architecture/index.html)已核对 19 组控制器及服务方法，脚本渲染 609 个导航页面通过。

<a id="f-integration"></a>

### F01～F03 双端接入与功能回归 · 2026-12-28

[AdminReviewApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java) 通过真实 HTTP 请求验证管理网页 Cookie 和 Android Bearer。网页带管理站来源，手机凭据不可混用。两端写入必须带 `X-Expected-User-Id`。缺失返回 400，换号返回 409，重新取得账号后再操作。撤权后重新查询权限及数据范围。

- **F01**　网页和手机使用 [评论审核](api/API_ADMIN.md#review)。详情 `GET /admin/comments?id=7` 从 `records` 读取。列表平铺全部层级，`parentId=0` 只查根。首次打开 `GET /admin/comments/7/conversation` 省略页码，根单列，回复默认 20 条。只读者按查询范围定位。审核按文章作者限制，手机另取查询权交集。回收站保留的评论仍能管理，公开定位页码留空。
- **F02**　[留言审核](api/API_ADMIN.md#review) 同样从列表取详情，留言管理要求全站范围。两类审核都用 `PUT …/status` 传 `ids,status`，删除用 `DELETE …?ids=7,12`。回复用 `POST /admin/messages/7/replies`，传 `content,contentFormat,notifyReply`。201 后取 `messageId` 定位。私密接收人按首个私密节点的作者推导，保留父链。关闭留言板只限制发表，不阻止审核。
- **F03**　[`GET /admin/dashboard`](api/API_STATS.md#dashboard) 仅返回可审核的提醒，账号和范围变化后客户端须重建提醒基线。队列 `GET /admin/review-queue?kind=comment` 或 `kind=message` 读取 `items.records`，用 `canReview` 控制操作，私密预览为空。统计权限不足时 PV 为 null。F03 当时只实现 UTC 当日明细计数，后续报表见 [G03](#g-integration)。
- **旧客户端差异**　只读比对相邻项目 `DriftingLeavesV2/Front/Front-Admin/src/api` 的 comment、message、resource 封装，以及 `App-Android/src/api/review.ts` 和原生 MobileSessionModule、MobileSummary。旧版单条详情、`batch-review`、`batch-delete`、移动 `/mobile-admin/summary` 和 `review/{comments|messages}` 需要切换到上述统一接口。统一前缀 `/api`，不保留 `/api/v1` 或移动专用路由。没有修改客户端或实测桌面组件、浏览器和 Android 真机。

**专项证据**

1. 根目录 `mvn -o -B '-Dtest=SaTokenAuthorizationTest,AdminContentApiTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` 通过 40 项。改用 `-Dtest=AdminReviewApiTest` 分轮通过 8、14、20 项，补充实时署名和同文章并发计数后共 22 项。
2. `mvn -o -B '-Dtest=Admin*Test,SaTokenAuthorizationTest,AuthApiTest,HomeApiTest,CvControllerTest,SpringCacheTest,OnlineWebSocketHandlerTest,FileStorageServiceImplTest,FileUploadValidatorTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` 20 类 404 项通过，含 F 组 22 项。各轮失败、错误、跳过均为 0。覆盖账号与授权、换绑、站点设置、文章与回收站、订阅、文件、采集、在线及缓存。
3. 首次根目录 `mvn -o -B verify` 运行 432 项，通过 429，失败 3，错误与跳过均为 0。专项和全量复用了同一临时 Redis，两个 JVM 重用了测试账号，导致 `AdminUserApiTest.managesMobileSessions` 两端初始手机列表和 `AuthApiTest.validatesCredentialsAndRevokesRejectedSessions` 的初始会话断言失败。关闭该实例后换用全新空实例，`mvn -o -B '-Dtest=AdminUserApiTest#managesMobileSessions,AuthApiTest#validatesCredentialsAndRevokesRejectedSessions' '-Dsurefire.failIfNoSpecifiedTests=false' test` 通过 3 项，失败、错误和跳过均为 0。保留原断言，后续每轮单独启动空实例。
4. 再次从根目录执行 `mvn -o -B verify`，29 类 432 项全部通过，失败 0、错误 0、跳过 0，打包成功。仅使用隔离 H2、临时文件目录、邮件与 OSS 替身以及本轮随机端口的 Redis。每次均核对监听进程及 `127.0.0.1` 地址，禁用持久化，通过 `TEST_REDIS_PORT` 指定端口，测试后已关闭本次启动的实例。未连接业务数据库、已有 Redis、真实邮件或对象存储。未做 MySQL 实测及高负载压测。

<a id="f-style-review"></a>

### F01～F03 逐文件复核 · 2026-12-28

对照 [AdminTagController、CategoryServiceImpl 和 TagServiceImpl](#style-review) 复核 F 组触及的文件。下面的类名对应同名 Java 文件，功能回归证据单列在[接入记录](#f-integration)。

| 文件 | 风格与代码核对结果 |
| --- | --- |
| AdminCommentController、AdminMessageController、AdminDashboardController | 逐方法核对 Javadoc、路由、权限和返回类型。6 个读取用 debug，5 个写入成功用 info。审核、删除和新增回复各自的审计表达式对应参数或返回 ID，未记录正文。 |
| AdminCommentQueryDTO、AdminMessageQueryDTO、ConversationQueryDTO、ReviewQueueQueryDTO | 核对筛选字段、ID、时间和页码边界。对话保留未传页码语义，队列只收单数类型名。 |
| ReviewStatusDTO、MessageReplyDTO | 复用批量 ID 校验，审核只接受 1 和 2。回复去首尾空白，按字符计长度，整数开关与请求字段白名单沿用全局配置。 |
| PublicUserVO、ReviewVO、CommentReviewVO、OwnMessageVO、ReplyTargetVO、ConversationVO | 署名只含公开字段，区分两种发言人 ID 位置。核对继承字段、字符串 ID 与总数、布尔标记、根和回复分页。 |
| DashboardVO、PreviewVO、ReviewQueueVO | 提醒只含 ID、时间，摘要空值与零分开，队列内嵌分页，domain 不依赖数据库分页类。 |
| ICommentService、IMessageService、IDashboardService | 接口只声明业务方法，逐个核对参数和返回值说明。 |
| CommentServiceImpl、ArticleServiceImpl、ArticleRefresh | 具体 Mapper、文章作者范围、原状态条件更新和整批复查。抽取原有提交后处理，评论只刷新缓存，不触发文章首发。 |
| MessageServiceImpl、MessageThreads、DiscussionTree、ReviewDisplay | 逐段核对分点注释、完整链校验、分支合并、跨页定位和有效授权投影。私密范围由父链确定。 |
| DashboardServiceImpl | 核对请求内授权、入口与操作交集、数据库时区与 UTC 边界。两个队列均使用真实权限，查询不改变状态。 |
| CommentMapper.java、CommentMapper.xml、MessageMapper.java、MessageMapper.xml | 核对 namespace、方法和参数、署名与直接回复映射。评论父子关联限定文章，私密预览在 SQL 中置空。 |
| UserMapper.java、UserMapper.xml、SubscriptionMapper.java、SubscriptionMapper.xml | 批量署名复用启用授权关联，收件人联查复用有效订阅条件，原字段和授权缓存行为保留。 |
| INotificationService、NotificationServiceImpl | 复核异步调用入口、直接父留言作者、私密可见性和投递失败日志，通知不带原文。 |
| AdminReviewApiTest | 复核场景注释、双端 HTTP 断言、隔离库、邮件替身、两连接竞争与事务提交后的复查。 |
| README.md、admin-progress.md、API.md、API_ADMIN.md、API_BLOG.md、API_STATS.md、API_ACCESS.md、API_SITE.md、API_SYSTEM.md | 核对操作数、接入边界、双端路径、站点开关、账号引用和通知条件。 |
| architecture 下的 README.md、admin.md、blog.md、stats.md、packages.md、storage.md、changes.md、index.html | 校对服务方法、调用图、表与 XML、测试索引及源码状态。脚本渲染 610 个视图，核对 120 个业务 HTTP 方法、7 份分册的 176 个入口和 313 个已有源码链接。 |

<a id="g-integration"></a>

### G01～G05 双端接入与功能回归 · 2026-12-28

[AdminStatisticsApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminStatisticsApiTest.java) 通过本机随机端口请求验证后台 10 个操作和网页共享操作。管理网页使用管理站来源和 Cookie，Android 使用 Bearer。后台写入均带操作者的 `X-Expected-User-Id`，缺失返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`。两端重新读取账号后再提交。`checksGrantsAndAccount` 复查入口与操作的全站交集、多角色合并、撤权和跨端隔离。

- **G01**　[访客](api/API_STATS.md#visitors)按 `id` 从 `records` 读详情。封禁和解封共用 PUT，分别查 `block`、`unblock`。永久封禁显式传 null。有效期内换址仍限制旧 IP，解除一人不影响同 IP 的其他有效封禁。读已提交下按原状态写入，更新零行复查。用 H2 另一连接在第二项写入前删除或改状态，验证 404、409 和首项回滚。删除先按有效状态处理访客，后清空明细的访客 ID，在途采集先提交也保留 PV。
- **G02**　[明细](api/API_STATS.md#visitors)用本地时刻筛选，含起点不含终点，路径和来源按字面包含匹配。删除访客或明细都用查询串 `?ids=7,12`。缺项整批回滚，明细清理后重新读取访客次数、报表和文章阅读量。删号和文章永久删除各自只解除对应关联。
- **G03**　[概览和趋势](api/API_STATS.md#reports)传 UTC 自然日。工作台与默认概览共用明细筛选。全站按访客首次访问，单站取该站保留历史的首次访问。跨周期重复访问按周期分别去重，区间 UV 不累加。首尾周期只取选区内的部分。清理明细可能改变单站最早访问。
- **G04**　[省份、文章、来源](api/API_STATS.md#reports)按区间访客、文章关联明细和来源分组。省份和来源可选站点。文章和来源可传条数。仅查后台统计权限，入口和操作均须为 `ALL`。无数据三项都返回空数组。
- **G05**　[网页上报](api/API_STATS.md#views)只接受 Blog、Admin 的唯一合法 Origin，不使用会话或预期账号头。Home、CV、Bearer 和移动标记被拒。19 次网页上报和 1 次未知路径后仍未封禁，再上报一次触发 24 小时自动限制。新后台请求、公开请求、重复上报和握手被拒，剩余时长不增加。手动限制不影响后台，自动限制不修改访客表。

**客户端差异**　只读核对相邻 `DriftingLeavesV2/Front/Front-Admin/src/api` 下的 visitor、pageView、resource、analytics，管理站与博客的 `src/utils/request.js`，以及 `App-Android/src/api` 下的 visitor、page-view、statistics。旧版 `batch-block`、`batch-unblock`、POST 批删和分开的浏览及新增趋势需分别切换到统一 `/admin/visitors/block`、DELETE 查询串、`/admin/statistics/trends`。网页上报去掉路径中的站点段，统一用 `/api/security/not-found`。Android 不上报。没有改动客户端或增加兼容路由。

**测试命令与结果**

每轮从仓库根目录启动全新空 Redis，只绑定 `127.0.0.1`，关闭 RDB 和 AOF，核对随机端口与进程 PID 后设置 `TEST_REDIS_PORT`。使用独立 H2、临时存储、邮件和 OSS 替身。专项命令为 `mvn -o -B '-Dtest=下列选择器' '-Dsurefire.failIfNoSpecifiedTests=false' test`。

| 选择器或命令 | 通过 | 失败 | 错误 | 跳过 | 说明 |
| --- | ---: | ---: | ---: | ---: | --- |
| `AdminReviewApiTest,HomeApiTest` | 9 | 24 | 7 | 0 | 初选的隔离 Redis 5.0 不支持现有 GETDEL 等命令。关闭该实例，未改会话或票据逻辑 |
| 同上 | 40 | 0 | 0 | 0 | 换独立 Redis 8.12 后原样复验，后续均使用该版本 |
| `AdminStatisticsApiTest` | 14 | 2 | 0 | 0 | 文章排行误接受站点参数，模拟 Mapper 代理不能执行真实合并 |
| 同上 | 18 | 0 | 0 | 0 | 按 DTO 名称绑定参数检查，使用 H2 触发器配合两个事务，增加并发删除和状态变化场景 |
| `Admin*Test,SaTokenAuthorizationTest,SaTokenRedisTest,AuthApiTest,HomeApiTest,CvControllerTest,SpringCacheTest,OnlineWebSocketHandlerTest,SiteOriginResolverTest,FileStorageServiceImplTest,FileUploadValidatorTest` | 427 | 0 | 0 | 0 | 23 类，含补充两种限制独立性后的 G 组 19 项，复查账号、授权、审核、文章、文件、缓存、会话、采集和在线流程 |
| `mvn -o -B verify` | 451 | 0 | 0 | 0 | 30 类全量通过，打包成功，含 G 组 19 项 |

全量结束已核对 JAR，19 份 Mapper XML、3 份 Lua 和 2 份离线地域资源与源码一致，未打入接口文档或初始化 SQL。所有本轮 Redis 实例已停止。未访问业务库、已有 Redis、真实邮件或对象存储。未做 MySQL 实测、生产规模趋势查询压测、浏览器和 Android 真机联调。自动封禁时长通过隔离 Redis 的剩余时间核对，未等待实际 24 小时。并发验证覆盖指定事务次序，普通读和条件写不识别所有旧表单覆盖，已通过鉴权的在途请求仍可能完成。

<a id="g-style-review"></a>

### G01～G05 逐文件复核 · 2026-12-28

对照[代码样例](#style-review)和开工文件快照逐个核对。分派时 HEAD 为 `328ccea`，原有 231 条状态均保留。本轮触及 53 个文件，其中 22 个已有未提交改动，另有 4 个原干净文件（SaTokenConfig、WebMvcConfig、VisitorMapper.java、AdminTaxonomyListTest）和 27 个新增文件，合计 262 条工作区状态。下表类名对应同名 Java 文件。功能证据见[双端验收](#g-integration)。

| 文件 | 风格和一致性检查 |
| --- | --- |
| AdminVisitorController、AdminPageViewController、AdminStatisticsController、AnalyticsController | 逐方法检查多行中文 Javadoc、参数、结果、路径、状态和注解。7 读用 debug，4 写成功用 info，未记录访客指纹、IP、来源或令牌。采集路径保留。 |
| VisitorQueryDTO、VisitorBlockDTO、PageViewQueryDTO | 核对页码、地域、正整数 ID、状态、站点和本地时间。封禁表单复用批量 ID，显式 null 与省略分开，不开放内部标记。 |
| StatsDateQueryDTO、StatsQueryDTO、ArticleRankingQueryDTO、RefererRankingQueryDTO | 日期格式、站点、条数分层声明，核对两个绑定器名称和参数边界。 |
| VisitorVO、ViewVO | 字段逐一比对实体和契约。维护时间仅用于访客，ID 和总次数字符串化，解绑保留 null。 |
| OverviewVO、TrendVO、ProvinceVO、ArticleMetricVO、RefererMetricVO | 比对 XML 别名与类型，计数和 ID 为字符串，空期与空来源分开处理。 |
| IVisitorService、IPageViewService、IBlockService、IStatisticsService | 只声明业务方法，核对中文调用约束、参数、返回和无返回方法。 |
| VisitorServiceImpl、PageViewServiceImpl | 具体 Mapper 构造器注入，Lambda 逐行排列，状态条件删除与解绑同事务，明细按实际行数核齐。 |
| BlockServiceImpl、OperationLogAspect | 分权、固定地址、原状态条件及零行复查。SpEL 对应 `visitorBlockDTO.ids`、`visitorIds`、`pageViewIds`，审计记录实际权限码和必要状态。 |
| DashboardServiceImpl、StatisticsServiceImpl、StatsRange | 检查时钟、日期边界、首尾裁剪、分点注释与全站权限，保留工作台提醒交集。 |
| VisitorMapper.java、VisitorMapper.xml、StatisticsMapper.java、StatisticsMapper.xml | 两个 namespace 和 8 条映射逐项核对。参数均绑定，复杂片段有中文说明，明细按周期独立去重。 |
| SaTokenConfig、WebMvcConfig、NotFoundInterceptor、OnlineHandshakeInterceptor | 逐项核对来源、预检、会话排除、新请求和握手封禁范围，存活检查不访问 Redis。 |
| AdminStatisticsApiTest、AdminTaxonomyListTest | 场景注释、独立夹具、提交顺序、有效断言和异步等待。分类匿名测试使用封禁替身，保留 Sa-Token 401 断言。 |
| README.md、docs/admin-progress.md、API.md、API_ACCESS.md、API_ADMIN.md、API_BLOG.md、API_STATS.md、API_SYSTEM.md | 核对接入范围、共享入口、审计、历史解绑、时间格式和规划操作数。 |
| architecture 下 README.md、stats.md、storage.md、packages.md、changes.md、index.html | 逐项核对图文、源码位置和测试索引。脚本渲染 612 个视图，检查 338 个已有源码位置及 131 个业务 HTTP 方法。7 份 API 分册的 176 个入口与离线图一致。 |

<a id="h-integration"></a>

### H01～H04 三端接入与功能回归 · 2026-12-28

本轮只接入 [账号分册](api/API_ACCESS.md) 的 10 个共享操作。以 `328ccea` 和开工时磁盘的 262 条未提交记录为基线，保留 E、F、G 和全项目风格整改。下列场景由 [PersonalCenterApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/auth/PersonalCenterApiTest.java) 从本机随机端口验证，另用外层事务验证回滚。各项功能与[逐文件风格复核](#h-style-review)分别通过。

- **H01 · 2 项**　`updatesProfile`、`rejectsInvalidProfile` 验证三端本人范围、非法字段、昵称和简介边界、显式清空及两次回读。外链不下载，本站展示图核对文件归属，缺查询权用他人图为 403，私有或缺失为 404。邮箱统一转小写，`changesEmailOnce` 和 `rollsBackEmail` 覆盖首次补绑、大小写、占用、本人和后台用途隔离、账号和地址隔离、限流、发送失败保留旧码、已验证订阅失效、写入失败回滚且旧码不能重用。旧登录和后台发码仍分别通过 AuthApiTest 和 AdminUserApiTest。
- **H02 · 2 项**　`updatesPassword` 验证原密码、首尾空格、64 字符与 72 字节上限、DELETE 请求体、无敏感字段的审计和三端注销。`setsInitialPassword` 通过网页平台登录首次设置密码，显式 null 拒绝。`checksRecentAuthentication` 修改单个终端签发时间，另一端登录不延长窗口。过期返回 403，未设密码清除返回 409。`protectsLastMethod` 不把邮箱或已停用的 QQ 算作登录保障。
- **H03 · 4 项**　`restrictsWebAuthorization`、`validatesCallback`、`expiresStateAndTicket` 验证来源、平台、浏览器、操作、重复字段、签发方、取消、平台失败和未绑定不注册。回调没有正式会话，只回到原站固定完成页。`logsInOnce` 两站各并发兑换同一票据，仅一份 Strict 会话成功。`rechecksLoginTarget` 复查原绑定、停用账号和后台入口。`refusesAccountChanges`、`validatesGiteeAndRevocation` 核对预期账号、换号、同账号换会话、过期和退出。`bindsOnlyOriginalSession` 证明兑换才写入且不切号，两个唯一约束冲突都返回 409。并发同身份幂等，不同身份仅一个成功。
- **H04 · 2 项**　三端只返回本人平台和创建时间。解绑需近期身份，关闭平台仍能解绑。`rollsBackCredentials` 验证清密、解绑在外层事务提交前不注销，回滚后仍可读原资料。`racesPasswordAndBinding` 用 H2 触发器暂停已删除关联的事务，让手机清密先提交，管理网页解绑复查后返回 `409 LAST_LOGIN_METHOD`，绑定保留。B05 删号清理和历史保留沿用 AdminUserApiTest。

**客户端差异**　只读核对相邻 DriftingLeavesV2。两站均先去掉业务路径上的旧 `/blog` 或 `/admin` 前缀，保留统一 `/api`。两站会话 Cookie 分开，Android 登录后只传 Bearer。三端本人写入、网页 BIND 发起与兑换都传 `X-Expected-User-Id`。换号后重读身份，不自动重放。登录授权不要求此头。密码变更或解绑成功后重新登录。

| 入口 | 已检查位置和接入差异 |
| --- | --- |
| 博客网页 | Front-Blog 的 `src/api/account.js`、`auth.js` 与 `views/OAuthComplete/index.vue`。资料从 PATCH /blog/me/profile 迁到 PATCH /me。完成页当前侧重 LOGIN，绑定需按 operation 处理原窗口和原账号。清密用 DELETE 的 JSON 请求体 |
| 管理网页 | Front-Admin 的 `src/api/auth.js` 与 `views/OAuthComplete.vue`。从 GET /me 一次读取身份、权限和菜单。绑定由原窗口兑换，结果不明时查绑定列表。原 /admin/me/profile 改用 /me |
| Android | `App-Android/src/api/auth.ts` 和原生 `MobileSessionModule.kt`。核对原有 /me/profile、密码、发码和解绑路径白名单。按共享路径调整并核对 DELETE 正文。手机只查和解绑，新增绑定由网页完成 |

**执行和结果**　从根目录分别启动 6 个临时 Redis 8.12.2，随机端口，`bind 127.0.0.1`、`save ""`、`appendonly no`。逐轮核对唯一监听地址和所属 PID 后设置 `TEST_REDIS_PORT`。测试使用 H2、独立临时目录和邮件、OSS、OAuth 替身。每轮结束只停止该轮进程，均已退出。专项使用 `mvn -o -B '-Dtest=下表选择器' '-Dsurefire.failIfNoSpecifiedTests=false' test`。

| 命令或选择器 | 通过 | 失败 | 错误 | 跳过 | 说明 |
| --- | ---: | ---: | ---: | ---: | --- |
| `AdminUserApiTest,AuthApiTest,InfrastructureTest` | 0 | 0 | 7 | 0 | 首轮隔离脚本把平台开关置为空字符串，配置绑定失败。按 Surefire 启动错误统计 |
| `AdminUserApiTest,AuthApiTest,InfrastructureTest,OAuthClientTest` | 76 | 0 | 0 | 0 | 移除临时进程中的空环境变量，验证无配置启动，加入三平台适配验证 |
| `PersonalCenterApiTest` | 8 | 1 | 0 | 0 | 误将没有文件查询权使用他人公开图预期为 404。对照 C02 后分别断言 403 和 404 |
| `PersonalCenterApiTest,OAuthClientTest` | 26 | 0 | 0 | 0 | 增加两站回调、兑换、换号与并发绑定 |
| `PersonalCenterApiTest,OAuthClientTest,AuthApiTest,AdminUserApiTest,AdminRoleApiTest,AdminPermissionApiTest,AdminLogApiTest,AdminFileApiTest,AdminOssFileApiTest,AdminContentApiTest,AdminReviewApiTest,SaTokenAuthorizationTest,SaTokenRedisTest,SpringCacheTest,InfrastructureTest,GlobalExceptionHandlerTest,SiteOriginResolverTest` | 297 | 0 | 0 | 0 | 17 类。补充预检、Gitee 与撤销、同身份并发，控制清密提交顺序。复验登录、账号、角色、文件、订阅、审计及缓存 |
| `mvn -o -B verify` | 480 | 0 | 0 | 0 | 32 类全量打包通过，含个人中心 24 项及平台适配 5 项 |

[OAuthClientTest](../DriftingLeaves-server/src/test/java/com/xuan/integration/oauth/OAuthClientTest.java) 在 HTTP 发送处使用替身，检查 GitHub、Gitee、QQ 的授权地址、换码、稳定身份和错误处理。个人中心 HTTP 测试在 OAuthClient 边界替换平台，模拟浏览器是否附带 Cookie。核对短期凭据 TTL 后直接使键过期。没有实测外部平台、浏览器跨站行为、真机、真实 SMTP、OSS、生产 MySQL 及压力场景。并发结论限于已验事务顺序，已通过鉴权的在途操作仍可继续。部署关闭平台前须另查受影响账号。注册创建、本人订阅和其他手册外规划入口没有新增映射。

<a id="h-style-review"></a>

### H01～H04 逐文件风格复核 · 2026-12-28

核对开工清单和交付清单。本轮涉及 55 个文件，31 个在原清单中，另有 4 个原有文件首次修改、20 个新增 Java 文件。最终工作区 286 条，未将其他改动记入 H 组。下表按文件名列出复核结果，Java 省略扩展名。对照 AdminTagController、CategoryServiceImpl.updateCategory、TagServiceImpl、AuthController 和 G 组写法复核中文 Javadoc、参数和返回值、分步注释、依赖名、显式类型和 Lambda 条件。

| 文件 | 复核结果 |
| --- | --- |
| common 的 AuthException、OperationType，server 的 GlobalExceptionHandler | 认证异常按 403、409 分派，沿用现有审计类型，提示不回显敏感输入 |
| ProfileFieldsDTO、ProfilePatchDTO、UserFormDTO、JacksonConfig | 资料字段共用，管理字段只在后台，提交标记区分省略与清空，换绑码保留前导零，非文本按无效码处理 |
| PasswordSetDTO、PasswordClearDTO、OAuthAuthorizeDTO、OAuthCallbackDTO、TicketDTO | 类型明确，原密码禁止显式 null，平台操作白名单，回调重复值拒绝，票据只接受指定长度的字符串 |
| BindingVO、ProviderVO、OAuthAuthorizeVO、OAuthExchangeVO | 摘要字段按契约，兑换结果只含对应分支，不返回身份标识或平台令牌 |
| MeController、OAuthController | 路由、JSON 正文、回调查询串、预检和 303 分开处理。查询 debug、写成功 info。日志排除凭据及跳转地址 |
| OperationLog、OperationLogAspect | SpEL 的 `#operatorId` 来自操作前会话，注销后仍能异步记录目标，不采集个人表单 |
| WebMvcConfig、SaTokenConfig、SecurityConst | /me 子路径和两站预检、管理端入口、匿名登录和绑定的鉴权位置逐项核对 |
| IAccountService、AccountServiceImpl、ICaptchaService、CaptchaServiceImpl | 接口声明调用规则，具体 Mapper 条件更新，旧值复查、订阅同事务，限流与原子消费继续共用 |
| ISessionService、SessionServiceImpl、AuthServiceImpl、LoginMethods | 当前终端标记仅由服务端设置，普通登录不标平台。签发前后复核绑定，检查最后方式及提交后注销 |
| IOAuthService、OAuthServiceImpl、OAuthBindings | 业务流程与绑定事务分开，外部通信在写事务之外，具体 OAuthMapper 和 UserMapper 直接使用，双唯一约束与读已提交复查。无新增 SQL 或 XML |
| OAuthProperties、OAuthClient、application.yml | 显式开关和环境变量占位，固定 HTTPS 平台地址与超时，不跟随重定向，异常原文不回传 |
| PersonalCenterApiTest、OAuthClientTest | 按场景解释预期，保留旧断言，平台 HTTP 替身和业务替身分层，真实本机请求及 H2 提交顺序复核 |
| 根 README.md、docs/admin-progress.md、API.md、API_ACCESS.md、API_SYSTEM.md、API_MEDIA.md、API_BLOG.md | 已接入、规划、三端差异、验收数量、会话与订阅边界一致 |
| architecture 下 README.md、access.md、system.md、storage.md、media.md、blog.md、packages.md、changes.md、index.html | 核对流程图、类与方法、表和测试索引。离线脚本渲染 176 个入口、410 个类和 30 张表，核对 356 个已有源码位置。七份 API 分册与索引参数和结果一致 |

核对打包产物，19 份 Mapper XML、3 份 Lua、2 份离线地域资源和应用配置与源码一致，包中无测试类、初始化 SQL 或文档。核对 `git status --short -uall`、`git diff --check` 和未跟踪文件，无本轮构建产物、凭据、本地配置、数据库迁移、客户端或 AGENTS.md 变更。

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

[代码风格复核与回归结果](#e-style-review)

- [x] **E01　邮件订阅管理** · 已完成 · 3 个操作 · [接口契约](api/API_ADMIN.md#subscriptions)
  - 依赖 A02。
  - 要求 `ALL` 范围。只允许激活账号启用、邮箱已验证且未变更的订阅。后台不能代用户确认或重复发信。

- [x] **E02　文章列表、详情与附件预览** · 已完成 · 3 个操作 · [文章](api/API_ADMIN.md#articles) · [文件读取](api/API_MEDIA.md#read)
  - 依赖 A03、C02。
  - 列表与回收站共用查询。`SELF` 仅限本人，即使指定其他作者也不扩大范围。越权详情返回 404。预览须同时核验文章、文件权限及关联。

- [x] **E03　文章保存、发布与下架** · 已完成 · 3 个操作 · [接口契约](api/API_ADMIN.md#articles)
  - 依赖 E01、E02。
  - 正文、标签、分类和附件地址在同一事务保存。编辑已发布文章或切换发布状态另查发布权。仅首次发布且当次公开时通知订阅者，重发保留首发时间。

- [x] **E04　回收、恢复与永久删除** · 已完成 · 3 个操作 · [接口契约](api/API_ADMIN.md#articles)
  - 依赖 E03。
  - 恢复后为下架状态。永久删除仅限回收站，要求 `delete` 和 `purge`。清理正文和互动关联，解除浏览关联，保留文件、统计和审计历史。

- [x] **E05　曲库与手动覆盖** · 已完成 · 3 个操作 · [曲目](api/API_MEDIA.md#music) · [音频解析](api/API_MEDIA.md#metadata)
  - 依赖 C02、C03。
  - 合并音频默认值和手动覆盖值。区分未修改、显式清空和恢复默认，校验歌词格式。多首曲目引用同一音频时互不覆盖。

- [x] **E06　曲目显隐、排序与移除** · 已完成 · 4 个操作 · [接口契约](api/API_MEDIA.md#music)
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

[功能回归与双端接入](#f-integration)和[逐文件复核](#f-style-review)均通过。仅计本组 11 个后台操作，当日 PV 内部查询不计 G03。

- [x] **F01　评论审核与对话定位** · **已完成** · 4 个操作 · [接口契约](api/API_ADMIN.md#review)
  - 依赖 A02 和文章归属查询。
  - 按文章作者限定范围，首次打开定位目标回复所在页。审核只改选中项，删除连同子树。Android 审核取查询权与审核权的交集。

- [x] **F02　留言审核与后台回复** · **已完成** · 5 个操作 · [接口契约](api/API_ADMIN.md#review)
  - 依赖 A02、D01。
  - 留言管理要求 `ALL`。批量通过按整批最终父链校验，后台回复检查留言板开关和父链状态、继承私密范围并以操作者署名。

- [x] **F03　工作台、待审队列与移动提醒** · **已完成** · 2 个操作 · [接口契约](api/API_STATS.md#dashboard)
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

[双端接入与功能回归](#g-integration)和[逐文件复核](#g-style-review)均通过。工作台与概览共用计数，F03 不重复计入。公开博客汇总仍在规划中。

- [x] **G01　访客与手动封禁** · **已完成** · 3 个操作 · [接口契约](api/API_STATS.md#visitors)
  - 依赖 A02，复用现有 `IBlockService`。
  - 封禁与解封分权。手动封禁只影响公开站点的 HTTP 和 WebSocket 握手，到期自动失效。删除前须先解封，删除后保留浏览记录。

- [x] **G02　浏览明细与清理** · **已完成** · 2 个操作 · [接口契约](api/API_STATS.md#visitors)
  - 依赖 A02，复用现有浏览采集。
  - 按站点、访客、账号、文章和时间查询。时间含起点不含终点，删除 PV 不扣减文章阅读量。

- [x] **G03　概览与访问趋势** · **已完成** · 2 个操作 · [接口契约](api/API_STATS.md#reports)
  - 依赖 A02，复用现有浏览采集。
  - 按站点和日期筛选访问数据，区分 PV、周期去重 UV 和首次访问。按日、月或年补齐空期。工作台与概览共用 UTC 当日 PV 口径。

- [x] **G04　地区、文章和来源排行** · **已完成** · 3 个操作 · [接口契约](api/API_STATS.md#reports)
  - 依赖 G03。
  - 省份按访客统计，文章按区间浏览明细统计，来源同时返回浏览量与去重访客数。核对排行上限和无数据情形。

- [x] **G05　网页未知路由上报** · **已完成** · 1 个操作 · [接口契约](api/API_STATS.md#views)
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

- [x] **H01　本人资料与换绑邮箱** · **已完成** · 2 个操作 · [接口契约](api/API_ACCESS.md#profile)
  - 依赖 A01、A02、C02。
  - 只修改当前账号。头像可清空，邮箱不可清空。换绑须验证新地址并终止旧邮箱订阅，复用 B04 的换绑规则。

- [x] **H02　设置、修改与清除密码** · **已完成** · 2 个操作 · [接口契约](api/API_ACCESS.md#profile)
  - 依赖 A02。
  - 验证近期身份，已有密码时校验原密码。首次设密、改密和清除分别校验，清除后保留可用登录方式，改密使受影响会话失效。

- [x] **H03　第三方登录与网页绑定** · **已完成** · 4 个操作 · [接口契约](api/API_ACCESS.md#oauth)
  - 依赖 A02。
  - 按启用平台支持 GitHub、Gitee、QQ。核对站点、浏览器、平台和操作，回调至固定页面，票据限时一次兑换，未绑定不自动注册。

- [x] **H04　绑定列表与解绑** · **已完成** · 2 个操作 · [接口契约](api/API_ACCESS.md#oauth)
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
