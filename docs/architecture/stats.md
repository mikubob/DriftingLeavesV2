# 工作台与统计 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

16 个 HTTP 操作和 1 个 WebSocket 入口。

[移动提醒和待审预览](#admindashboardcontroller) · [博客计数](#statisticscontroller) · [报表](#adminstatisticscontroller) · [浏览采集与未知路由](#analyticscontroller) · [访客及封禁](#adminvisitorcontroller) · [浏览记录](#adminpageviewcontroller) · [短时票据](#onlinecontroller) · [实时连接](#onlinewebsockethandler)

## 采集、报表、提醒与在线

```mermaid
flowchart TD
    C["AnalyticsController.track"] --> T["IAnalyticsService<br/>来源、站点、路径"]
    T --> V["AnalyticsServiceImpl.track<br/>同一事务更新访客并写入浏览记录"]
    V --> UM["UserMapper.lockHistoryUser<br/>锁定登录账号，已删除则按匿名写入"]
    V --> VM["VisitorMapper<br/>指纹和访问时间"]
    V --> PM["PageViewMapper<br/>保存浏览明细"]
    V --> AM["ArticleMapper<br/>核对公开文章"]
    A["AdminStatisticsController"] --> S["IStatisticsService"]
    S --> M["StatisticsMapper<br/>报表聚合"]
    B["AdminDashboardController"] --> D["IDashboardService"]
    D --> M
    D --> Q["CommentMapper / MessageMapper<br/>只取授权范围内的预览"]
    R["未知路由报告或手动封禁"] --> BS["IBlockService"]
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
- `StatisticsMapper` 统一处理报表投影。`IAnalyticsService` 按页面记 PV，不增加文章阅读量。`IOnlineService` 管理在线身份，不写浏览记录。`AccessBlockInterceptor` 为公开接口设置 `no-store`，预检以外的请求与 WebSocket 握手共用 `IBlockService.check`。`SiteOriginResolver` 校验站点和页面路径。`NotFoundInterceptor` 只统计静态资源处理器返回的 404，业务 404 不计入。`IOnlineService` 定义共享的连接身份、人数统计和心跳超时，Redis 中的票据内容由 `OnlineServiceImpl` 管理。
- **验证**　同账号多站只计一次。重新连接使用新票据。只读用户看不到审核动作。访客删除保留 PV。越权站点无法上报。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="admindashboardcontroller"></a>

### 移动提醒和待审预览

`com.xuan.controller.admin.AdminDashboardController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#dashboard)

服务　`service.stats.IDashboardService`　模型　`vo.stats`、`dto.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/dashboard`<br>工作台摘要 | `summary`<br>— | `IDashboardService.summary`<br>Comment · Message · Statistics | `DashboardVO` | 逐项按权限裁剪 |
| `GET /admin/review-queue`<br>待审预览 | `queue`<br>`ReviewQueueQueryDTO` | `IDashboardService.queue`<br>Comment · Message | `ReviewQueueVO` | 队列查询范围与审核范围分别计算 |

<a id="statisticscontroller"></a>

### 博客计数

`com.xuan.controller.blog.StatisticsController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#reports)

服务　`service.stats.IStatisticsService`　模型　`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/statistics`<br>博客汇总 | `summary`<br>— | `IStatisticsService.publicSummary`<br>Statistics | `PublicStatsVO` | 仅博客与公开内容 |

<a id="adminstatisticscontroller"></a>

### 报表

`com.xuan.controller.admin.AdminStatisticsController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#reports)

服务　`service.stats.IStatisticsService`　模型　`dto.stats`、`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/statistics/overview`<br>后台概览 | `overview`<br>`StatsQueryDTO` | `IStatisticsService.overview`<br>Statistics | `OverviewVO` | blog:statistics:query ALL |
| `GET /admin/statistics/trends`<br>访问和新增趋势 | `trends`<br>`StatsQueryDTO` | `IStatisticsService.trends`<br>Statistics | `TrendVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/provinces`<br>省份分布 | `provinces`<br>`StatsQueryDTO` | `IStatisticsService.provinces`<br>Statistics | `ProvinceVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/articles`<br>按区间的文章排行 | `articles`<br>`ArticleRankingQueryDTO` | `IStatisticsService.articles`<br>Statistics | `ArticleMetricVO[]` | blog:statistics:query ALL |
| `GET /admin/statistics/referers`<br>来源排行 | `referers`<br>`RefererRankingQueryDTO` | `IStatisticsService.referers`<br>Statistics | `RefererMetricVO[]` | blog:statistics:query ALL |

<a id="analyticscontroller"></a>

### 浏览采集与未知路由

`com.xuan.controller.analytics.AnalyticsController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#views)

服务　`service.stats.IAnalyticsService`、`service.stats.IBlockService`　模型　`dto.stats`、`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `POST /analytics/page-views`<br>记录页面浏览 | `track`<br>`PageViewCreateDTO` | `IAnalyticsService.track`<br>PageView · Visitor · Article · User | `TrackingVO` | 站点、来源和路径一致 |
| `POST /security/not-found`<br>报告网页未知路由 | `notFound`<br>— | `IBlockService.notFound`<br>Redis | `Void` | 博客或管理网页，核对来源 |

<a id="adminvisitorcontroller"></a>

### 访客及封禁

`com.xuan.controller.admin.AdminVisitorController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#visitors)

服务　`service.stats.IVisitorService`、`service.stats.IBlockService`　模型　`dto.stats`、`vo.stats`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/visitors`<br>访客列表或详情 | `list`<br>`VisitorQueryDTO` | `IVisitorService.list`<br>Visitor | `Page<VisitorVO>` | blog:visitor:query ALL |
| `PUT /admin/visitors/block`<br>封禁或解封 | `block`<br>`VisitorBlockDTO` | `IBlockService.setBlocked`<br>Visitor · Redis | `Void` | blog:visitor:block 或 unblock ALL |
| `DELETE /admin/visitors`<br>删除访客 | `delete`<br>`BatchIdsDTO` | `IVisitorService.delete`<br>Visitor · PageView | `Void` | blog:visitor:delete ALL，先解封 |

<a id="adminpageviewcontroller"></a>

### 浏览记录

`com.xuan.controller.admin.AdminPageViewController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#visitors)

服务　`service.stats.IPageViewService`　模型　`dto.stats`、`vo.stats`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/page-views`<br>浏览明细 | `list`<br>`PageViewQueryDTO` | `IPageViewService.list`<br>PageView | `Page<ViewVO>` | blog:view:query ALL |
| `DELETE /admin/page-views`<br>删除浏览记录 | `delete`<br>`BatchIdsDTO` | `IPageViewService.delete`<br>PageView | `Void` | blog:view:delete ALL |

<a id="onlinecontroller"></a>

### 短时票据

`com.xuan.controller.analytics.OnlineController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#online)

服务　`service.stats.IOnlineService`　模型　`dto.stats`、`vo.stats`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `POST /analytics/online-tickets`<br>申请一次性入场票据 | `ticket`<br>`OnlineTicketDTO` | `IOnlineService.ticket`<br>Redis | `OnlineTicketVO` | 仅三站，校验来源 |

<a id="onlinewebsockethandler"></a>

### 实时连接

握手校验 `com.xuan.interceptor.OnlineHandshakeInterceptor` · 消息处理 `com.xuan.handler.OnlineWebSocketHandler` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_STATS.md#online)

服务　`service.stats.IOnlineService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `WS /ws/online`<br>加入、保活和断开 | `handleTextMessage`<br>`join / ping` | `IOnlineService.join / ping / leave / counts`<br>Redis | `online.count / pong` | 连接来源、票据与身份匹配 |
