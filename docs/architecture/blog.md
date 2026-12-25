# 博客与互动 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

25 个 HTTP 操作。

[文章、作者与导航](#articlecontroller) · [当前账号的点赞](#articlelikecontroller) · [文章评论](#commentcontroller) · [留言板及私密回复](#messagecontroller) · [个人发言和删除](#mydiscussioncontroller) · [订阅源和地图](#feedcontroller) · [本人订阅](#mysubscriptioncontroller) · [邮件票据](#subscriptioncontroller)

## 阅读、互动与统计分开

```mermaid
flowchart TD
    A["ArticleController.detail"] --> B["ArticleReadService<br/>详情和阅读量"]
    L["ArticleLikeController"] --> K["ArticleLikeService<br/>查询或设置目标状态"]
    F["FeedController"] --> G["FeedService<br/>RSS 和地图"]
    B --> V["ArticleVisibility"]
    K --> V
    G --> V
    V --> M["ArticleMapper<br/>公开条件"]
    K --> LM["ArticleLikeMapper"]
    T["AnalyticsController.track"] --> P["AnalyticsService<br/>单独记 PV"]
    P --> V
    P --> Q["PageViewMapper"]
```

```mermaid
flowchart TD
    N{"发言类型"} -->|文章| C["CommentService<br/>公开文章、allowComment"]
    N -->|留言| M["MessageService<br/>悄悄话、通知选择"]
    C --> T["DiscussionTree<br/>定位根、检查祖先、收集后代"]
    M --> T
    T --> V{"对当前人可见"}
    V -->|否| X["只过滤或拒绝，隐藏摘要与计数"]
    V -->|是| D["公开 VO 或本人 VO"]
    M -.回复审核通过后.-> E["NotificationService<br/>只通知直接父留言作者"]
```

- `ArticleReadService` 使用批量查询回填分类、标签。`ArticleLikeService` 用文章和用户的联合键保证重试幂等。换号只查 `state`，不重复请求详情。
- `DiscussionTree` 的结果不绕过发言模块的权限。根列表和后代页分别排序。`parentId` 保留直接回复对象。`MyDiscussionController` 只路由到评论或留言，删除前核对本人和整个分支。
- 订阅请求在保存后发送确认信，`SubscriptionResultVO.confirmationSent` 只反映本次投递受理结果。`FeedService` 不负责发信。GET、POST 确认共用 `SubscriptionService.confirm`。
- **验证**　换号不增加阅读量。点赞重试无重复记录。驳回祖先后公开回复数和摘要同步变化。私密多层回复不泄露，换邮后旧链接不能激活。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="articlecontroller"></a>

### 文章、作者与导航

`com.xuan.controller.blog.ArticleController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#articles)

服务　`service.article.ArticleReadService`　模型　`dto.article`、`vo.article`、`dto.page`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles`<br>首页与检索 | `list`<br>`ArticleQueryDTO` | `ArticleReadService.list`<br>Article | `Page<ArticleVO>` | 仅公开文章 |
| `GET /blog/articles/{slug}`<br>阅读文章 | `detail`<br>`slug` | `ArticleReadService.detail`<br>Article | `PublicDetailVO` | 只在此处累计阅读量 |
| `GET /blog/navigation`<br>分类和标签导航 | `navigation`<br>— | `ArticleReadService.navigation`<br>Category · Tag | `NavigationVO` | 公开分类、标签与文章数 |
| `GET /blog/archives`<br>月份归档 | `archives`<br>`PageQueryDTO` | `ArticleReadService.archives`<br>Article | `Page<ArchiveVO>` | 按首次发布时间归档 |
| `GET /blog/authors`<br>作者列表或个人页 | `authors`<br>`AuthorQueryDTO` | `ArticleReadService.authors`<br>Article | `Page<AuthorVO>` | 有公开文章的作者 |
| `GET /blog/article-rankings`<br>热门榜 | `rankings`<br>`RankingQueryDTO` | `ArticleReadService.rankings`<br>Article | `HotArticleVO[]` | 月份与排序指标 |

<a id="articlelikecontroller"></a>

### 当前账号的点赞

`com.xuan.controller.blog.ArticleLikeController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#likes)

服务　`service.article.ArticleLikeService`　模型　`vo.article`、`dto.article`、`dto.page`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/like`<br>查询本人点赞状态 | `state`<br>— | `ArticleLikeService.state`<br>ArticleLike · Article | `LikeStateVO` | 博客登录 |
| `PUT /blog/articles/{articleId}/like`<br>设置本人点赞 | `set`<br>`LikeDTO` | `ArticleLikeService.set`<br>ArticleLike · Article | `LikeStateVO` | blog:article:like |
| `GET /me/likes`<br>我的点赞 | `mine`<br>`PageQueryDTO` | `ArticleLikeService.mine`<br>ArticleLike · Article | `Page<LikedArticleVO>` | 博客登录，仅公开文章 |

<a id="commentcontroller"></a>

### 文章评论

`com.xuan.controller.blog.CommentController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#discussion)

服务　`service.discussion.CommentService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/comments`<br>看文章评论 | `list`<br>`DiscussionQueryDTO` | `CommentService.list`<br>Comment · Article | `Page<CommentVO>` | 可选博客身份，校验文章可见 |
| `POST /blog/articles/{articleId}/comments`<br>评论或回复 | `create`<br>`CommentCreateDTO` | `CommentService.create`<br>Comment · Article · Config | `OwnCommentVO` | blog:comment:create，验题与文章开关 |

<a id="messagecontroller"></a>

### 留言板及私密回复

`com.xuan.controller.blog.MessageController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#discussion)

服务　`service.discussion.MessageService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/messages`<br>看留言板 | `list`<br>`DiscussionQueryDTO` | `MessageService.list`<br>Message | `Page<MessageVO>` | 可选博客身份，校验私密父链 |
| `POST /blog/messages`<br>留言或回复 | `create`<br>`MessageCreateDTO` | `MessageService.create`<br>Message · Config | `OwnMessageVO` | blog:message:create，验题与留言开关 |

<a id="mydiscussioncontroller"></a>

### 个人发言和删除

`com.xuan.controller.me.MyDiscussionController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#mine)

服务　`service.discussion.CommentService`、`service.discussion.MessageService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/comments`<br>我的评论 | `comments`<br>`MyCommentQueryDTO` | `CommentService.mine`<br>Comment · Article | `Page<OwnCommentVO>` | 仅本人 |
| `DELETE /me/comments/{commentId}`<br>删除本人评论分支 | `deleteComment`<br>— | `CommentService.deleteOwn`<br>Comment · Article | `Void` | blog:comment:deleteOwn，本人分支 |
| `GET /me/messages`<br>我的留言 | `messages`<br>`MyMessageQueryDTO` | `MessageService.mine`<br>Message | `Page<OwnMessageVO>` | 仅本人 |
| `DELETE /me/messages/{messageId}`<br>删除本人留言分支 | `deleteMessage`<br>— | `MessageService.deleteOwn`<br>Message | `Void` | blog:message:deleteOwn，本人分支 |

<a id="feedcontroller"></a>

### 订阅源和地图

`com.xuan.controller.blog.FeedController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#subscription)

服务　`service.subscription.FeedService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/rss.xml`<br>RSS 2.0 | `rss`<br>— | `FeedService.rss`<br>Article · Config | `XML` | 公开文章 |
| `GET /blog/sitemap.xml`<br>地图或子图 | `sitemap`<br>`page` | `FeedService.sitemap`<br>Article · Category · Tag | `XML` | 仅公开可达地址 |

<a id="mysubscriptioncontroller"></a>

### 本人订阅

`com.xuan.controller.me.MySubscriptionController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#subscription)

服务　`service.subscription.SubscriptionService`　模型　`vo.subscription`、`dto.subscription`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/subscription`<br>当前订阅 | `current`<br>— | `SubscriptionService.current`<br>Subscription | `SubscriptionVO` | 本人，可空 |
| `PUT /me/subscription`<br>申请或重发确认信 | `request`<br>`SubscriptionRequestDTO` | `SubscriptionService.request`<br>Subscription · User | `SubscriptionResultVO` | blog:rss:subscribe |
| `DELETE /me/subscription`<br>本人退订 | `cancel`<br>— | `SubscriptionService.cancel`<br>Subscription | `Void` | blog:rss:unsubscribe |

<a id="subscriptioncontroller"></a>

### 邮件票据

`com.xuan.controller.blog.SubscriptionController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_BLOG.md#subscription)

服务　`service.subscription.SubscriptionService`　模型　`vo.subscription`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/subscriptions/confirm`<br>打开邮件确认链接 | `confirmLink`<br>`ticket` | `SubscriptionService.confirm`<br>Subscription · User | `SubscriptionVO` | 有效确认票据 |
| `POST /blog/subscriptions/confirm`<br>页面提交确认 | `confirm`<br>`TicketDTO` | `SubscriptionService.confirm`<br>Subscription · User | `SubscriptionVO` | 与 GET 共用确认方法 |
| `POST /blog/subscriptions/unsubscribe`<br>凭邮件票据退订 | `unsubscribe`<br>`TicketDTO` | `SubscriptionService.unsubscribe`<br>Subscription | `Void` | 有效退订票据，可重复 |
