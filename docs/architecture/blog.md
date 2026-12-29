# 博客与互动 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_BLOG.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

25 个 HTTP 操作中，公开文章列表、详情与导航已接入，其余 22 项为规划。已接入的[后台审核、订阅与文章管理](admin.md)独立于本人订阅、邮件票据和公开阅读。

[Markdown 处理](#markdown) · [文章、作者与导航](#articlecontroller) · [当前账号的点赞](#articlelikecontroller) · [文章评论](#commentcontroller) · [留言板及私密回复](#messagecontroller) · [个人发言和删除](#mydiscussioncontroller) · [订阅源和地图](#feedcontroller) · [本人订阅](#mysubscriptioncontroller) · [邮件票据](#subscriptioncontroller)

## 阅读、互动与统计分开

```mermaid
flowchart TD
    A["ArticleController.getPublicArticle"] --> B["IArticleReadService<br/>详情和阅读量"]
    L["ArticleLikeController"] --> K["IArticleLikeService<br/>查询或设置目标状态"]
    F["FeedController"] --> G["IFeedService<br/>RSS 和地图"]
    B --> V["ArticleVisibility"]
    K --> V
    G --> V
    V --> M["ArticleMapper<br/>公开条件"]
    K --> LM["ArticleLikeMapper"]
    T["AnalyticsController.recordPageView"] --> P["IAnalyticsService<br/>单独记 PV"]
    P --> V
    P --> Q["PageViewMapper"]
```

```mermaid
flowchart TD
    N{"发言类型"} -->|文章| C["ICommentService<br/>公开文章、allowComment"]
    N -->|留言| M["IMessageService<br/>悄悄话、通知选择"]
    C --> T["DiscussionTree<br/>定位根、检查祖先、收集后代"]
    M --> T
    T --> V{"对当前人可见"}
    V -->|否| X["只过滤或拒绝，隐藏摘要与计数"]
    V -->|是| D["公开 VO 或本人 VO"]
    M -.回复审核通过后.-> E["INotificationService<br/>只通知直接父留言作者"]
```

- `IArticleReadService` 通过 `ArticleMapper.selectPublicArticles` 联查署名和展示分类，复用 `ArticleTagMapper.selectTagsByArticleIds` 批量回填标签。`ArticleVisibility` 与 XML 的 `publicArticle` 片段都按请求时刻判断，首次发布时间等于当前时刻即公开。规划中的 `IArticleLikeService` 用文章和用户的联合键保证重试幂等。换号只查 `state`，不重复请求详情。
- 后台展示身份和规划中的前台免审按[有效权限和文章归属](../api/API_BLOG.md)计算。署名与文章作者字段保留原意。
- `DiscussionTree` 的结果不绕过发言模块的权限。根列表和后代页分别排序。`parentId` 保留直接回复对象。`MyDiscussionController` 只路由到评论或留言，删除前核对本人和整个分支。
- 已接入的首发通知在文章事务提交后检查有效订阅，后台激活不发送确认信。审核通过或后台回复留言时，提交后复查直接父留言作者、通知选择、整条私密父链和有效订阅。规划中的本人订阅请求在保存后发送确认信，`SubscriptionResultVO.confirmationSent` 只反映本次投递受理结果。`IFeedService` 不负责发信。GET、POST 确认共用 `ISubscriptionService.confirm`。
- **验证**　换号不增加阅读量。点赞重试无重复记录。驳回祖先后公开回复数和摘要同步变化。私密多层回复不泄露，换邮后旧链接不能激活。

<a id="markdown"></a>

## 文章字数与 Markdown 处理

[MarkdownProcessor](../../DriftingLeaves-server/src/main/java/com/xuan/processor/markdown/MarkdownProcessor.java) 在 server 内复用 CommonMark 的解析器和渲染器，每次调用独立创建语法树。文章详情只返回 `markdownContent` 原文。标题锚点、重名与标点规则待前端确认，后端不生成标题 ID。

- 详情开启表格和任务列表扩展。[ArticleWordCounter](../../DriftingLeaves-server/src/main/java/com/xuan/processor/markdown/ArticleWordCounter.java) 直接读取语法树，保留行内代码和链接标题，按单元格分词。遇到原生 HTML 时才渲染同一棵树，交给 jsoup 排除代码块、脚本和样式。每次详情读取仍需扫描正文，不写入派生字段或缓存。列表和导航不做统计。
- 计数在可见文本上复用 CommonMark 自动链接扩展使用的 `org.nibor.autolink.LinkExtractor`，也能识别 HTML 段落里的裸网址和邮箱。server 直接调用该扫描器，根 POM 统一声明与扩展一致的版本，升级时一起核对。英文域名后直接相邻的汉字算正文，斜杠后的中文路径算地址。中文句读分隔后文，路径内的英文逗号、分号等可保留。网址和后文难以区分时，建议用空格或显式链接分隔。
- [留言](admin.md#adminmessagecontroller)和[简历](site.md)共用表格与任务列表扩展。普通 Markdown 用自动链接扩展识别裸网址。正文含 `<` 时，先由 jsoup 确定元素的嵌套关系，再用同一地址扫描器处理普通文本。已有链接的标题和代码示例不自动加链接，同段其他裸网址仍可点击。两条路径最终都按场景清理 HTML。
- [附件引用](media.md#adminfilecontentcontroller)独立使用基础语法，避免展示扩展改变授权。各场景都不共享可变文档。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="articlecontroller"></a>

### 文章、作者与导航

`com.xuan.controller.blog.ArticleController` · [接口字段](../api/API_BLOG.md#articles)

服务　`service.article.IArticleReadService`　模型　`dto.article`、`vo.article`、`dto.page`

前三项已接入，归档、作者和榜单为规划。`SecurityConst.PUBLIC_ARTICLE_PATHS` 仅匹配这三个读取入口。博客来源跨域 GET 走 `WebMvcConfig`，跳过会话解析，仍校验自动与手动封禁。详情事务按公开条件和别名原子递增、保留修改时间，再回读和组装，失败回滚。HEAD 不计量。上下篇按首次发布时间和 ID 取相邻记录，推荐只取同一展示分类的其他公开文章。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles`<br>首页与检索 | `pagePublicArticles`<br>`ArticleQueryDTO` | `IArticleReadService.pagePublicArticles`<br>Article · ArticleTag | `Page<ArticleVO>` | 仅公开文章 |
| `GET /blog/articles/{slug}`<br>阅读文章 | `getPublicArticle`<br>`slug` | `IArticleReadService.getPublicArticle`<br>Article · ArticleContent · ArticleTag | `PublicDetailVO` | 只在此处累计阅读量 |
| `GET /blog/navigation`<br>分类和标签导航 | `getArticleNavigation`<br>— | `IArticleReadService.getArticleNavigation`<br>Article | `NavigationVO` | 公开分类、标签与文章数 |
| `GET /blog/archives`<br>月份归档 | `archives`<br>`PageQueryDTO` | `IArticleReadService.archives`<br>Article | `Page<ArchiveVO>` | 按首次发布时间归档 |
| `GET /blog/authors`<br>作者列表或个人页 | `authors`<br>`AuthorQueryDTO` | `IArticleReadService.authors`<br>Article | `Page<AuthorVO>` | 有公开文章的作者 |
| `GET /blog/article-rankings`<br>热门榜 | `rankings`<br>`RankingQueryDTO` | `IArticleReadService.rankings`<br>Article | `HotArticleVO[]` | 月份与排序指标 |

<a id="articlelikecontroller"></a>

### 当前账号的点赞

`com.xuan.controller.blog.ArticleLikeController` · [接口字段](../api/API_BLOG.md#likes)

服务　`service.article.IArticleLikeService`　模型　`vo.article`、`dto.article`、`dto.page`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/like`<br>查询本人点赞状态 | `state`<br>— | `IArticleLikeService.state`<br>ArticleLike · Article | `LikeStateVO` | 博客登录 |
| `PUT /blog/articles/{articleId}/like`<br>设置本人点赞 | `set`<br>`LikeDTO` | `IArticleLikeService.set`<br>ArticleLike · Article | `LikeStateVO` | blog:article:like |
| `GET /me/likes`<br>我的点赞 | `mine`<br>`PageQueryDTO` | `IArticleLikeService.mine`<br>ArticleLike · Article | `Page<LikedArticleVO>` | 博客登录，仅公开文章 |

<a id="commentcontroller"></a>

### 文章评论

`com.xuan.controller.blog.CommentController` · [接口字段](../api/API_BLOG.md#discussion)

服务　`service.discussion.ICommentService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/comments`<br>看文章评论 | `list`<br>`DiscussionQueryDTO` | `ICommentService.list`<br>Comment · Article | `Page<CommentVO>` | 可选博客身份，校验文章可见 |
| `POST /blog/articles/{articleId}/comments`<br>评论或回复 | `create`<br>`CommentCreateDTO` | `ICommentService.create`<br>Comment · Article · Config | `OwnCommentVO` | blog:comment:create，验题与文章开关 |

<a id="messagecontroller"></a>

### 留言板及私密回复

`com.xuan.controller.blog.MessageController` · [接口字段](../api/API_BLOG.md#discussion)

服务　`service.discussion.IMessageService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/messages`<br>看留言板 | `list`<br>`DiscussionQueryDTO` | `IMessageService.list`<br>Message | `Page<MessageVO>` | 可选博客身份，校验私密父链 |
| `POST /blog/messages`<br>留言或回复 | `create`<br>`MessageCreateDTO` | `IMessageService.create`<br>Message · Config | `OwnMessageVO` | blog:message:create，验题与留言开关 |

<a id="mydiscussioncontroller"></a>

### 个人发言和删除

`com.xuan.controller.me.MyDiscussionController` · [接口字段](../api/API_BLOG.md#mine)

服务　`service.discussion.ICommentService`、`service.discussion.IMessageService`　模型　`dto.discussion`、`vo.discussion`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/comments`<br>我的评论 | `comments`<br>`MyCommentQueryDTO` | `ICommentService.mine`<br>Comment · Article | `Page<OwnCommentVO>` | 仅本人 |
| `DELETE /me/comments/{commentId}`<br>删除本人评论分支 | `deleteComment`<br>— | `ICommentService.deleteOwn`<br>Comment · Article | `Void` | blog:comment:deleteOwn，本人分支 |
| `GET /me/messages`<br>我的留言 | `messages`<br>`MyMessageQueryDTO` | `IMessageService.mine`<br>Message | `Page<OwnMessageVO>` | 仅本人 |
| `DELETE /me/messages/{messageId}`<br>删除本人留言分支 | `deleteMessage`<br>— | `IMessageService.deleteOwn`<br>Message | `Void` | blog:message:deleteOwn，本人分支 |

<a id="feedcontroller"></a>

### 订阅源和地图

`com.xuan.controller.blog.FeedController` · [接口字段](../api/API_BLOG.md#subscription)

服务　`service.subscription.IFeedService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/rss.xml`<br>RSS 2.0 | `rss`<br>— | `IFeedService.rss`<br>Article · Config | `XML` | 公开文章 |
| `GET /blog/sitemap.xml`<br>地图或子图 | `sitemap`<br>`page` | `IFeedService.sitemap`<br>Article · Category · Tag | `XML` | 仅公开可达地址 |

<a id="mysubscriptioncontroller"></a>

### 本人订阅

`com.xuan.controller.me.MySubscriptionController` · [接口字段](../api/API_BLOG.md#subscription)

服务　`service.subscription.ISubscriptionService`　模型　`vo.subscription`、`dto.subscription`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/subscription`<br>当前订阅 | `current`<br>— | `ISubscriptionService.current`<br>Subscription | `SubscriptionVO` | 本人，可空 |
| `PUT /me/subscription`<br>申请或重发确认信 | `request`<br>`SubscriptionRequestDTO` | `ISubscriptionService.request`<br>Subscription · User | `SubscriptionResultVO` | blog:rss:subscribe |
| `DELETE /me/subscription`<br>本人退订 | `cancel`<br>— | `ISubscriptionService.cancel`<br>Subscription | `Void` | blog:rss:unsubscribe |

<a id="subscriptioncontroller"></a>

### 邮件票据

[本人换绑](access.md#mecontroller)及 [后台换绑](system.md#adminusercontroller)已处理旧订阅失效。后续兑换时须核对票据所属的最新申请、账号、当前邮箱与订阅状态。旧地址退订后，即便换回同一地址也必须重新申请，不得复用先前票据。

`com.xuan.controller.blog.SubscriptionController` · [接口字段](../api/API_BLOG.md#subscription)

服务　`service.subscription.ISubscriptionService`　模型　`vo.subscription`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/subscriptions/confirm`<br>打开邮件确认链接 | `confirmLink`<br>`ticket` | `ISubscriptionService.confirm`<br>Subscription · User | `SubscriptionVO` | 有效确认票据 |
| `POST /blog/subscriptions/confirm`<br>页面提交确认 | `confirm`<br>`TicketDTO` | `ISubscriptionService.confirm`<br>Subscription · User | `SubscriptionVO` | 与 GET 共用确认方法 |
| `POST /blog/subscriptions/unsubscribe`<br>凭邮件票据退订 | `unsubscribe`<br>`TicketDTO` | `ISubscriptionService.unsubscribe`<br>Subscription | `Void` | 有效退订票据，可重复 |
