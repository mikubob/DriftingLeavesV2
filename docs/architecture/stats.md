# 工作台与统计 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_STATS.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

16 个 HTTP 操作和 1 个 WebSocket 入口。[F03](../admin-progress.md#f-integration) 已接入工作台和待审预览，沿用访问采集和在线连接。[G01～G05](../admin-progress.md#g-integration) 已接入 10 个后台操作和 1 个共享操作。仅博客汇总尚未开放。

[移动提醒和待审预览](#admindashboardcontroller) · [博客计数](#statisticscontroller) · [报表](#adminstatisticscontroller) · [浏览采集与未知路由](#analyticscontroller) · [访客及封禁](#adminvisitorcontroller) · [浏览记录](#adminpageviewcontroller) · [短时票据](#onlinecontroller) · [实时连接](#onlinewebsockethandler)

## 采集、报表、提醒与在线

```mermaid
flowchart TD
    C["AnalyticsController.recordPageView"] --> T["IAnalyticsService<br/>来源、站点、路径"]
    T --> V["AnalyticsServiceImpl.recordPageView<br/>同一事务更新访客并写入浏览记录"]
    V --> UM["UserMapper.findHistoryUserId<br/>核对账号，查不到则按匿名写入"]
    V --> VM["VisitorMapper<br/>指纹和访问时间"]
    V --> PM["PageViewMapper<br/>保存浏览明细与统计当日浏览量"]
    V --> AM["ArticleMapper<br/>核对公开文章"]
    A["AdminStatisticsController"] --> S["IStatisticsService"]
    S --> M["StatisticsMapper<br/>报表聚合"]
    B["AdminDashboardController"] --> D["IDashboardService"]
    D -->|UTC 当日全站 PV| PM
    D --> CAL["StatisticsCalendar<br/>换算 UTC 日界"]
    S --> CAL
    CAL --> B1["StatsRange<br/>含起点，不含终点"]
    B1 --> M
    V1["AdminVisitorController"] --> VS["IVisitorService"]
    VS -->|按状态删除| VM
    VS -->|同事务解绑| PM
    V1 -->|按目标状态鉴权| BS["IBlockService"]
    P1["AdminPageViewController"] --> PS["IPageViewService"]
    PS -->|分页和整批删除| PM
    D --> Q["CommentMapper / MessageMapper<br/>只取授权范围内的预览"]
    R["AnalyticsController.reportMissingPath"] --> BS
    N["NotFoundInterceptor<br/>自动封禁和未匹配路由计数"] --> BS
    BS -->|按 IP 计数及自动封禁| L["Redis · not-found.lua"]
    BS --> VM
```

```mermaid
sequenceDiagram
    participant W as 三站客户端
    participant C as OnlineController
    participant H as OnlineHandshakeInterceptor
    participant X as OnlineWebSocketHandler
    participant S as IOnlineService
    W->>C: POST /analytics/online-tickets
    C->>S: 校验站点并签发 30 秒票据
    C-->>W: 200 ticket
    W->>H: /api/ws/online
    H->>X: 来源及封禁检查通过
    W->>X: 连接后 5 秒内 join
    X->>S: 消费票据并按账号或浏览器去重
    S-->>X: 在线人数快照
    X-->>W: online.count
    W->>X: 每 25 秒 ping
    X-->>W: pong
    X->>S: 关闭或 75 秒无心跳时移除连接
```

- `IDashboardService` 只查汇总和预览，缺权限的提醒返回空值。查询与审核范围分开判断，提交审核时调用[写作与审核](admin.md)中的服务。私密通知不含原文。
- 工作台用 `PageViewMapper.selectCount` 统计当日浏览量。概览和趋势等报表在 `StatisticsMapper.xml` 中共用 `viewRange`。[StatisticsCalendar](../../DriftingLeaves-server/src/main/java/com/xuan/time/stats/StatisticsCalendar.java) 根据应用时钟把首日和末日次日的 UTC 零点分别换算到数据库时区。`StatsRange` 只保存选区、查询边界和站点编码。报表日期共用全局格式，趋势按周期左联浏览与首次访问，空期也返回一行。全站新增读访客首次访问，单站新增按该站历史最早明细。报表直接读库。
- `IAnalyticsService` 按页面记 PV，不增加文章阅读量。`IOnlineService` 管理在线身份，不写浏览记录。`AccessBlockInterceptor` 为公开接口设置 `no-store`，预检以外的请求与 WebSocket 握手共用 `IBlockService.checkBlockedAddress`。`SiteOriginResolver` 校验站点和页面路径。`NotFoundInterceptor` 在业务请求前检查自动封禁，只统计静态资源处理器返回的 404，业务 404 不计入。握手独立检查两种限制。博客和管理网页上报复用 `resolveSession` 核对来源，跳过会话读取。博客另查手动封禁。`model.stats.OnlineConnection` 保存连接身份，`OnlineCounts` 保存去重结果。WebSocket 和 Redis 共用 `OnlineConstants.HEARTBEAT_TIMEOUT`，票据内容由 `OnlineServiceImpl` 管理。
- **验证**　同账号多站只计一次。重新连接使用新票据。只读用户看不到审核动作。访客删除保留 PV。越权站点无法上报。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="admindashboardcontroller"></a>

### 移动提醒和待审预览

`com.xuan.controller.admin.AdminDashboardController` · [接口字段](../api/API_STATS.md#dashboard)

服务　`service.stats.IDashboardService`　模型　`vo.stats`、`dto.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/dashboard`<br>工作台摘要 | `getDashboard`<br>— | `IDashboardService.getDashboard`<br>Comment · Message · PageView | `DashboardVO` | 逐项按权限裁剪 |
| `GET /admin/review-queue`<br>待审预览 | `pageReviewQueue`<br>`ReviewQueueQueryDTO` | `IDashboardService.pageReviewQueue`<br>Comment · Message | `ReviewQueueVO` | 队列查询范围与审核范围分别计算 |

<a id="statisticscontroller"></a>

### 博客计数（规划）

`com.xuan.controller.blog.StatisticsController` · [接口字段](../api/API_STATS.md#reports)

服务　`service.stats.IStatisticsService`　模型　`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/statistics`<br>博客汇总 | `summary`<br>— | `IStatisticsService.publicSummary`<br>Statistics | `PublicStatsVO` | 仅博客与公开内容 |

<a id="adminstatisticscontroller"></a>

### 报表

`com.xuan.controller.admin.AdminStatisticsController` · [接口字段](../api/API_STATS.md#reports)

服务　`service.stats.IStatisticsService`　模型　`dto.stats`、`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/statistics/overview`<br>后台概览 | `getOverview`<br>`StatsQueryDTO` | `IStatisticsService.getOverview`<br>Statistics | `OverviewVO` | blog:statistics:query ALL |
| `GET /admin/statistics/trends`<br>访问和新增趋势 | `listTrends`<br>`StatsQueryDTO` | `IStatisticsService.listTrends`<br>Statistics | `TrendVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/provinces`<br>省份分布 | `listProvinces`<br>`StatsQueryDTO` | `IStatisticsService.listProvinces`<br>Statistics | `ProvinceVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/articles`<br>按区间的文章排行 | `rankArticles`<br>`ArticleRankingQueryDTO` | `IStatisticsService.rankArticles`<br>Statistics | `ArticleMetricVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/referers`<br>来源排行 | `rankReferers`<br>`RefererRankingQueryDTO` | `IStatisticsService.rankReferers`<br>Statistics | `RefererMetricVO[]` | blog:statistics:query ALL |

<a id="analyticscontroller"></a>

### 浏览采集与未知路由

`com.xuan.controller.analytics.AnalyticsController` · [接口字段](../api/API_STATS.md#views)

服务　`service.stats.IAnalyticsService`、`service.stats.IBlockService`　模型　`dto.stats`、`vo.stats`

`recordPageView` 使用读已提交。即使同一指纹在查询账号或文章后才由另一请求写入，合并没有改变字段时也能回读访客 ID。回读失败返回 409，访客变更和明细一起回滚。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `POST /analytics/page-views`<br>记录页面浏览 | `recordPageView`<br>`PageViewCreateDTO` | `IAnalyticsService.recordPageView`<br>PageView · Visitor · Article · User | `TrackingVO` | 站点、来源和路径一致 |
| `POST /security/not-found`<br>报告网页未知路由 | `reportMissingPath`<br>— | `IBlockService.reportMissingPath`<br>Visitor · Redis | `Void` | 博客或管理网页，核对来源 |

<a id="adminvisitorcontroller"></a>

### 访客及封禁

`com.xuan.controller.admin.AdminVisitorController` · [接口字段](../api/API_STATS.md#visitors)

服务　`service.stats.IVisitorService`、`service.stats.IBlockService`　模型　`dto.stats`、`vo.stats`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/visitors`<br>访客列表或详情 | `pageVisitors`<br>`VisitorQueryDTO` | `IVisitorService.pageVisitors`<br>Visitor | `Page<VisitorVO>` | blog:visitor:query ALL |
| `PUT /admin/visitors/block`<br>封禁或解封 | `batchBlockVisitors`<br>`VisitorBlockDTO` | `IBlockService.batchBlockVisitors`<br>Visitor | `Void` | blog:visitor:block 或 unblock ALL |
| `DELETE /admin/visitors`<br>删除访客 | `batchDeleteVisitors`<br>查询串 `ids` | `IVisitorService.batchDeleteVisitors`<br>Visitor · PageView | `Void` | blog:visitor:delete ALL，先解封 |

<a id="adminpageviewcontroller"></a>

### 浏览记录

`com.xuan.controller.admin.AdminPageViewController` · [接口字段](../api/API_STATS.md#visitors)

服务　`service.stats.IPageViewService`　模型　`dto.stats`、`vo.stats`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/page-views`<br>浏览明细 | `pageViews`<br>`PageViewQueryDTO` | `IPageViewService.pageViews`<br>PageView | `Page<ViewVO>` | blog:view:query ALL |
| `DELETE /admin/page-views`<br>删除浏览记录 | `batchDeletePageViews`<br>查询串 `ids` | `IPageViewService.batchDeletePageViews`<br>PageView | `Void` | blog:view:delete ALL |

<a id="onlinecontroller"></a>

### 短时票据

`com.xuan.controller.analytics.OnlineController` · [接口字段](../api/API_STATS.md#online)

服务　`service.stats.IOnlineService`　模型　`dto.stats`、`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `POST /analytics/online-tickets`<br>申请一次性入场票据 | `issueOnlineTicket`<br>`OnlineTicketDTO` | `IOnlineService.issueOnlineTicket`<br>Redis | `OnlineTicketVO` | 仅三站，校验来源 |

<a id="onlinewebsockethandler"></a>

### 实时连接

握手校验 `com.xuan.interceptor.OnlineHandshakeInterceptor` · 消息处理 `com.xuan.handler.OnlineWebSocketHandler` · [接口字段](../api/API_STATS.md#online)

服务　`service.stats.IOnlineService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `WS /ws/online`<br>加入、保活和断开 | `handleTextMessage`<br>`join / ping` | `IOnlineService.join / ping / leave / counts`<br>Redis | `online.count / pong` | 连接来源、票据与身份匹配 |
