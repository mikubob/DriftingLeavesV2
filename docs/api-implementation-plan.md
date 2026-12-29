# DriftingLeaves 博客前台接口分批实施计划

目标是补齐七份 [API 分册](api/API.md) 中尚未接入的 **34 个 HTTP 操作**。起点为 `cc565cd` 及核对时工作区的文档修改，已接入 141 / 175 项，其中后台 119 项。WebSocket 和健康检查另计。以下路径省略 `/api`，同一地址的不同 HTTP 方法分别计数。

## 如何派发

给每个 Agent 一次分配一批。按编号顺序执行即可。若要并行，按下表的前置批次和共享文件安排。先把以下提示中的批次号替换为实际编号。

> 请在 DriftingLeavesBackend 中执行 `docs/api-implementation-plan.md` 的 **B01** 批次。先运行 `git status`，阅读 `AGENTS.md`、本计划的通用要求、本批链接的 API 契约和架构分册，核对前置成果与实际代码。仅完成本批接口及必要的配套改动，补齐测试、文档和离线索引。按本计划验收并更新本批进度，交接时列出已完成和仍缺的路由、测试结果、共享改动及遗留问题。保留其他人的工作，不自动开始下一批。

<a id="progress"></a>

## 进度与依赖

| 批次 | 任务 | 项数 | 前置批次 | 状态 | 负责人 / 验收记录 |
| --- | --- | ---: | --- | --- | --- |
| [B01](#b01) | 文章列表、详情与导航 | 3 | 无 | 已完成 | Codex B01 开发，主控复验通过。[验收记录](#b01-acceptance) |
| [B02](#b02) | 归档、作者、排行与公开统计 | 4 | B01 | 待领取 | — |
| [B03](#b03) | 公开文章附件 | 1 | B01 | 待领取 | — |
| [B04](#b04) | 博客注册 | 1 | 无 | 待领取 | — |
| [B05](#b05) | 点赞与我的点赞 | 3 | B01 | 待领取 | — |
| [B06](#b06) | 文章评论与我的评论 | 4 | B01 | 待领取 | — |
| [B07](#b07) | 留言板与我的留言 | 4 | B06 的讨论规则和本人入口 | 待领取 | — |
| [B08](#b08) | 公开友链与本人申请 | 4 | 无 | 待领取 | — |
| [B09](#b09) | 公开歌单与曲目文件 | 2 | 无，可与 B03 协调后复用文件输出 | 待领取 | — |
| [B10](#b10) | RSS 与站点地图 | 2 | B01 | 待领取 | — |
| [B11](#b11) | 本人订阅与邮件票据 | 6 | 无，最终与 B07 联测 | 待领取 | — |
| **合计** | **待补业务接口** | **34** | | | |

- **领取与交接**　先核对当前分支和路由，已落地的操作只补缺口。只改自己这一行，填入负责人，状态依次为“进行中”“待验收”“已完成”。遇到阻塞写明原因、剩余操作和可继续的步骤。部分完成按路由交接，不将整批勾完。
- **并行安排**　首轮可分配 B01、B04、B08、B09 或 B11。B01 合入后再分派 B02、B03、B05、B06、B10。B07 沿用 B06 的本人入口和可见性测试。需要登录的批次可用已有博客测试账号，不依赖注册上线。
- **冲突处理**　并行时优先使用各自工作树。B01 与 B02 共用文章读取服务，B03 与 B09 共用 `FileContentController`、`IFileReadService` 和实现，B06 与 B07 共用 `MyDiscussionController`。同组先合入一批，后续批次基于最新文件增量修改。不要用旧文件覆盖已合入的方法。
- **公共文件**　各批写明对 `WebMvcConfig`、`SaTokenConfig`、会话处理、API 总览、架构索引和进度表的改动。并行时由负责合并的 Agent 逐批核对并整合这些文件，再执行合并后回归。没有独立工作树时按编号串行修改。

## 每批通用要求

1. **核对契约。** 阅读 [开发约定](../AGENTS.md)、[统一格式和错误码](api/API.md#forms)、[授权与凭据](api/API_ACCESS.md#login)、[变更检查](architecture/changes.md)及[写入并发规则](write-concurrency.md)。API 分册定义对外行为，架构分册中标记为目标的类名、方法是放置建议。先查现有实现和[建表脚本](../db/init/drifting_leaves_v2.sql)，复用已有实体、Mapper 和服务。遇到实质冲突记录依据，不自行改变外部契约。
2. **核对访问入口。** 检查 [WebMvcConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/WebMvcConfig.java) 的过滤器注册、跨域预检、请求头和封禁范围，以及 [SaTokenConfig](../DriftingLeaves-server/src/main/java/com/xuan/config/SaTokenConfig.java)、[SessionInterceptor](../DriftingLeaves-server/src/main/java/com/xuan/interceptor/SessionInterceptor.java) 和 `SecurityConst`。现有博客路径主要覆盖展示图，逐项区分公开读取、可选身份、博客登录、登录前注册和公开票据。不要整体放行 `/blog/**`，也不要改变管理端和共享 `/me` 的既有访问规则。
3. **核对身份。** 博客本人操作从有效博客会话取用户，管理网页和 Android 凭据不能代用。使用会话的写请求校验 `X-Expected-User-Id`，缺失返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`。注册与邮件票据无需该头。读取评论、留言时未带此头按匿名处理。身份相关响应不得共享缓存。
4. **按项目分层。** Java 21，普通 Java 类，生产和测试均禁用 `record`。Controller 通过构造器注入服务接口，业务、事务和权限范围放在实现类。DTO 校验输入，VO 不含表实体或内部敏感字段。沿用 `Clock`、ID 和邮箱工具、统一序列化与分页。日志、审计和 `toString()` 不记录密码、验证码、会话或票据。新增类型和方法按项目要求写中文注释。
5. **保证写入一致。** 服务端检查归属、状态及并发结果。复合主键带齐业务条件。事务回滚不发通知、不更新外部缓存。文章和留言复用已有提交后事件，先使缓存失效，再通知，隔离单次投递失败。新增缓存要列出失效条件，验证后台变更后前台结果。
6. **按批交付。** 下列每批的验收项都要有可复现测试。每个操作至少覆盖正常响应和适用的错误分支，核对 HTTP 状态、响应字段、ID 与计数类型。最后执行[统一验收与交接](#acceptance)。

<a id="b01"></a>

## B01　文章列表、详情与导航

[阅读契约](api/API_BLOG.md#articles) · [文章服务设计](architecture/blog.md#articlecontroller) · [浏览采集](api/API_STATS.md#views)

- [x] `GET /blog/articles`　分页检索
- [x] `GET /blog/articles/{slug}`　文章详情
- [x] `GET /blog/navigation`　分类和标签导航

**实施**　新增公开读取入口和 `IArticleReadService`。比对 `AnalyticsServiceImpl` 与 `NotificationServiceImpl` 中的公开条件，统一已发布、公开、未回收且首次发布时间已到的判断。将可复用的查询规则、文章列表投影和测试数据位置写进交接记录，供后续批次使用。

**验收**

- 同组数据包含草稿、下架、私密、回收、未来发布、恰好到时和正常公开文章。列表、导航计数、上下篇与推荐范围一致，非公开详情返回 404。
- 多条件取交集。分类或标签的 ID 和别名同维互斥。隐藏分类筛选为空，所属公开文章仍可读且分类为空。验证置顶、发布时间和 ID 排序及批量回填。
- 详情验证 Markdown 字数、每分钟 300 字向上取整且至少 1 分钟、同一展示分类最多 6 篇推荐。成功读详情才累计阅读量，并发读取不丢数。列表、点赞状态、PV 采集均不重复计数。

<a id="b01-acceptance"></a>

### B01 验收与交接（2026-12-29）

- 上述 3 项全部通过，本批无遗漏。七份 API 分册与 Controller 映射双向核对，共接入 144 / 175 项，后台保留 119 项。没有重复映射或契约外的业务路由。
- [ArticleReadServiceImpl](../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleReadServiceImpl.java) 负责分页、详情和导航。单表查询复用 [ArticleVisibility.publicArticles](../DriftingLeaves-server/src/main/java/com/xuan/validator/article/ArticleVisibility.java)。[ArticleMapper.xml](../DriftingLeaves-server/src/main/resources/mapper/ArticleMapper.xml) 中的 `publicArticle` 用于联查、导航和原子计数，`selectPublicArticles` 与 `publicArticleRow` 提供列表投影，标签按页批量回填。
- [ArticleApiTest](../DriftingLeaves-server/src/test/java/com/xuan/controller/blog/ArticleApiTest.java) 和 [public-articles.sql](../DriftingLeaves-server/src/test/resources/sql/public-articles.sql) 提供固定时钟、公开边界和并发场景。执行 `mvn test "-Dtest=ArticleApiTest,HomeApiTest,AdminContentApiTest,AdminReviewApiTest,AdminStatisticsApiTest" "-Dsurefire.failIfNoSpecifiedTests=false"`，104 项通过，其中本批 13 项。按[统一验收](#acceptance)执行分层与装配检查，11 项通过。`mvn verify` 共 531 项通过，失败、错误和跳过均为 0。各组数字有重叠。
- 使用 H2 和独立 Redis 8.12.2，未在真实 MySQL 上复测。未变更表结构或新增缓存。`WebMvcConfig`、`SaTokenConfig` 和 `SecurityConst` 只为本批三条路径配置公开读取，保留封禁检查，未改 `SessionInterceptor`。已同步 API、架构、离线索引和 README。
- B02 需基于本批代码扩展读取服务。接入附件、点赞与评论时，按各自权限将子路径的跨域规则注册在 `/blog/articles/**` 拒绝规则之前。B05 需将本批的未开放路径断言换成登录后查询点赞状态不增加阅读量的联测。

<a id="b02"></a>

## B02　归档、作者、排行与公开统计

[文章契约](api/API_BLOG.md#articles) · [公开统计](api/API_STATS.md#reports) · [统计入口设计](architecture/stats.md#statisticscontroller)

- [ ] `GET /blog/archives`　分页月份归档
- [ ] `GET /blog/authors`　作者列表和个人页
- [ ] `GET /blog/article-rankings`　热门榜
- [ ] `GET /blog/statistics`　博客汇总

**实施**　扩展 B01 的读取服务，博客汇总放入现有 `IStatisticsService`。聚合查询沿用 B01 的公开条件，核对联表造成的重复计数。

**验收**　归档按首次发布时间倒序分月，作者至少有一篇公开文章，按文章数降序、用户 ID 升序。榜单覆盖全站与本月、阅读与点赞、默认 5 条及 1～20 边界。公开统计核对六个计数字段，区分博客与主页、简历流量，覆盖空库、UTC 日界和匿名访问。文章累计阅读量与访问明细 PV 分别验证。

<a id="b03"></a>

## B03　公开文章附件

[下载契约](api/API_MEDIA.md#read) · [文件读取设计](architecture/media.md#filecontentcontroller)

- [ ] `GET /blog/articles/{articleId}/files/{fileId}/content`　公开文章附件

**实施**　扩展 `FileContentController` 和 `IFileReadService`。复用 `MediaReferenceServiceImpl` 的真实引用判断及现有文件流输出。先验证文章公开且封面或渲染后正文确实引用该文件，再处理区间请求。保留后台预览与展示图原有规则。

**验收**　覆盖封面、正文、相似路径、代码示例、跨文章引用、移除引用和下架。未获授权的读取返回 404，不能借 Range 取得文件大小。分别验证 200、206、416 和存储不可用的 503，以及跨域读取响应头。与 B09 共享通用输出逻辑，分开验证授权条件。

<a id="b04"></a>

## B04　博客注册

[注册规则](api/API_ACCESS.md#roles) · [表单与验证码](api/API_ACCESS.md#login) · [注册时序](architecture/access.md#authcontroller)

- [ ] `POST /auth/register`　创建博客账号

**实施**　扩展 `AuthController`、`IAuthService`，复用 `ICaptchaService`、`PasswordHasher` 和 `IRoleService.selectRegistrationRole`。核对登录前公开路径。使用新图形码和 `REGISTER` 用途邮件码，归一化邮箱，校验用户名与密码字节数。创建账号与关联角色必须在同一事务内。

**验收**　有效配置返回 201 和用户资料，不自动登录。未配置、角色停用、非 SELF、含菜单、悬空或越界权限（含停用项）均返回 `409 REGISTRATION_CLOSED`，不留账号或关联，不回退到种子角色。覆盖重复用户名或邮箱并发、验证码错用与重放、伪造角色和状态、非博客来源及旧 Cookie。回归后台创建账号。

<a id="b05"></a>

## B05　点赞与我的点赞

[点赞契约](api/API_BLOG.md#likes) · [点赞服务设计](architecture/blog.md#articlelikecontroller)

- [ ] `GET /blog/articles/{articleId}/like`　查询本人状态
- [ ] `PUT /blog/articles/{articleId}/like`　设置目标状态
- [ ] `GET /me/likes`　我的点赞列表

**实施**　使用 `IArticleLikeService`、`ArticleLikeMapper` 和文章与用户联合键。两个读取操作要求博客登录，设置状态另查 `blog:article:like`。在同一事务内按实际增删结果维护总数。

**验收**　重复提交同一布尔值、并发点赞、取消、失败回滚后，记录与计数一致且不为负。切换账号只重查状态，未点赞返回 `liked=false` 及当前总数。非公开文章不能操作，本人列表按点赞时间倒序且仅含仍公开文章。

<a id="discussion"></a>

## B06 与 B07 共用的讨论规则

[发言与父链可见性](api/API_BLOG.md#discussion) · [我的发言](api/API_BLOG.md#mine) · [后台审核](api/API_ADMIN.md#review)

B06 先建立讨论分页、可见性及本人删除的共用测试场景，B07 在此基础上补私密规则。复用 `DiscussionTree`、已有审核服务和组装器。公开结果与后台结果分别按契约筛选字段。

- **查询**　根评论从新到旧，根留言从旧到新。传 `parentId` 后按时间、ID 升序分页全部可见后代，每页最多 50 条，保留直接父 ID。每层均须已通过或由本人发表，列表、总数、后代数和直接父项摘要使用同一可见范围，摘要最长 120 字。
- **发言**　验证相应 `create` 权限、数学验证码、站点开关和去空白后 1～2000 字正文。按审核权限和开关判断是否免审，免审仍须有发表权限。只能回复同一讨论内已通过且祖先全部通过的节点。不可见返回 404，可见但不可回复或禁止发表返回 409，原有历史仍可读。成功创建返回 201。
- **本人记录**　仅本人可见，按每页 10 条根记录计算 `rootParentId` 与公开定位页，无法定位时 `page=null`。删除需本人拥有目标节点及对应 `deleteOwn` 权限，移除该节点与所有后代（含他人的回复），保留祖先和同级。
- **共用验收**　至少构造三层回复，用游客、本人、其他作者和审核者检查父链、跨页、待审、驳回、审核变化与整支删除。测试后台审核与前台删除交错后无残留回复或错误计数。

<a id="b06"></a>

## B06　文章评论与我的评论

[评论入口](architecture/blog.md#commentcontroller) · [个人入口](architecture/blog.md#mydiscussioncontroller)

- [ ] `GET /blog/articles/{articleId}/comments`　评论与后代分页
- [ ] `POST /blog/articles/{articleId}/comments`　评论或回复
- [ ] `GET /me/comments`　我的评论
- [ ] `DELETE /me/comments/{commentId}`　删除本人评论分支

**实施**　扩展 `ICommentService`，增加 `CommentController` 和 `MyDiscussionController` 的评论方法。使用 B01 公开条件，发表还要校验 `allowComment`，评论仅限纯文本。

**验收**　执行[共用场景](#discussion)。额外验证跨文章回复、文章关闭评论、非公开文章、具有发布权限的本文作者免审与非本文作者对照。本人列表支持文章和状态筛选，非公开文章隐藏标题与别名。审核或删除后按整条父链核对公开评论数。

<a id="b07"></a>

## B07　留言板与我的留言

[留言入口](architecture/blog.md#messagecontroller) · [本人入口](architecture/blog.md#mydiscussioncontroller) · [回复邮件](api/API_BLOG.md#subscription)

- [ ] `GET /blog/messages`　留言与后代分页
- [ ] `POST /blog/messages`　留言或回复
- [ ] `GET /me/messages`　我的留言
- [ ] `DELETE /me/messages/{messageId}`　删除本人留言分支

**实施**　扩展 `IMessageService` 和 B06 的本人入口，复用 `IMessageThreadService`、`MessageRepliedEvent`、`MessageNotificationListener`。区分纯文本与 Markdown，清理输出 HTML。首次私密节点的作者为接收人，回复继承私密，逐层验证接收人和节点作者资格。

**验收**　执行[共用场景](#discussion)。用三名不同账号验证私密父链，公开端不泄露摘要、计数和他人的通知选择。审核通过不能使悄悄话公开。验证直通回复与待审后通过均只通知符合条件的直接父作者。自回复、重复审核、关闭通知、订阅无效和事务回滚均不发信，邮件不含私密原文。

<a id="b08"></a>

## B08　公开友链与本人申请

[友链契约](api/API_SITE.md#links) · [公开列表](architecture/site.md#linkcontroller) · [申请入口](architecture/site.md#linkapplicationcontroller)

- [ ] `GET /blog/links`　展示友链
- [ ] `GET /me/link-application`　查看本人绑定
- [ ] `POST /me/link-application`　提交申请
- [ ] `DELETE /me/link-application/{linkId}`　撤回本人申请

**实施**　扩展 `IFriendLinkService`，复用 `FriendLinkMapper`、`FriendLinkQuotaMapper` 和图片校验。申请人由博客会话确定，来源为 `APPLICATION`，初始待审。绑定和额度更新在同一事务完成。

**验收**　列表仅展示状态 1，按排序值、ID 升序，不返回申请人内部信息。无绑定时本人查询返回 `null`。提交成功返回 201。已有绑定（含后台绑定）或并发重复申请只允许保留一条，冲突返回 409。不得撤回他人记录。上海自然日最多成功申请 3 次，超限返回 429 和距次日零点的 `Retry-After`。撤回、删除或解绑释放名额，不返还次数，失败和后台绑定不消耗额度。验证跨日重置。

<a id="b09"></a>

## B09　公开歌单与曲目文件

[歌单契约](api/API_MEDIA.md#music) · [文件读取](api/API_MEDIA.md#read) · [曲目服务设计](architecture/media.md#musiccontroller)

- [ ] `GET /blog/music`　公开歌单分页
- [ ] `GET /blog/music/files/{fileId}/content`　曲目音频、封面或歌词

**实施**　扩展 `IMusicService` 与 `IFileReadService`。按已保存的生效曲目值组装 `Track`，与 B03 复用文件读取能力。校验实际文件用途及展示中曲目的有效引用后才允许输出文件流或按配置跳转 CDN。

**验收**　歌单只含启用曲目，按排序值、ID 升序，移除管理字段。覆盖外链、手动覆盖值、解析封面与歌词、同一文件被多首曲目引用、最后一处引用下架。未获授权不能通过 Range 或 302 获取内容。验证整文件、单段、后缀、非法多段、越界和存储异常，回归后台曲库、文件预览与展示图。

<a id="b10"></a>

## B10　RSS 与站点地图

[订阅源契约](api/API_BLOG.md#subscription) · [Feed 服务设计](architecture/blog.md#feedcontroller)

- [ ] `GET /blog/rss.xml`　RSS 2.0
- [ ] `GET /blog/sitemap.xml`　站点地图索引或子图

**实施**　通过 `IFeedService` 复用 B01 的公开查询和站点基址配置，直接输出 XML。不要调用会增加阅读量的详情方法。邮件订阅归 B11。

**验收**　使用 XML 解析器验证响应类型、元素、特殊字符转义和实际前台地址。RSS 只含最近发布的 20 篇公开文章。地图仅收录公开可达地址，单文件超过 50,000 条 URL 或 50 MiB 时返回索引并可按 `page` 读取子图。测试空站、两种分片边界、上下架和转私密，确保无重复、遗漏和阅读量增加。

<a id="b11"></a>

## B11　本人订阅与邮件票据

[订阅契约](api/API_BLOG.md#subscription) · [本人入口](architecture/blog.md#mysubscriptioncontroller) · [票据入口](architecture/blog.md#subscriptioncontroller) · [后台管理](api/API_ADMIN.md#subscriptions)

**第一步，申请与取消**

- [ ] `GET /me/subscription`　查询本人订阅
- [ ] `PUT /me/subscription`　申请或重发确认信
- [ ] `DELETE /me/subscription`　本人退订

**第二步，确认与邮件退订**

- [ ] `GET /blog/subscriptions/confirm`　通过邮件链接确认
- [ ] `POST /blog/subscriptions/confirm`　通过页面提交确认
- [ ] `POST /blog/subscriptions/unsubscribe`　凭票据退订

**实施**　同一批完成签发与兑换。扩展 `ISubscriptionService`，使用 `SubscriptionMapper`、Redis 票据和已有邮件组件。本人申请与退订分别核验 `blog:rss:subscribe`、`blog:rss:unsubscribe`。每人一条，邮箱须与当前账号一致，待验证和有效订阅占用邮箱，退订释放。GET 和 POST 共用确认方法。公开票据入口不依赖会话，避免旧 Cookie 导致预期账号校验。

**验收**

- 无记录返回 `null`。申请保存成功返回 200。提交后发信，`confirmationSent` 反映本次受理结果。投递失败保留待验证记录并允许重发，已激活同地址不重复投递。模拟邮件服务，从测试邮件提取票据走完整流程。
- 确认票据 24 小时单次有效，重发后仅最新申请有效。并发 GET 和 POST 最多激活一次。退订票据 30 天有效，重复退订结果相同。验证过期、错用、换邮再换回、账号停用、后台退订和删除后的旧票据。
- 回归本人及后台换邮、后台激活限制、文章首发通知与 B07 留言回复通知。测试回滚不投递、单个地址投递失败不影响其他收件人。尚未合入 B07 时将联合场景留到最终验收。

<a id="acceptance"></a>

## 统一验收与交接

1. 在仓库根目录运行本批新增测试和相关已有用例。可参考 `HomeApiTest`、`AuthApiTest`、`PersonalCenterApiTest`、`AdminContentApiTest`、`AdminReviewApiTest`、`AdminSiteApiTest`、`AdminFileApiTest`、`AdminStatisticsApiTest`。补真实 HTTP 请求与跨域预检，不能仅检查 Controller 注解。
2. 依照 [README](../README.md) 启动独立、空白、无密码、仅本机访问的 Redis 7+ 测试实例。为当前进程设置 `TEST_REDIS_PORT`，不得使用开发或生产实例。并行测试分配不同端口，结束时仅关闭自己启动的实例。业务表使用 H2，邮件、外部存储使用测试替身。
3. 运行下列命令。首条用于分层和装配检查，第二条做完整回归。核对 Surefire 报告和跳过原因。若独立实例不可用，记录未验证的测试并保留“待验收”状态，不把跳过当作通过。

```powershell
mvn test "-Dtest=LayerStructureTest,InfrastructureTest" "-Dsurefire.failIfNoSpecifiedTests=false"
mvn verify
```

4. 同步所涉 API 分册和[总览](api/API.md)、[架构分册](architecture/README.md)、[包与服务表](architecture/packages.md)、[存储关系](architecture/storage.md)、[离线索引](architecture/index.html)及 README 中受影响的状态说明。只更新本批实际落地内容，保留其他批次的规划说明。
5. 运行 `git diff --check` 与 `git status`，核对新增文件和他人原有修改。只有实现、测试和文档均完成的操作才能勾选。更新[进度表](#progress)并附以下交接信息。

```text
批次 / 负责人 / 状态
完成的操作与尚缺的操作（逐项列方法和路径）
主要文件与可复用的方法、测试数据
测试命令与结果（通过、失败、跳过及原因）
共享配置、数据变更、文档同步情况
待合并事项、遗留风险与下一批前置条件
```

## 最终合并验收

- [ ] 从七份 `docs/api/API_*.md` 的接口表重新提取 `HTTP 方法 + 路径`，与实际 Controller 的类级、方法级映射做双向比对。按本计划基线应为 **175 / 175**，无遗漏或重复。若期间契约变更，单列增删原因并重算分母。
- [ ] 单独验证 `GET /api/health` 和 `/api/ws/online`。回归原有后台 119 项以及登录、个人中心、站点资料、采集等既有入口。合并后使用独立 Redis 重新运行 `mvn verify`。基线为 518 项测试通过、0 跳过，新增用例应实际执行。
- [ ] 联测三条业务流程。发布文章后检查详情、附件、点赞、评论和订阅源，下架后核对各入口可见性。注册后登录、提交友链、审核展示并撤回。订阅确认后触发首发与留言通知，再验证换邮、退订和旧票据失效。
- [ ] 复核文档中“规划”“待接入”“尚未开放”等描述，确认与当前代码一致。列出未验证环境和剩余风险，交付最终覆盖清单。
