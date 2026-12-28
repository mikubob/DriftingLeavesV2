# 工作台、访问统计和在线人数

[总览](API.md) · [工作台](#dashboard) · [报表](#reports) · [访问采集](#views) · [访客和封禁](#visitors) · [在线人数](#online)

<a id="dashboard"></a>

## 工作台与移动提醒

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 工作台摘要 | `GET /admin/dashboard` | — | `Dashboard` |
| 待审预览 | `GET /admin/review-queue` | 分页，`kind` 为 `comment` 或 `message` | `scope, canReview, items` |

- `Dashboard` 含 `userId, asOf, statisticsDate, pageViewCount, commentReviewScope, pendingCommentCount, pendingComments, messageReviewScope, pendingMessageCount, pendingMessages`。浏览量取 UTC 当日全站数据，需统计查询的 `ALL` 范围。待审提醒只统计能审核的记录，不受日期限制。每类提醒最多 20 条 `{id,createTime}`，最新在前。无对应权限的数字和窗口返回 `null`，有权限但无记录返回 `"0"` 和 `[]`。
- 队列只列待审项。`scope` 为 `ALL` 或 `SELF`，`items` 是 `Page<Preview>`，每页默认 20、最多 50 条。评论须能查询，有审核权时取两者范围交集，否则按查询范围只读。留言须有全局查询权，另有全局审核权才可操作。只读时 `canReview=false`，工作台不发该类提醒。
- `Preview` 含 `id, createTime, nickname, avatar, preview, secret`。摘要最多 180 字，私密时 `secret=true, preview=null`，不在预览或桌面通知里发私密原文。点开时用 `id` 请求[对话](API_ADMIN.md#review)，例如 `GET /admin/comments/42/conversation`。首次不传 `page`，一次取得根和目标页，再按需翻页。
- Web 与 Android 共用接口。预览不代替审核授权，实际写入仍按资源校验。账号或范围改变时重新建立提醒基线，退出清空摘要。桌面数字开关按站点和账号保存。

<a id="reports"></a>

## 统计报表

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 博客汇总 | `GET /blog/statistics` | — | `PublicStats` |
| 后台概览 | `GET /admin/statistics/overview` | 区间，`siteCode?` | `Overview` |
| 访问和新增趋势 | `GET /admin/statistics/trends` | 区间，`siteCode?` | `Trend[]` |
| 省份分布 | `GET /admin/statistics/provinces` | 区间，`siteCode?` | `{province,visitorCount}[]` |
| 按区间的文章排行 | `GET /admin/statistics/articles` | 区间，`limit?` | `{articleId,title,slug,pageViewCount}[]` |
| 来源排行 | `GET /admin/statistics/referers` | 区间，`siteCode?, limit?` | `{source,pageViewCount,visitorCount}[]` |

- `PublicStats` 含 `articleCount, categoryCount, tagCount, pageViewCount, todayPageViewCount, visitorCount`，只计博客访问和公开内容。后台报表需 `blog:statistics:query` 的 `ALL` 范围。
- `Overview` 含 `pageViewCount, visitorCount, newVisitorCount, articleCount, publishedArticleCount, commentCount, messageCount, pendingCommentCount, pendingMessageCount`。区间和站点筛选只影响访问指标。`limit` 默认 10，范围 1～100。
- 区间为 `begin, end` 两个 UTC 自然日，含首尾，不传默认今天。结束日早于起始日加 10 年。缺省站点为全部。最多 367 天按日，更长且不足 3 年按月，其余按年。
- `Trend` 每项含 `date, granularity, pageViewCount, visitorCount, newVisitorCount, cumulativeNewVisitorCount`，周期为 `day, month, year`，空期补零。PV 按浏览明细计，UV 按周期内非空访客 ID 去重。新增按首次访问计，累计从选区起算。

<a id="views"></a>

## 访问采集

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 记录页面浏览 | `POST /analytics/page-views` | `siteCode, fingerprint, pagePath, pageTitle, referer, articleId` | `recorded` |
| 报告网页未知路由 | `POST /security/not-found` | — | `null` |

- 三站 `blog, home, cv` 共用采集，服务端核对站点、来源及路径。`pagePath` 为站内绝对路径，最多 2048 字符，去掉查询串和片段。`pageTitle, referer, articleId` 无值时传 `null`，标题最多 200 字，来源最多 2048 字符。仅博客文章页按路径匹配公开文章，传入的文章 ID 必须一致。主页和简历始终匿名。`fingerprint` 为 16～150 位字母、数字或连字符，只用于统计。IP、UA 和时间由服务端取得。
- 每次页面打开上报一次。同一指纹并发上报时，每条成功的浏览明细关联同一访客。合并后仍查不到访客时返回 `409 CONFLICT`，本次写入回滚，可重试。公开文章详情读取时累计文章阅读量，PV 上报不再增加阅读量。清理浏览明细不扣已计入的文章阅读数。[删除账号](API_SYSTEM.md#users)保留明细及访客关联，只清空用户关联。通过会话校验后账号已删除的在途访问按匿名明细写入。
- 仅博客和管理网页在命中未知前端路由时上报，核对来源。与服务端未知路由共用 IP 计数，不把正常的资源不存在当成扫描。60 秒内第 21 次触发 24 小时自动封禁；不延长已有封禁。封禁期间拒绝新请求和握手。

<a id="visitors"></a>

## 访客、封禁与浏览明细

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 访客列表或详情 | `GET /admin/visitors` | 分页，`id?, country?, province?, city?, isBlocked?` | `Page<Visitor>` |
| 封禁或解封 | `PUT /admin/visitors/block` | `ids, isBlocked, blockedUntil?` | `null` |
| 删除访客 | `DELETE /admin/visitors` | `ids` | `null` |
| 浏览明细 | `GET /admin/page-views` | 分页，`visitorId?, userId?, articleId?, siteCode?, pagePath?, referer?, begin?, end?` | `Page<View>` |
| 删除浏览记录 | `DELETE /admin/page-views` | `ids` | `null` |

- `blog:visitor` 和 `blog:view` 要求对应 `ALL` 权限。`Visitor` 含 `visitorId, fingerprint, ipAddress, userAgent, country, province, city, totalViews, isBlocked, blockedUntil, blockedIpAddress, firstVisitTime, lastVisitTime` 和维护时间。
- `isBlocked=1` 查 `block`，须传未来到期时刻或显式 `null` 永久封禁。0 查 `unblock`，解除对应 IP 限制。手动封禁只影响公开站点及其握手，到期自动失效。仍在封禁的访客先解封再删除。
- `View` 含 `viewId, visitorId, userId, articleId, siteCode, pagePath, pageTitle, referer, ipAddress, userAgent, viewTime`。明细时间筛选含起点、不含结束时刻。删除访客将明细访客关联置空，PV 不变，UV 可能减少。

<a id="online"></a>

## 三站实时在线

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 申请一次性入场票据 | `POST /analytics/online-tickets` | `siteCode, fingerprint, pagePath, browserId?` | `ticket, expiresIn` |

三站共用此入口。简历站传 `siteCode="cv"`，始终以匿名访客身份入场。`ticket` 当前为 UUID 字符串，客户端原样传给 `join`，无需按固定长度解析。`expiresIn` 的单位为秒。

1. 同站建立 `WebSocket /api/ws/online`，核对来源。30 秒内使用单次票据，连接后 5 秒内发送 `{"type":"join","ticket":"<ticket>"}`，URL 不带凭据。
2. 服务端立即及人数变化时推送 `type=online.count`，`data` 含 `onlineCount, userCount, guestCount, serverTime`。`serverTime` 使用[统一时间格式](API.md#forms)。总数等于登录人数加访客人数。客户端每 25 秒发送 `{"type":"ping"}`，服务端回复 `pong`，连续 75 秒无心跳断开。断线或换号重新申请票据。
3. 同账号跨站只算一次。访客优先用三站共享的 32 位小写十六进制 `browserId` 去重，缺省按站点、来源和 `fingerprint` 去重。同浏览器登录覆盖匿名，退出后仍在线的访客恢复计数。管理站不参与，心跳不记 PV。
