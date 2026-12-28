# 写作与审核 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_ADMIN.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

33 个 HTTP 操作，其中分类和标签共 13 个已接入。

[编辑器与回收站](#adminarticlecontroller) · [分类](#admincategorycontroller) · [标签](#admintagcontroller) · [按文章归属审核评论](#admincommentcontroller) · [全站留言审核](#adminmessagecontroller) · [订阅管理](#adminsubscriptioncontroller)

## 写入时哪些操作必须一起成功

```mermaid
sequenceDiagram
    participant C as AdminArticleController
    participant A as IArticleService
    participant G as SaTokenAuthorization
    participant M as ArticleMapper
    participant F as IFileService
    participant N as INotificationService
    C->>A: create / update / changeStatus
    A->>G: 按实际操作取权限范围交集
    A->>M: 读取目标与原状态，核对作者
    A->>F: 检查文件、可读范围及用途
    A->>M: 保存主表、正文和标签
    alt 失败
        A-->>C: 整体回滚，不发邮件
    else 提交成功
        A-->>C: 保存结果或空数据
        A--)N: 仅首次发布即公开才通知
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

### 审核时的调用链

```mermaid
flowchart LR
    D["IDashboardService<br/>预览和提醒"] -.返回 ID.-> UI["管理页"]
    UI --> C["AdminCommentController"]
    UI --> M["AdminMessageController"]
    C --> CS["ICommentService<br/>按文章作者限制"]
    M --> MS["IMessageService<br/>要求全局范围"]
    CS --> T["DiscussionTree"]
    MS --> T
    CS --> CM["CommentMapper"]
    MS --> MM["MessageMapper"]
```

- 审核只改选中的 1 或 2。评论通过不自动通过父级。留言通过按整批最终状态检查祖先，后台回复也检查留言开关和私密性。对话省略页码直接定位目标。
- 现有分类和标签入口在 `controller.admin`，表单和分页参数在 `dto.article`，排序查询返回 `vo.article.CategorySortVO`。写入口继续调用 `ICategoryService`、`ITagService`，实现放 `service.article.impl`。现有方法和路径见[分类与标签管理](../../README.md#taxonomy)。
- **验证**　只拥有 update 不能改已发布文章。批次包含无权记录时全部回滚。重发不重复通知。删除相交回复分支只处理一次。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminarticlecontroller"></a>

### 编辑器与回收站

`com.xuan.controller.admin.AdminArticleController` · [接口字段](../api/API_ADMIN.md#articles)

服务　`service.article.IArticleService`　模型　`dto.article`、`vo.article`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/articles`<br>列表与回收站 | `list`<br>`AdminArticleQueryDTO` | `IArticleService.list`<br>Article | `Page<ArticleRowVO>` | blog:article:query，按作者 |
| `GET /admin/articles/{articleId}`<br>打开编辑器 | `detail`<br>— | `IArticleService.detail`<br>Article | `ArticleDetailVO` | blog:article:query，按作者 |
| `POST /admin/articles`<br>新建草稿或直接发布 | `create`<br>`ArticleFormDTO` | `IArticleService.create`<br>Article · Category · Tag · File | `ArticleDetailVO` | blog:article:create，直接发布另查 publish |
| `PUT /admin/articles/{articleId}`<br>编辑，可同时发布或下架 | `update`<br>`ArticleFormDTO` | `IArticleService.update`<br>Article · Category · Tag · File | `ArticleDetailVO` | blog:article:update，已发布或切换状态另查 publish |
| `PUT /admin/articles/status`<br>列表批量发布或下架 | `changeStatus`<br>`PublishStatusDTO` | `IArticleService.changeStatus`<br>Article · File | `Void` | blog:article:publish |
| `DELETE /admin/articles`<br>移入回收站 | `recycle`<br>`BatchIdsDTO` | `IArticleService.recycle`<br>Article | `Void` | blog:article:delete |
| `PUT /admin/articles/restore`<br>恢复为下架状态 | `restore`<br>`BatchIdsDTO` | `IArticleService.restore`<br>Article | `Void` | blog:article:restore |
| `DELETE /admin/articles/trash`<br>永久删除 | `purge`<br>`BatchIdsDTO` | `IArticleService.purge`<br>Article · ArticleLike · Comment · PageView | `Void` | blog:article:delete + purge，仅回收站 |

<a id="admincategorycontroller"></a>

### 分类

`com.xuan.controller.admin.AdminCategoryController` · [接口字段](../api/API_ADMIN.md#taxonomy)

服务　`service.article.ICategoryService`　实现　`service.article.impl.CategoryServiceImpl`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/categories`<br>分类分页 | `pageCategories`<br>`CategoryPageQueryDTO` | `ICategoryService.pageCategories`<br>Category | `Page<BlogCategory>` | blog:category:query |
| `GET /admin/categories/detail/{categoryId}`<br>分类详情 | `getCategoryById` | `ICategoryService.getCategoryById`<br>Category | `BlogCategory` | blog:category:query |
| `POST /admin/categories/add`<br>新增分类 | `addCategory`<br>`CategoryAddDTO` | `ICategoryService.addCategory`<br>Category | `BlogCategory` | blog:category:create |
| `PUT /admin/categories/update/{categoryId}`<br>修改分类 | `updateCategory`<br>`CategoryDTO` | `ICategoryService.updateCategory`<br>Category | `BlogCategory` | blog:category:update |
| `POST /admin/categories/BatchDelete`<br>批量删除分类 | `batchDeleteCategories`<br>`BatchIdsDTO` | `ICategoryService.batchDeleteCategories`<br>Category · Article | `Void` | blog:category:delete |
| `PUT /admin/categories/BatchUpdateStatus`<br>批量显隐 | `batchUpdateStatus`<br>`CategoryStatusDTO` | `ICategoryService.batchUpdateStatus`<br>Category | `Void` | blog:category:update |
| `GET /admin/categories/sort-order`<br>读取完整顺序 | `listCategorySortOrder` | `ICategoryService.listCategorySortOrder`<br>Category | `CategorySortVO[]` | blog:category:query + blog:category:update |
| `PUT /admin/categories/BatchUpdateSortOrder`<br>保存完整顺序 | `batchUpdateSortOrder`<br>`IdListDTO` | `ICategoryService.batchUpdateSortOrder`<br>Category | `Void` | blog:category:update |

<a id="admintagcontroller"></a>

### 标签

`com.xuan.controller.admin.AdminTagController` · [接口字段](../api/API_ADMIN.md#taxonomy)

服务　`service.article.ITagService`　实现　`service.article.impl.TagServiceImpl`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/tags`<br>标签分页 | `pageTags`<br>`TagPageQueryDTO` | `ITagService.pageTags`<br>Tag | `Page<BlogTag>` | blog:tag:query |
| `GET /admin/tags/detail/{tagId}`<br>标签详情 | `getTagById` | `ITagService.getTagById`<br>Tag | `BlogTag` | blog:tag:query |
| `POST /admin/tags/add`<br>新增标签 | `addTag`<br>`TagDTO` | `ITagService.addTag`<br>Tag | `BlogTag` | blog:tag:create |
| `PUT /admin/tags/update/{tagId}`<br>修改标签 | `updateTag`<br>`TagDTO` | `ITagService.updateTag`<br>Tag | `BlogTag` | blog:tag:update |
| `POST /admin/tags/BatchDelete`<br>批量删除标签 | `batchDeleteTags`<br>`BatchIdsDTO` | `ITagService.batchDeleteTags`<br>Tag · ArticleTag | `Void` | blog:tag:delete |

<a id="admincommentcontroller"></a>

### 按文章归属审核评论

`com.xuan.controller.admin.AdminCommentController` · [接口字段](../api/API_ADMIN.md#review)

服务　`service.discussion.ICommentService`　模型　`dto.discussion`、`vo.discussion`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/comments`<br>评论列表或详情 | `list`<br>`AdminCommentQueryDTO` | `ICommentService.adminList`<br>Comment · Article | `Page<CommentReviewVO>` | blog:comment:query |
| `GET /admin/comments/{commentId}/conversation`<br>定位评论对话 | `conversation`<br>`ConversationQueryDTO` | `ICommentService.conversation`<br>Comment · Article | `ConversationVO<CommentReviewVO>` | blog:comment:query |
| `PUT /admin/comments/status`<br>审核评论 | `review`<br>`ReviewStatusDTO` | `ICommentService.review`<br>Comment · Article | `Void` | blog:comment:review，手机另查 query |
| `DELETE /admin/comments`<br>删除评论分支 | `delete`<br>`BatchIdsDTO` | `ICommentService.moderate`<br>Comment · Article | `Void` | blog:comment:moderate |

<a id="adminmessagecontroller"></a>

### 全站留言审核

`com.xuan.controller.admin.AdminMessageController` · [接口字段](../api/API_ADMIN.md#review)

服务　`service.discussion.IMessageService`　模型　`dto.discussion`、`vo.discussion`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/messages`<br>留言列表或详情 | `list`<br>`AdminMessageQueryDTO` | `IMessageService.adminList`<br>Message | `Page<OwnMessageVO>` | blog:message:query ALL |
| `GET /admin/messages/{messageId}/conversation`<br>定位留言对话 | `conversation`<br>`ConversationQueryDTO` | `IMessageService.conversation`<br>Message | `ConversationVO<OwnMessageVO>` | blog:message:query ALL |
| `PUT /admin/messages/status`<br>审核留言 | `review`<br>`ReviewStatusDTO` | `IMessageService.review`<br>Message | `Void` | blog:message:review ALL，手机另查 query |
| `DELETE /admin/messages`<br>删除留言分支 | `delete`<br>`BatchIdsDTO` | `IMessageService.moderate`<br>Message | `Void` | blog:message:moderate ALL |
| `POST /admin/messages/{messageId}/replies`<br>后台回复留言 | `reply`<br>`MessageReplyDTO` | `IMessageService.reply`<br>Message · Config | `OwnMessageVO` | blog:message:review ALL，手机另查 query |

<a id="adminsubscriptioncontroller"></a>

### 订阅管理

`com.xuan.controller.admin.AdminSubscriptionController` · [接口字段](../api/API_ADMIN.md#subscriptions)

服务　`service.subscription.ISubscriptionService`　模型　`dto.subscription`、`vo.subscription`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/subscriptions`<br>列表与详情 | `list`<br>`SubscriptionQueryDTO` | `ISubscriptionService.adminList`<br>Subscription | `Page<SubscriptionRowVO>` | blog:rss:query ALL |
| `PUT /admin/subscriptions/status`<br>激活或退订 | `changeStatus`<br>`SubscriptionStatusDTO` | `ISubscriptionService.changeStatus`<br>Subscription · User | `Void` | blog:rss:update ALL |
| `DELETE /admin/subscriptions`<br>删除记录 | `delete`<br>`BatchIdsDTO` | `ISubscriptionService.delete`<br>Subscription | `Void` | blog:rss:delete ALL |
