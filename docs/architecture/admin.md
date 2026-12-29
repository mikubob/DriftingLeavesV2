# 写作与审核 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_ADMIN.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

33 个 HTTP 操作均已接入，含分类标签 13 项、文章 8 项、订阅 3 项和审核 9 项。后台附件预览归[文件与音乐](media.md#adminfilecontentcontroller)。

[编辑器与回收站](#adminarticlecontroller) · [分类](#admincategorycontroller) · [标签](#admintagcontroller) · [按文章归属审核评论](#admincommentcontroller) · [全站留言审核](#adminmessagecontroller) · [订阅管理](#adminsubscriptioncontroller)

## 写入时哪些操作必须一起成功

```mermaid
sequenceDiagram
    participant C as AdminArticleController
    participant A as IArticleService
    participant G as SaTokenAuthorization
    participant M as ArticleMapper
    participant F as IMediaReferenceService
    participant L as NotificationListener
    participant N as ISubscriptionService
    C->>A: addArticle / updateArticle / batchUpdateArticleStatus
    A->>G: 按实际操作取权限范围交集
    A->>M: 读取目标与原状态，核对作者
    alt 新建或编辑
        A->>F: 校验封面和正文附件
        A->>M: 保存主表、正文和标签
    else 批量切换状态
        A->>M: 按原状态更新，回读整批主表
        opt 发布
            A->>M: 每批最多读取 8 篇原文
            A->>F: 逐篇校验封面和正文附件
        end
    end
    opt 新建、编辑或批量发布
        A->>M: countValidArticleLinks 核对分类和标签
    end
    A->>A: 发布 ArticleChangedEvent，登记提交后处理
    alt 失败
        A-->>C: 整体回滚，不发邮件
    else 提交成功
        A->>L: 事务提交后处理事件
        L->>L: 依次失效文章和报表缓存
        L--)N: notifyArticlePublished（仅首次发布即公开）
        A-->>C: 保存结果或空数据
        N->>M: 复核当前公开状态
        N->>SubscriptionMapper: 查询启用账号的有效订阅
        N->>MailSender: 分别投递，失败不回滚
    end
```

```mermaid
stateDiagram-v2
    [*] --> Draft : 新建草稿
    [*] --> Published : 直接发布
    Draft --> Published : 发布
    Published --> Offline : 下架
    Offline --> Published : 重发
    Draft --> Trash : 回收
    Published --> Trash : 回收
    Offline --> Trash : 回收
    Trash --> Offline : 恢复
    Trash --> [*] : 永久删除
```

`Draft / Published / Offline` 对应 0 / 1 / 2。`Trash` 表示 `deleted_at` 有值，保留原状态。`visibility` 独立。批量发布复用同一校验。回收不释放附件，永久删除才清理关系并保留浏览和审计历史。

[ArticleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/article/impl/ArticleServiceImpl.java) 按作者、原状态、回收标记和首发时间是否为空做条件更新。批量发布一次回读整批主表，每批最多读取 8 篇原文，用结果处理器避免一级缓存保留前几批正文。逐篇校验正文和附件后，整批执行一次 `countValidArticleLinks`。单篇保存也在写入后核对实际分类和标签关联，任一不合格即回滚。回收和恢复直接按作者与回收状态更新，数量不足时区分目标缺失和状态冲突，并回滚整批。首次发布只能由写入首发时间的一方触发通知。回滚时不清缓存、不发邮件。`NotificationListener` 先清缓存再提交首发通知，每次清理和投递的失败分别处理。后台详情按请求范围读取，不复用其他作者的结果。永久删除按文章 ID 清除正文、全部评论、点赞和标签关系，浏览明细只清空文章 ID。

[SubscriptionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/SubscriptionServiceImpl.java) 在激活前后对照账号当前邮箱，邮箱占用冲突由唯一索引处理。[SubscriptionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/subscription/impl/SubscriptionServiceImpl.java) 在独立线程检查公开状态和订阅有效性，逐个尝试投递。没有持久化队列或自动重试。

### 审核时的调用链

```mermaid
flowchart LR
    D["IStatisticsService<br/>预览和提醒"] -.返回 ID.-> UI["管理页"]
    UI --> C["AdminCommentController"]
    UI --> M["AdminMessageController"]
    C --> CS["ICommentService<br/>按文章作者限制"]
    M --> MS["IMessageService<br/>要求全局范围"]
    CS --> T["DiscussionTree"]
    CS --> CM["CommentMapper"]
    MS --> MM["MessageMapper"]
    CS --> A["ArticleMapper<br/>按通过父链重算计数"]
    CS --> E["ArticleChangedEvent"]
    E -.提交后.-> R["NotificationListener<br/>缓存失效与通知调度"]
    MS -->|loadMessageThreads| T
    MS --> ME["MessageRepliedEvent"]
    ME -.提交后.-> R
    R -->|留言回复| N["ISubscriptionService<br/>父留言作者、可见性和订阅"]
    N -->|复查留言父链| MS
    CS --> P["ReviewAssembler<br/>会话分页和展示标记"]
    MS --> P
```

- `IMessageService` 对纯文本转义并保留换行，Markdown 调用 `MarkdownUtil.renderMessage`。表格保留结构，任务标记转为首段内的 ☑ 或 ☐。jsoup 只允许 HTTP(S) 链接，移除图片、表单控件和事件属性。审核权限及通知规则不变。
- 审核只将选中项设为 1 或 2。评论通过不自动通过父级。审核和删除按文章合并变更，写入可见评论数后再核对一次完整父链，避免遗漏同时提交的其他分支。留言通过按整批最终状态检查祖先，后台回复也检查留言开关和私密性。对话省略页码直接定位目标。先读取同一会话内的关系，再按根和本页 ID 查详情。评论的父子关联另核对文章 ID。
- [AdminReviewApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminReviewApiTest.java) 覆盖独立删除权、移动审核的查询交集、父链回滚、重复操作和提交后通知。
- 现有分类和标签入口在 `controller.admin`，表单和分页参数在 `dto`，分页和详情使用 `CategoryVO`、`TagVO`，文章中的嵌套分类和标签复用这两类响应。排序查询返回 `vo.article.CategorySortVO`。写入口继续调用 `ICategoryService`、`ITagService`，实现放 `service.article.impl`。现有方法和路径见[分类与标签管理](../../README.md#taxonomy)。
- **验证**　只拥有 update 不能改已发布文章。批次包含无权记录时全部回滚。重发不重复通知。删除相交回复分支只处理一次。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。下表 Article 还会按需访问 ArticleContent、ArticleTag、Category、Tag 和 User。校验与副作用见上图。

<a id="adminarticlecontroller"></a>

### 编辑器与回收站

`com.xuan.controller.admin.AdminArticleController` · [接口字段](../api/API_ADMIN.md#articles)

服务　`service.article.IArticleService`　模型　`dto`、`vo.article`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/articles`<br>列表与回收站 | `pageArticles`<br>`AdminArticleQueryDTO` | `IArticleService.pageArticles`<br>Article | `Page<ArticleRowVO>` | blog:article:query，按作者 |
| `GET /admin/articles/{articleId}`<br>打开编辑器 | `getArticleById`<br>— | `IArticleService.getArticleById`<br>Article · ArticleContent · ArticleTag | `ArticleDetailVO` | blog:article:query，按作者 |
| `POST /admin/articles`<br>新建草稿或直接发布 | `addArticle`<br>`ArticleFormDTO` | `IArticleService.addArticle`<br>Article · ArticleContent · ArticleTag · File · User | `ArticleDetailVO` | blog:article:create，直接发布另查 publish |
| `PUT /admin/articles/{articleId}`<br>编辑，可同时发布或下架 | `updateArticle`<br>`ArticleFormDTO` | `IArticleService.updateArticle`<br>Article · ArticleContent · ArticleTag · File | `ArticleDetailVO` | blog:article:update，已发布或切换状态另查 publish |
| `PUT /admin/articles/status`<br>列表批量发布或下架 | `batchUpdateArticleStatus`<br>`BatchStatusDTO` | `IArticleService.batchUpdateArticleStatus`<br>Article · ArticleContent · File | `Void` | blog:article:publish |
| `DELETE /admin/articles`<br>移入回收站 | `batchRecycleArticles`<br>`ids` | `IArticleService.batchRecycleArticles`<br>Article | `Void` | blog:article:delete |
| `PUT /admin/articles/restore`<br>恢复为下架状态 | `batchRestoreArticles`<br>`BatchIdsDTO` | `IArticleService.batchRestoreArticles`<br>Article | `Void` | blog:article:restore |
| `DELETE /admin/articles/trash`<br>永久删除 | `batchPurgeArticles`<br>`ids` | `IArticleService.batchPurgeArticles`<br>Article · ArticleContent · ArticleTag · ArticleLike · Comment · PageView | `Void` | blog:article:delete + purge，仅回收站 |

<a id="admincategorycontroller"></a>

### 分类

`com.xuan.controller.admin.AdminCategoryController` · [接口字段](../api/API_ADMIN.md#taxonomy)

服务　`service.article.ICategoryService`　实现　`service.article.impl.CategoryServiceImpl`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/categories`<br>分类分页 | `pageCategories`<br>`CategoryPageQueryDTO` | `ICategoryService.pageCategories`<br>Category | `Page<CategoryVO>` | blog:category:query |
| `GET /admin/categories/detail/{categoryId}`<br>分类详情 | `getCategoryById` | `ICategoryService.getCategoryById`<br>Category | `CategoryVO` | blog:category:query |
| `POST /admin/categories/add`<br>新增分类 | `addCategory`<br>`CategoryAddDTO` | `ICategoryService.addCategory`<br>Category | `CategoryVO` | blog:category:create |
| `PUT /admin/categories/update/{categoryId}`<br>修改分类 | `updateCategory`<br>`CategoryDTO` | `ICategoryService.updateCategory`<br>Category | `CategoryVO` | blog:category:update |
| `POST /admin/categories/BatchDelete`<br>批量删除分类 | `batchDeleteCategories`<br>`BatchIdsDTO` | `ICategoryService.batchDeleteCategories`<br>Category · Article | `Void` | blog:category:delete |
| `PUT /admin/categories/BatchUpdateStatus`<br>批量显隐 | `batchUpdateCategoryStatus`<br>`BinaryStatusDTO` | `ICategoryService.batchUpdateCategoryStatus`<br>Category | `Void` | blog:category:update |
| `GET /admin/categories/sort-order`<br>读取完整顺序 | `listCategorySortOrder` | `ICategoryService.listCategorySortOrder`<br>Category | `CategorySortVO[]` | blog:category:query + blog:category:update |
| `PUT /admin/categories/BatchUpdateSortOrder`<br>保存完整顺序 | `updateCategoryOrder`<br>`IdListDTO` | `ICategoryService.updateCategoryOrder`<br>Category | `Void` | blog:category:update |

<a id="admintagcontroller"></a>

### 标签

`com.xuan.controller.admin.AdminTagController` · [接口字段](../api/API_ADMIN.md#taxonomy)

服务　`service.article.ITagService`　实现　`service.article.impl.TagServiceImpl`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/tags`<br>标签分页 | `pageTags`<br>`KeywordPageQueryDTO` | `ITagService.pageTags`<br>Tag | `Page<TagVO>` | blog:tag:query |
| `GET /admin/tags/detail/{tagId}`<br>标签详情 | `getTagById` | `ITagService.getTagById`<br>Tag | `TagVO` | blog:tag:query |
| `POST /admin/tags/add`<br>新增标签 | `addTag`<br>`TagDTO` | `ITagService.addTag`<br>Tag | `TagVO` | blog:tag:create |
| `PUT /admin/tags/update/{tagId}`<br>修改标签 | `updateTag`<br>`TagDTO` | `ITagService.updateTag`<br>Tag | `TagVO` | blog:tag:update |
| `POST /admin/tags/BatchDelete`<br>批量删除标签 | `batchDeleteTags`<br>`BatchIdsDTO` | `ITagService.batchDeleteTags`<br>Tag · ArticleTag | `Void` | blog:tag:delete |

<a id="admincommentcontroller"></a>

### 按文章归属审核评论

`com.xuan.controller.admin.AdminCommentController` · [接口字段](../api/API_ADMIN.md#review)

服务　`service.discussion.ICommentService`　模型　`dto`、`vo.discussion`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/comments`<br>评论列表或详情 | `pageComments`<br>`AdminCommentQueryDTO` | `ICommentService.pageComments`<br>Comment · Article · User | `Page<CommentReviewVO>` | blog:comment:query |
| `GET /admin/comments/{commentId}/conversation`<br>定位评论对话 | `getCommentConversation`<br>`ConversationQueryDTO` | `ICommentService.getCommentConversation`<br>Comment · Article · User | `ConversationVO<CommentReviewVO>` | blog:comment:query |
| `PUT /admin/comments/status`<br>审核评论 | `batchReviewComments`<br>`BatchStatusDTO` | `ICommentService.batchReviewComments`<br>Comment · Article | `Void` | blog:comment:review，手机另查 query |
| `DELETE /admin/comments`<br>删除评论分支 | `batchDeleteComments`<br>`ids` | `ICommentService.batchDeleteComments`<br>Comment · Article | `Void` | blog:comment:moderate |

<a id="adminmessagecontroller"></a>

### 全站留言审核

`com.xuan.controller.admin.AdminMessageController` · [接口字段](../api/API_ADMIN.md#review)

服务　`service.discussion.IMessageService`　模型　`dto`、`vo.discussion`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/messages`<br>留言列表或详情 | `pageMessages`<br>`AdminMessageQueryDTO` | `IMessageService.pageMessages`<br>Message · User | `Page<OwnMessageVO>` | blog:message:query ALL |
| `GET /admin/messages/{messageId}/conversation`<br>定位留言对话 | `getMessageConversation`<br>`ConversationQueryDTO` | `IMessageService.getMessageConversation`<br>Message · User | `ConversationVO<OwnMessageVO>` | blog:message:query ALL |
| `PUT /admin/messages/status`<br>审核留言 | `batchReviewMessages`<br>`BatchStatusDTO` | `IMessageService.batchReviewMessages`<br>Message · Subscription | `Void` | blog:message:review ALL，手机另查 query |
| `DELETE /admin/messages`<br>删除留言分支 | `batchDeleteMessages`<br>`ids` | `IMessageService.batchDeleteMessages`<br>Message | `Void` | blog:message:moderate ALL |
| `POST /admin/messages/{messageId}/replies`<br>后台回复留言 | `replyMessage`<br>`MessageReplyDTO` | `IMessageService.replyMessage`<br>Message · Config · Subscription | `OwnMessageVO` | blog:message:review ALL，手机另查 query |

<a id="adminsubscriptioncontroller"></a>

### 订阅管理

`com.xuan.controller.admin.AdminSubscriptionController` · [接口字段](../api/API_ADMIN.md#subscriptions)

服务　`service.subscription.ISubscriptionService`　模型　`dto`、`vo.subscription`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/subscriptions`<br>列表与详情 | `pageSubscriptions`<br>`SubscriptionQueryDTO` | `ISubscriptionService.pageSubscriptions`<br>Subscription | `Page<SubscriptionRowVO>` | blog:rss:query ALL |
| `PUT /admin/subscriptions/status`<br>激活或退订 | `batchUpdateSubscriptionStatus`<br>`BatchStatusDTO` | `ISubscriptionService.batchUpdateSubscriptionStatus`<br>Subscription · User | `Void` | blog:rss:update ALL |
| `DELETE /admin/subscriptions`<br>删除记录 | `batchDeleteSubscriptions`<br>`ids` | `ISubscriptionService.batchDeleteSubscriptions`<br>Subscription | `Void` | blog:rss:delete ALL |
