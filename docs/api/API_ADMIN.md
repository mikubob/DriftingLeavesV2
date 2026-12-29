# 写作与审核

[总览](API.md) · [工作台](API_STATS.md#dashboard) · [文章](#articles) · [分类与标签](#taxonomy) · [文件](API_MEDIA.md) · [讨论](#review) · [订阅](#subscriptions) · [友链](API_SITE.md#links)

<a id="articles"></a>

**接入进度**　文章 8 项、邮件订阅 3 项、分类标签 13 项、评论和留言审核 9 项均已接入。[后台附件预览](API_MEDIA.md#read)计入文件与音乐分册。网页 Cookie 与 Android Bearer 使用同一契约，写入携带 `X-Expected-User-Id`。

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

**ArticleForm**　除 `status` 外整表提交，可空字段也要传。以下请求一次保存正文、标签、可见性和发布状态。若发布校验失败，本次编辑也不写入。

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
- 新建查 `create`，编辑查 `update`。直接发布、编辑已发布文章或切换发布状态另查 `publish`。发布复查正文、来源、分类、标签及附件。正文保留 Markdown 原文，保存与预览共用[附件引用规则](API_MEDIA.md#read)。首次发布记录时间，仅当次即公开才触发[订阅通知](API_BLOG.md#subscription)。重发保留原时间。列表批量发布或下架只查 `publish`，保存表单需要多项权限时取作者范围交集。并发改变原状态导致更新未命中时重新读取，目标已删除返回 404，状态冲突返回 409。
- 关键词去首尾空白后为 1～100 字，按字面包含匹配。标签按 ID 升序，点赞数按文章独立聚合。详情也可查看回收站原文。管理端不增加阅读量。
- 关键词匹配标题、摘要和 Markdown。按置顶、更新时间、ID 降序。默认查正常文章，`trash=1` 只看回收站。回收保留状态、别名、正文、关联及附件地址，只可查看、恢复或永久删除。恢复查 `restore`，恢复后要显式发布。
- 永久删除需 `delete` 和 `purge`，仅限回收站。移除正文、标签关联、点赞、评论分支，释放别名。保留媒体、分类和标签字典、审计及浏览记录，浏览记录解除文章关联。[区间文章排行](API_STATS.md#reports)不再列入这些记录，全站 PV 保留。

<a id="taxonomy"></a>

## 分类与标签

管理表格和文章编辑器共用分页接口。分类使用 `blog:category`，标签使用 `blog:tag`。详情和列表需查询权限，读取排序还需编辑权限。成功统一返回 HTTP 200。路径区分大小写。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 分类分页 | `GET /admin/categories` | `page?, pageSize?, keyword?, status?` | `Page<CategoryVO>` |
| 分类详情 | `GET /admin/categories/detail/{categoryId}` | `categoryId` | `CategoryVO` |
| 新增分类 | `POST /admin/categories/add` | `categoryName, slug, description?, sortOrder, status?` | `CategoryVO` |
| 修改分类 | `PUT /admin/categories/update/{categoryId}` | `categoryName, slug, description, sortOrder` | `CategoryVO` |
| 批量删除分类 | `POST /admin/categories/BatchDelete` | `ids` | `null` |
| 批量显隐 | `PUT /admin/categories/BatchUpdateStatus` | `ids, status` | `null` |
| 读取完整顺序 | `GET /admin/categories/sort-order` | `—` | `CategorySortVO[]` |
| 保存完整顺序 | `PUT /admin/categories/BatchUpdateSortOrder` | `ids` | `null` |
| 标签分页 | `GET /admin/tags` | `page?, pageSize?, keyword?` | `Page<TagVO>` |
| 标签详情 | `GET /admin/tags/detail/{tagId}` | `tagId` | `TagVO` |
| 新增标签 | `POST /admin/tags/add` | `tagName, slug` | `TagVO` |
| 修改标签 | `PUT /admin/tags/update/{tagId}` | `tagName, slug` | `TagVO` |
| 批量删除标签 | `POST /admin/tags/BatchDelete` | `ids` | `null` |

- 默认每页 10 条，最多 100 条。按名称进行字面包含匹配，分类按排序值、ID 升序，标签按 ID 升序。ID 和分页总数使用十进制字符串。
- 分类和标签的名称为 1～64 字，别名最多 100 位，使用英文字母、数字和分隔用的连字符。名称、别名各自在同类中唯一，重复时返回 `409 UNIQUE_CONFLICT`。
- 分类新增时默认展示。修改时须传 `description`，最多 255 字，传 `null` 清空。状态单独提交，0 隐藏、1 展示。隐藏分类不隐藏文章。
- 显隐和删除每批 1～100 个不同 ID。排序项含 `id, label, sortOrder`。重排提交含隐藏项的完整 ID 列表，数量不限于 100，缺项或重复时整批拒绝。即使相对顺序不变也从 0 连续编号，消除并列和空档。删除分类使文章变为未分类，删除标签只解除关联。

<a id="review"></a>

## 评论与留言审核

列表与对话检查 `query`。评论用 `blog:comment` 按文章作者限定，留言用 `blog:message` 且管理操作需 `ALL`。见[讨论可见性](API_BLOG.md#discussion)。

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

- 筛选含分页、`id?, userId?, status?, parentId?`。默认平铺全部层级，最新在前。`parentId` 只接受 `0`，表示仅根节点。评论列表每页最多 50 条。留言每页最多 100 条。两类列表默认每页 10 条，同一时间按 ID 倒序。留言按创建时间筛选，含 `begin`、不含 `end`，两者都传时起点须早于终点。指定 `id` 也从 `records` 取详情。
- `Review` 按所在列表区分。评论在 [OwnComment](API_BLOG.md#mine) 上增加 `author, hasChildren, replyTarget, articleAuthor, siteAuthor, siteAdmin`，`articleAuthor` 标记发言人是否为本文作者。`siteAuthor, siteAdmin` 沿用[互动展示规则](API_BLOG.md)，不能替代操作鉴权。留言采用 `OwnMessage`，发言人 ID 取 `author.userId`。后台 `rootParentId` 指对话根，公开定位页码 `page` 留空。直接父项摘要最多 120 字，`hasChildren` 包括所有审核状态。
- 后台评论保留回收站文章的标题、别名和讨论记录。按文章作者限制查询、定位、审核和删除。缺少操作权限返回 403。目标在范围外或不存在时，按 ID 筛选返回空页，指定对话或批量写入返回 404。审核和删除按整条父链重算文章可见评论数。
- `Conversation` 在 `Page<Review>` 同层增加 `root`。`records` 只含按时间、ID 升序的各层回复，`total` 不含根。每页默认 20、最多 50 条。省略 `page` 直接返回目标所在页，目标是根时取第一页。用路径 ID 在根和当前页中定位，跨页父项看 `replyTarget`，删除提示看 `hasChildren`，不要从当前页推断整串对话。
- 筛选支持 0 待审、1 通过、2 驳回。审核查 `review`，只改选中项。提交 0 返回 400，目标状态冲突返回 409。通过评论不自动通过祖先。通过留言按整批结果检查父链，可同时通过父子。仍有未通过的祖先时整批返回 409。驳回祖先会隐藏其分支，后代状态保持。重复设置相同状态不重复计数或发信。删除先核齐全部 ID，再合并重叠子树。
- 删除查 `moderate`。后台回复留言查 `review`。Android 审核和回复还须有 `query`，评论取两项范围交集，留言两项均须为 `ALL`。
- 留言的 `htmlContent` 按格式生成。纯文本转义后保留换行。Markdown 支持表格、只读任务状态（☑、☐）和自动网页链接。已有链接的标题和代码示例中的网址不自动加链接。只保留 HTTP(S) 链接，不保留图片、输入控件或事件属性。
- 后台回复须留言板开启且父链已通过，继承私密限制，以操作者署名并直接通过，无需答题。用返回的留言 ID 定位新回复。正文去首尾空白后 1～2000 字，`contentFormat` 为 0 纯文本或 1 Markdown，`notifyReply` 为 0 或 1。关闭留言板或未通过的父链返回 409，历史审核仍可用。通知见[留言回复邮件](API_BLOG.md#subscription)。回复文章评论走规划中的前台发表接口。

<a id="subscriptions"></a>

## 邮件订阅管理

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 列表与详情 | `GET /admin/subscriptions` | 分页，`id?, email?, userId?, status?` | `Page<SubscriptionRow>` |
| 激活或退订 | `PUT /admin/subscriptions/status` | `ids, status` | `null` |
| 删除记录 | `DELETE /admin/subscriptions` | `ids` | `null` |

`blog:rss` 需 `ALL`。`SubscriptionRow` 为[本人订阅](API_BLOG.md#subscription)加 `userId`。仅可设为 1 已订阅或 2 退订。激活须确认账号启用、邮箱未变且已验证，后台不代替用户确认或重复发信。

- `email` 去首尾空白转小写后按字面包含匹配，最多 254 字。支持状态 0、1、2 筛选。按订阅 ID 倒序，指定 `id` 时仍从 `records` 读取。
- 启用或退订原值重试不刷新时间。退订保留原验证时间，释放邮箱。激活刷新订阅时间并清空退订时间。待验证、未验证退订、停用账号或邮箱不符时激活返回 409，邮箱冲突返回 `409 UNIQUE_CONFLICT`。换绑和删号按[账号规则](API_SYSTEM.md#users)处理。
- 订阅、曲库操作要求后台入口和对应权限均为 `ALL`。批量变更和删除有一项不存在即整批 404。
