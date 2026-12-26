# 写作与审核

[总览](API.md) · [工作台](API_STATS.md#dashboard) · [文章](#articles) · [分类与标签](#taxonomy) · [文件](API_MEDIA.md) · [讨论](#review) · [订阅](#subscriptions) · [友链](API_SITE.md#links)

<a id="articles"></a>

## 文章与回收站

`blog:article` 按作者限定范围。`SELF` 的列表和回收站只返回本人记录，指定他人 `authorId` 不扩大范围，读取他人后台详情返回 404。创建取当前账号，编辑保留署名。打开编辑器时可并行读取文章详情、分类和标签。保存后直接使用返回值，无需再改状态。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 列表与回收站 | `GET /admin/articles` | 分页，`keyword?, categoryId?, tagId?, authorId?, status?, visibility?, trash?` | `Page<ArticleRow>` |
| 打开编辑器 | `GET /admin/articles/{articleId}` | — | `ArticleDetail` |
| 新建草稿或直接发布 | `POST /admin/articles` | `ArticleForm` | 201 · `ArticleDetail` |
| 编辑，可同时发布或下架 | `PUT /admin/articles/{articleId}` | `ArticleForm` | `ArticleDetail` |
| 列表批量发布或下架 | `PUT /admin/articles/status` | `ids`，`status` 仅 1 或 2 | `null` |
| 移入回收站 | `DELETE /admin/articles` | `ids` | `null` |
| 恢复为下架状态 | `PUT /admin/articles/restore` | `ids` | `null` |
| 永久删除 | `DELETE /admin/articles/trash` | `ids` | `null` |

**ArticleForm**　以下请求一次保存正文、标签、可见性和发布状态。若发布校验失败，本次编辑也不写入。

```http
PUT /api/admin/articles/7 HTTP/1.1
Content-Type: application/json
X-Expected-User-Id: 12

{"title":"第一篇文章","slug":"first-post","summary":"","coverUrl":null,"markdownContent":"正文从这里开始。","categoryId":"3","tagIds":["8"],"articleType":1,"originalUrl":null,"visibility":1,"isTop":0,"allowComment":1,"status":1}
```

| 字段 | 取值 |
| --- | --- |
| `title, slug, summary, markdownContent` | 标题 1～200 字，别名最多 200 位，摘要最多 500 字。Markdown 最多 1 MiB，草稿可为空串，发布须有正文 |
| `coverUrl, categoryId, tagIds` | 封面、分类可空，标签最多 20 个且不重复，空数组清空。关联项须存在。[受限附件](API_MEDIA.md#files)按文章归属校验 |
| `articleType, originalUrl` | 1 原创、2 转载、3 翻译。转载和翻译保存草稿时也须有来源链接，原创可为 `null` |
| `visibility, isTop, allowComment` | 1 公开、2 私密。发布不自动改变可见性。后两项分别开关置顶、新评论 |
| `status?` | 0 草稿、1 发布、2 下架。省略时新建默认为草稿，编辑保留原值。草稿不可直接下架，发布或下架后不能退回草稿 |

- `ArticleRow` 含表单除 `markdownContent, categoryId, tagIds` 外的字段、`articleId, authorId, author, category, tags, viewCount, likeCount, commentCount, publishTime, deletedAt` 和维护时间。`author` 含 `userId, nickname`，`category, tags` 用[管理端结构](#taxonomy)，保留隐藏分类。`ArticleDetail` 补齐正文、分类 ID 和标签 ID。
- 新建查 `create`，编辑查 `update`。直接发布、编辑已发布文章或切换发布状态另查 `publish`。发布复查正文、来源、分类、标签及附件。首次发布记录时间，仅当次即公开才触发[订阅通知](API_BLOG.md#subscription)。重发保留原时间。
- 关键词匹配标题、摘要和 Markdown。按置顶、更新时间、ID 降序。默认查正常文章，`trash=1` 只看回收站。回收保留状态、别名、正文、关联及附件引用，只可查看、恢复或永久删除。恢复查 `restore`，恢复后要显式发布。
- 永久删除需 `delete` 和 `purge`，仅限回收站。移除正文、标签关联、点赞、评论分支与文件引用，释放别名。保留媒体、分类和标签字典、审计及浏览记录，浏览记录解除文章关联。

<a id="taxonomy"></a>

## 分类与标签

本节列出管理接口规划。前端联调请使用[已实现的分类和标签路径](../../../../../README.md#taxonomy)。

`blog:category` 和 `blog:tag`。列表包含编辑所需全部字段，管理表格和文章编辑器共用。分类表单同时保存名称、排序值和显隐。批量显隐与拖动排序仅用于分类。标签只维护名称和别名。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 分类与当前顺序 | `GET /admin/categories` | `id?, keyword?, status?` | `Category[]` |
| 新增分类 | `POST /admin/categories` | `CategoryForm` | 201 · `Category` |
| 保存分类 | `PUT /admin/categories/{categoryId}` | `CategoryForm` | `Category` |
| 批量显隐 | `PUT /admin/categories/status` | `ids, status` | `null` |
| 拖动排序 | `PUT /admin/categories/order` | `ids` | `null` |
| 删除分类 | `DELETE /admin/categories` | `ids` | `null` |
| 标签列表 | `GET /admin/tags` | `id?, keyword?` | `Tag[]` |
| 新增标签 | `POST /admin/tags` | `TagForm` | 201 · `Tag` |
| 保存标签 | `PUT /admin/tags/{tagId}` | `TagForm` | `Tag` |
| 删除标签 | `DELETE /admin/tags` | `ids` | `null` |

`CategoryForm` 为 `categoryName, slug, description, sortOrder, status`，说明可空、最多 255 字。`TagForm` 为 `tagName, slug`。名称 1～64 字，别名最多 100 位，各自在同类中唯一。响应另含 `categoryId` 或 `tagId` 和维护时间。隐藏分类不隐藏文章。删除分类使文章变为未分类，删除标签只解除关联。

<a id="review"></a>

## 评论与留言审核

两个列表共用分页、对话和审核规则。评论用 `blog:comment` 按文章作者限定，留言用 `blog:message` 且管理操作需 `ALL`。见[讨论可见性](API_BLOG.md#discussion)。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 评论列表或详情 | `GET /admin/comments` | 下方筛选，另有 `articleId?` | `Page<Review>` |
| 定位评论对话 | `GET /admin/comments/{commentId}/conversation` | 分页 | `Conversation` |
| 审核评论 | `PUT /admin/comments/status` | `ids`，`status` 仅 1 或 2 | `null` |
| 删除评论分支 | `DELETE /admin/comments` | `ids` | `null` |
| 留言列表或详情 | `GET /admin/messages` | 下方筛选，另有 `isSecret?, begin?, end?` | `Page<Review>` |
| 定位留言对话 | `GET /admin/messages/{messageId}/conversation` | 分页 | `Conversation` |
| 审核留言 | `PUT /admin/messages/status` | `ids`，`status` 仅 1 或 2 | `null` |
| 删除留言分支 | `DELETE /admin/messages` | `ids` | `null` |
| 后台回复留言 | `POST /admin/messages/{messageId}/replies` | `content, contentFormat, notifyReply` | 201 · `Review` |

- 筛选含分页、`id?, userId?, status?, parentId?`。默认平铺全部层级，最新在前。`parentId` 只接受 `0`，表示仅根节点。评论列表每页最多 50 条。留言按创建时间筛选，含 `begin`、不含 `end`。
- `Review` 按所在列表区分。评论在 [OwnComment](API_BLOG.md#mine) 上增加 `author, hasChildren, replyTarget, articleAuthor, siteAuthor, siteAdmin`，`articleAuthor` 标记发言人是否为本文作者。`siteAuthor, siteAdmin` 沿用[互动展示规则](API_BLOG.md)，不能替代操作鉴权。留言采用 `OwnMessage`，发言人 ID 取 `author.userId`。后台的公开定位字段可空。
- `Conversation` 在 `Page<Review>` 同层增加 `root`。`records` 只含按时间、ID 升序的各层回复，`total` 不含根。每页默认 20、最多 50 条。省略 `page` 直接返回目标所在页，目标是根时取第一页。用路径 ID 在根和当前页中定位，跨页父项看 `replyTarget`，删除提示看 `hasChildren`，不要从当前页推断整串对话。
- 筛选支持 0 待审、1 通过、2 驳回。审核查 `review`，只改选中项。提交 0 返回 400，目标状态冲突返回 409。通过评论不自动通过祖先。通过留言按整批结果检查父链，可同时通过父子。仍有未通过的祖先时整批返回 409。驳回祖先会隐藏其分支。
- 删除查 `moderate`。后台回复留言查 `review`。Android 审核和回复还须有 `query`，评论取两项范围交集，留言两项均须为 `ALL`。
- 后台回复须留言板开启且父链已通过，继承私密限制，以操作者署名并直接通过，无需答题。用返回的留言 ID 定位新回复。回复文章评论走前台发表接口。

<a id="subscriptions"></a>

## 邮件订阅管理

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 列表与详情 | `GET /admin/subscriptions` | 分页，`id?, email?, userId?, status?` | `Page<SubscriptionRow>` |
| 激活或退订 | `PUT /admin/subscriptions/status` | `ids, status` | `null` |
| 删除记录 | `DELETE /admin/subscriptions` | `ids` | `null` |

`blog:rss` 需 `ALL`。`SubscriptionRow` 为[本人订阅](API_BLOG.md#subscription)加 `userId`。仅可设为 1 已订阅或 2 退订。激活须确认账号启用、邮箱未变且已验证，后台不代替用户确认或重复发信。
