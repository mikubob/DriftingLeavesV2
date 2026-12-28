# 工作台、访问统计和在线人数

[总览](API.md) · [工作台](#dashboard) · [报表](#reports) · [访问采集](#views) · [访客和封禁](#visitors) · [在线人数](#online)

<a id="dashboard"></a>

## 工作台与移动提醒

[F03 已接入](../admin-progress.md#f-integration)。两项只读入口均要求 `admin:access`，按请求内的有效授权分别取数。工作台和[后台概览](#reports)共用 UTC 日界与明细范围。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 工作台摘要 | `GET /admin/dashboard` | — | `Dashboard` |
| 待审预览 | `GET /admin/review-queue` | 分页，`kind` 为 `comment` 或 `message` | `scope, canReview, items` |

- `Dashboard` 含 `userId, asOf, statisticsDate, pageViewCount, commentReviewScope, pendingCommentCount, pendingComments, messageReviewScope, pendingMessageCount, pendingMessages`。`asOf` 用全局本地时间，`statisticsDate` 为对应 UTC 日期。浏览量按 UTC 零点至次日零点前的全站明细逐条计数，含匿名和已解绑访问，需后台入口及 `blog:statistics:query` 均为 `ALL`。待审提醒只统计能审核的记录，不受日期限制。每类提醒最多 20 条 `{id,createTime}`，最新在前。提醒需对应查询权和审核权，范围与可审核队列一致。无对应权限的提醒范围、数字和窗口返回 `null`，有权限但无记录返回 `"0"` 和 `[]`。
- 队列只列待审项。`scope` 为 `ALL` 或 `SELF`，`items` 是 `Page<Preview>`，每页默认 20、最多 50 条。评论须能查询，有审核权时取两者范围交集，否则按查询范围只读。留言须有全局查询权，另有全局审核权才可操作。只读时 `canReview=false`，工作台不发该类提醒。
- `Preview` 含 `id, createTime, nickname, avatar, preview, secret`。摘要最多 180 字，私密时 `secret=true, preview=null`，不在预览或桌面通知里发私密原文。点开时用 `id` 请求[对话](API_ADMIN.md#review)，例如 `GET /admin/comments/42/conversation`。首次不传 `page`，一次取得根和目标页，再按需翻页。
- Web 与 Android 共用接口。预览不代替审核授权，实际写入仍按资源校验。账号或范围改变时重新建立提醒基线，退出清空摘要。桌面数字开关按站点和账号保存。

<a id="reports"></a>

## 统计报表

[G03、G04](../admin-progress.md#g-integration) 的五个后台 GET 已开放。网页使用管理站来源与 Cookie，Android 使用 Bearer。`admin:access` 和 `blog:statistics:query` 都要求 `ALL`。`GET /blog/statistics` 仍在规划中。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 博客汇总 | `GET /blog/statistics` | — | `PublicStats` |
| 后台概览 | `GET /admin/statistics/overview` | 区间，`siteCode?` | `Overview` |
| 访问和新增趋势 | `GET /admin/statistics/trends` | 区间，`siteCode?` | `Trend[]` |
| 省份分布 | `GET /admin/statistics/provinces` | 区间，`siteCode?` | `{province,visitorCount}[]` |
| 按区间的文章排行 | `GET /admin/statistics/articles` | 区间，`limit?` | `{articleId,title,slug,pageViewCount}[]` |
| 来源排行 | `GET /admin/statistics/referers` | 区间，`siteCode?, limit?` | `{source,pageViewCount,visitorCount}[]` |

- `PublicStats` 含 `articleCount, categoryCount, tagCount, pageViewCount, todayPageViewCount, visitorCount`，规划只计博客访问和公开内容。
- `Overview` 含 `pageViewCount, visitorCount, newVisitorCount, articleCount, publishedArticleCount, commentCount, messageCount, pendingCommentCount, pendingMessageCount`。区间和站点筛选只影响访问指标。文章总数排除回收站，已发布数另查状态 1。评论与留言含全部保留记录，待审仅状态 0。
- 区间为 `begin, end` 两个 UTC 自然日，含首尾，不传默认今天。结束日早于起始日加 10 年。缺省站点为全部。最多 367 天按日，更长且不足 3 年按月，其余按年。
- `Trend` 每项含 `date, granularity, pageViewCount, visitorCount, newVisitorCount, cumulativeNewVisitorCount`，周期为 `day, month, year`，空期补零。PV 按浏览明细计，UV 按周期内非空访客 ID 去重。新增按首次访问计，累计从选区起算。
- 筛选日期、工作台的 `statisticsDate` 和趋势的 `date` 共用[全局日期格式](../../README.md#时间处理)，默认 `yyyy-MM-dd`。统计日界固定为 UTC 零点。例如 `?begin=2024-02-28&end=2024-03-01&siteCode=blog` 含闰日，共 3 天。两个日期分别默认 UTC 今天，非法日期、倒序和达到十年上限返回 400。`date` 为该周期首日，月和年用当月或当年第一天，首尾周期只统计落在选区内的部分。
- 全站新增按保留访客的 `firstVisitTime`。指定 `blog`、`home` 或 `cv` 时按该站全部保留明细中每位访客的最早时刻计算，清理最早明细可能改变该站的新增日期。概览 UV 在整个选区去重，跨周期回访在各期分别计入 UV。
- 省份按区间内有访问的访客去重，以访客当前省份归类，缺省保留 `null` 组。按人数降序、同数按省份升序。已解绑明细不参与省份统计。
- 文章只按博客明细中仍关联文章的访问排行，回收站保留关联，永久删除后退出排行。来源按已清洗的来源地址分组，直接访问用空字符串。匿名和已解绑记录仍计 PV，访客 ID 为空不计 UV。两项均按 PV 降序，同数分别按文章 ID、来源升序。无数据时三项返回 `[]`。
- 仅文章和来源排行接受 `limit`，默认 10，范围 1～100。文章排行不接受 `siteCode`。传入不适用的这两个条件返回 400。ID 和计数为十进制字符串。

<a id="views"></a>

## 访问采集

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 记录页面浏览 | `POST /analytics/page-views` | `siteCode, fingerprint, pagePath, pageTitle, referer, articleId` | `recorded` |
| 报告网页未知路由 | `POST /security/not-found` | — | `null` |

- 三站 `blog, home, cv` 共用采集，服务端核对站点、来源及路径。`pagePath` 为站内绝对路径，最多 2048 字符，去掉查询串和片段。`pageTitle, referer, articleId` 无值时传 `null`，标题最多 200 字，来源最多 2048 字符。仅博客文章页按路径匹配公开文章，传入的文章 ID 必须一致。主页和简历始终匿名。`fingerprint` 为 16～150 位字母、数字或连字符，只用于统计。IP、UA 和时间由服务端取得。
- 每次页面打开上报一次。同一指纹并发上报时，每条成功的浏览明细关联同一访客。合并后仍查不到访客时返回 `409 CONFLICT`，本次写入回滚，可重试。公开文章详情读取时累计文章阅读量，PV 上报不再增加阅读量。清理浏览明细不扣已计入的文章阅读数。[删除账号](API_SYSTEM.md#users)保留明细及访客关联，只清空用户关联。通过会话校验后账号已删除的在途访问按匿名明细写入。
- G05 仅博客和管理网页在命中未知前端路由时 POST，无请求体。必须提供唯一且合法的 `Origin`，不从 Cookie 读取身份，无需预期账号头。缺来源、主页、简历、移动端标记或 Bearer 返回 403。普通资源缺失的业务 404 不上报、不计数。
- 与服务端未匹配路由共用服务端取得的 IP。首条起 60 秒内第 21 次触发 24 小时自动封禁，本次上报仍返回 200，之后新业务请求（含后台、认证和未知路由）及在线握手返回 403，不延长封禁。预检与应用存活检查不计入。自动封禁不改访客记录。

<a id="visitors"></a>

## 访客、封禁与浏览明细

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 访客列表或详情 | `GET /admin/visitors` | 分页，`id?, country?, province?, city?, isBlocked?` | `Page<Visitor>` |
| 封禁或解封 | `PUT /admin/visitors/block` | `ids, isBlocked, blockedUntil?` | `null` |
| 删除访客 | `DELETE /admin/visitors` | `ids` | `null` |
| 浏览明细 | `GET /admin/page-views` | 分页，`visitorId?, userId?, articleId?, siteCode?, pagePath?, referer?, begin?, end?` | `Page<View>` |
| 删除浏览记录 | `DELETE /admin/page-views` | `ids` | `null` |

- [G01、G02](../admin-progress.md#g-integration) 已接入。两端均需 `admin:access` 和对应 `ALL` 操作权限。读取分别查 `blog:visitor:query` 和 `blog:view:query`，删除查对应 `:delete`。写请求传操作者的 `X-Expected-User-Id`。
- 地域精确筛选，`isBlocked` 按当前有效状态筛选和返回，过期视为 0，封禁地址和截止时刻返回空。详情传 `?id=7`，无匹配时 `records=[]`。列表按最近访问时间和 ID 倒序，`totalViews` 统计仍关联该访客的明细。`Visitor` 含 `visitorId, fingerprint, ipAddress, userAgent, country, province, city, totalViews, isBlocked, blockedUntil, blockedIpAddress, firstVisitTime, lastVisitTime` 和维护时间。
- `isBlocked=1` 查 `block`，须传未来到期时刻或显式 `null` 永久封禁。0 查 `unblock`，解除对应 IP 限制。手动封禁只影响公开站点及其握手，到期自动失效。仍在封禁的访客先解封再删除。
- 永久封禁传 `{"ids":["7"],"isBlocked":1,"blockedUntil":null}`。省略期限、空串、过去或无效时刻返回 400。解封传 `{"ids":["7"],"isBlocked":0}`，不可指定非空期限。首次或过期后封禁固定最近 IP，续封沿用原地址。没有可封地址或状态冲突返回 409。同 IP 仍有其他有效封禁时继续拒绝，手动解封不清 Redis 自动封禁。管理网页和 Android 后台不受手动封禁限制。
- 批量操作接受 1～100 个不同的 ID。删除使用 `?ids=7,12`。任一目标缺失返回 404，删除有效封禁访客返回 409，整批回滚。
- `View` 含 `viewId, visitorId, userId, articleId, siteCode, pagePath, pageTitle, referer, ipAddress, userAgent, viewTime`。明细按访问时间和 ID 倒序，路径与来源按字面包含匹配。时间使用[本地格式](API.md#forms)，含起点、不含结束时刻，两个时刻同时提供时终点须晚于起点。删除访客将明细访客关联置空，PV 不变，UV 可能减少。

<a id="online"></a>

## 三站实时在线

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 申请一次性入场票据 | `POST /analytics/online-tickets` | `siteCode, fingerprint, pagePath, browserId?` | `ticket, expiresIn` |

三站共用此入口。简历站传 `siteCode="cv"`，始终以匿名访客身份入场。`ticket` 当前为 UUID 字符串，客户端原样传给 `join`，无需按固定长度解析。`expiresIn` 的单位为秒。

1. 同站建立 `WebSocket /api/ws/online`，核对来源。30 秒内使用单次票据，连接后 5 秒内发送 `{"type":"join","ticket":"<ticket>"}`，URL 不带凭据。
2. 服务端立即及人数变化时推送 `type=online.count`，`data` 含 `onlineCount, userCount, guestCount, serverTime`。`serverTime` 使用[统一时间格式](API.md#forms)。总数等于登录人数加访客人数。客户端每 25 秒发送 `{"type":"ping"}`，服务端回复 `pong`，连续 75 秒无心跳断开。断线或换号重新申请票据。
3. 同账号跨站只算一次。访客优先用三站共享的 32 位小写十六进制 `browserId` 去重，缺省按站点、来源和 `fingerprint` 去重。同浏览器登录覆盖匿名，退出后仍在线的访客恢复计数。管理站不参与，心跳不记 PV。
