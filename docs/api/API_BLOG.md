# 博客与读者互动

[总览](API.md) · [阅读](#articles) · [点赞](#likes) · [评论和留言](#discussion) · [个人记录](#mine) · [邮件与 RSS](#subscription) · [友链](API_SITE.md#links) · [音乐](API_MEDIA.md#music) · [统计](API_STATS.md#views)

已接入[文章列表、详情和导航](#articles)。归档、作者、热门榜、互动、本人订阅与邮件票据仍在规划中。[后台订阅](API_ADMIN.md#subscriptions)、[文章首发通知](API_ADMIN.md#articles)、[后台审核与回复](API_ADMIN.md#review)及留言通知已接入。

[访问采集与未知路由上报](API_STATS.md#views)已接入。博客网页只对前端未匹配的路由上报，文章或文件不存在的业务 404 不上报。公开汇总 `GET /blog/statistics` 仍在规划中。

游客可阅读公开页面。点赞、发言和 `/me` 下的本人操作须登录并具备相应权限。

<a id="articles"></a>

## 阅读、搜索和归档

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 首页与检索 | `GET /blog/articles` | 分页，`keyword?, categoryId?, category?, tagId?, tag?, authorId?, month?` | `Page<Article>` |
| 阅读文章 | `GET /blog/articles/{slug}` | — | `PublicDetail` |
| 分类和标签导航 | `GET /blog/navigation` | — | `categories, tags` |
| 月份归档 | `GET /blog/archives` | 分页 | `Page<{month,articleCount}>` |
| 作者列表或个人页 | `GET /blog/authors` | 分页，`userId?` | `Page<Author>` |
| 热门榜 | `GET /blog/article-rankings` | `period?, metric?, limit?` | `HotArticle[]` |

**访问方式**　列表、详情和导航无需登录，不读取会话。跨域 GET 只允许博客站来源，响应禁止缓存。成功读取详情时 `viewCount` 包含本次阅读，列表、导航、HEAD 探测和 [PV 采集](API_STATS.md#views)不增加阅读量。

**公开条件**　已发布、可见性公开、未回收且已到首次发布时间。详情、列表、作者、导航、推荐、榜单、互动、[文章附件](API_MEDIA.md#files)、RSS 和地图使用同一判断。非公开文章的前台详情、互动和附件返回 404，管理员预览使用后台。

- 列表按置顶、发布时间、ID 降序。关键词匹配标题、摘要或 Markdown 原文，条件取交集。支持 `category`、`tag` 传别名代替对应 ID，同一维度二选一。`month` 为 `yyyy-MM`，按首次发布时间筛选，归档从新到旧。
- `Article` 含 `articleId, title, slug, summary, coverUrl, author, category, tags, articleType, originalUrl, isTop, allowComment, viewCount, likeCount, commentCount, publishTime, createTime, updateTime`。署名为 [PublicUser](API_ACCESS.md#login)。分类含 `categoryId, categoryName, slug, description, sortOrder`，标签含 `tagId, tagName, slug`。隐藏或缺失分类返回 `null`。筛选隐藏分类返回空页。
- `categories` 和 `tags` 为上述两类完整公开数组，另含 `articleCount`，按别名在数组中定位详情，隐藏或不存在的项不返回。`Author` 在署名上增加 `intro, articleCount, lastPublishTime`。只统计公开文章，至少一篇才列为作者，按文章数降序、用户 ID 升序。
- `PublicDetail` 增加 `markdownContent, wordCount, readingMinutes, prevArticle, nextArticle, relatedArticles`。正文仅返回 Markdown 原文，不提供 `htmlContent`。每个汉字或连续英文数字词计一字。标题、表格单元格、任务正文、行内代码和可见链接标题参与统计。忽略任务勾选等标记、链接地址、裸网址、邮箱、围栏及缩进代码块。每分钟 300 字，向上取整且至少 1 分钟。`wordCount` 为十进制字符串，`readingMinutes` 为整数。按首次发布时间和 ID 升序，`prevArticle` 为前一篇，`nextArticle` 为后一篇，缺失为 `null`。推荐同一展示分类最新的其他文章，最多 6 篇。上下篇和推荐均返回 `articleId, title, slug`。
- 榜单 `period=site/month` 对应全站或本月首次发布，`metric=view/like` 按累计阅读或点赞排序，默认全站阅读榜，`limit` 默认 5、范围 1～20。`HotArticle` 含 `articleId, title, slug, summary, coverUrl, viewCount, likeCount, hotValue, publishTime`。后台区间排行见[报表](API_STATS.md#reports)。

<a id="likes"></a>

## 点赞

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 查询本人点赞状态 | `GET /blog/articles/{articleId}/like` | — | `liked, likeCount` |
| 设置本人点赞 | `PUT /blog/articles/{articleId}/like` | `{"liked":true}` 或 `{"liked":false}` | `liked, likeCount` |
| 我的点赞 | `GET /me/likes` | 分页 | `Page<{article,likedAt}>` |

- 公开详情仅含 `likeCount`。登录或切换账号后单查本人状态，不增加阅读量。即使未点赞也返回 `liked=false` 和当前总数。状态和本人列表只需博客登录，不得跨账号复用。个人列表按点赞时间倒序，仅展示仍公开的文章。
- 设置点赞才查 `blog:article:like`。每个账号对同一文章最多一条，重复提交同值不改变计数。直接用写入结果更新按钮，结果不明时只重查状态。

<a id="discussion"></a>

## 评论、留言与多层回复

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 看文章评论 | `GET /blog/articles/{articleId}/comments` | 分页，`parentId?` | `Page<Comment>` |
| 评论或回复 | `POST /blog/articles/{articleId}/comments` | `content, parentId?` | 201 · `OwnComment` |
| 看留言板 | `GET /blog/messages` | 分页，`parentId?` | `Page<Message>` |
| 留言或回复 | `POST /blog/messages` | `content, contentFormat, isSecret, notifyReply, parentId?` | 201 · `OwnMessage` |

**展开对话**　不传 `parentId` 读取根，评论从新到旧，留言从旧到新。传任意节点 ID，按时间、ID 升序分页返回它的所有可见后代。每页最多 50 条。界面可平铺显示，保留每一层真实回复对象。

```http
GET /api/blog/articles/7/comments?parentId=31&page=1 HTTP/1.1
```

例如 42 回复 31，56 又回复 42。展开 31 一次可看到 42、56，56 的 `parentId` 仍为 42。继续回复 56 时，向这篇文章的评论地址提交下方内容和[数学验证码](API_ACCESS.md#login)。

```json
{"parentId":"56","content":"谢谢补充，这个方法解决了问题。"}
```

- `Comment` 含 `commentId, articleId, parentId, author, content, status, replyCount, replyTarget, replyable, siteAuthor, siteAdmin, location, userAgentOs, userAgentBrowser, createTime, updateTime`。`replyTarget` 为直接被回复者昵称和最多 120 字摘要 `{nickname,content}`，根节点为 `null`。`author` 为公开署名。后台已按有效授权展示两项标记。`siteAuthor` 表示发言人有文章发布权限，`siteAdmin` 表示后台入口及对应互动的审核权限均为全站范围。标记仅供展示。`replyCount` 统计所有可见后代，`replyable` 表示该节点是否可回复。
- `Message` 使用 `messageId` 代替 `commentId, articleId`，增加 `isOwn, contentFormat, htmlContent, isSecret`。格式 0 纯文本、1 Markdown，展示规则见[后台留言](API_ADMIN.md#review)。`isSecret=1` 为悄悄话，`notifyReply=1` 请求回复邮件。公开端不返回他人的通知选择。
- 正文去首尾空白后 1～2000 字，评论限纯文本。身份由会话确定。两类分别使用 `blog:comment` 与 `blog:message` 权限组，发表均需相应 `create` 权限、数学验证码与站点开关。文章还须允许评论。关闭发表时新增及回复返回 409，历史记录仍按原规则读取和审核。发表后不可改写正文或移动。

### 哪些回复可见

| 情况 | 处理 |
| --- | --- |
| 审核 | 0 待审、1 通过、2 驳回。规划中，仍须有发表权限。按对应的 `blog:comment:review` 或 `blog:message:review` 全站权限免审，评论另允许具有文章发布权限且确为本文作者者免审。其余按各自[站点开关](API_SITE.md#site)判断 |
| 读取 | 从根到目标每层都须已通过或由本人发表。仅本人能在前台看到自己的待审或驳回项。总数、摘要、回复数与列表按同一范围计算 |
| 回复 | 必须在同一文章或同一留言板，目标与全部祖先都已通过。不可见返回 404，可见但不可回复返回 409 |
| 悄悄话 | 分支首个私密节点的作者为接收人。每个私密节点仅向接收人和该节点作者开放，且须通过整条父链检查。回复继承私密，审核通过不能转公开。管理查看走[后台审核](API_ADMIN.md#review) |

<a id="mine"></a>

## 我的发言

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 我的评论 | `GET /me/comments` | 分页，`articleId?, status?` | `Page<OwnComment>` |
| 删除本人评论分支 | `DELETE /me/comments/{commentId}` | — | `null` |
| 我的留言 | `GET /me/messages` | 分页，`status?` | `Page<OwnMessage>` |
| 删除本人留言分支 | `DELETE /me/messages/{messageId}` | — | `null` |

- `OwnComment` 含 `commentId, articleId, articleTitle, articleSlug, userId, parentId, content, status, createTime, updateTime, location, userAgentOs, userAgentBrowser, rootParentId, page`。每页最多 50 条。非公开文章不披露标题与别名。
- `OwnMessage` 采用 `Message` 字段，去掉 `replyCount, replyable`，增加 `hasChildren, notifyReply, rootParentId, page`。发言人 ID 取 `author.userId`。
- 从个人列表跳回原文时用 `rootParentId, page` 定位，按每页 10 条根记录计算。无法定位时 `page=null`。

**删除会移除整条分支，包括他人的回复。** 本人删除须有 `deleteOwn` 权限且是所选节点的作者。后台可多选，先核对每个目标再合并重叠分支。保留祖先与同级发言，更新公开计数。

<a id="subscription"></a>

## RSS、站点地图与邮件订阅

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| RSS 2.0 | `GET /blog/rss.xml` | — | XML |
| 地图或子图 | `GET /blog/sitemap.xml` | `page?` | XML |
| 当前订阅 | `GET /me/subscription` | — | `Subscription` 或 `null` |
| 申请或重发确认信 | `PUT /me/subscription` | `email` | `Subscription` 加 `confirmationSent` |
| 本人退订 | `DELETE /me/subscription` | — | `null` |
| 打开邮件确认链接 | `GET /blog/subscriptions/confirm` | `ticket` | `Subscription` |
| 页面提交确认 | `POST /blog/subscriptions/confirm` | `ticket` | `Subscription` |
| 凭邮件票据退订 | `POST /blog/subscriptions/unsubscribe` | `ticket` | `null` |

RSS 独立展示最近发布的 20 篇公开文章。地图单文件上限 50000 条 URL、50 MiB，超限返回索引，子图按页读取。`Subscription` 含 `subscriptionId, email, status, verifiedAt, subscribeTime, unsubscribeTime` 和维护时间。

- 申请和重发查 `blog:rss:subscribe`，本人退订查 `blog:rss:unsubscribe`。每人一条，邮箱须与当前账号一致。0 待验证和 1 已订阅占用邮箱，2 退订释放。同地址已激活不重复发信。
- 申请保存成功返回 200。`confirmationSent` 是本次确认信是否已由邮件服务受理的布尔值。待验证且为 `false` 时提示“申请已保存，确认信发送失败”，允许重发。已订阅时该值为 `false`，无需操作。
- 邮件链接无需登录。确认票据 24 小时内单次有效，GET 和 POST 任选其一。退订票据有效 30 天，重复退订结果相同。重发确认以最新申请为准，账号停用、邮箱变更或订阅失效后不能用旧票据重新激活。
- [本人换绑](API_ACCESS.md#profile)和[后台换绑](API_SYSTEM.md#users)已接入旧地址退订。待验证或有效订阅转为 2，清除验证时间并记录退订时间。后续确认须匹配最新申请、当前账号邮箱和待验证状态，换回原邮箱也须重新申请。
- 文章仅在首次发布且当时公开时通知有效订阅者。提交后异步复核文章仍公开、账号启用、已验证且当前邮箱一致、订阅仍有效。每个地址单独发送，投递失败不回滚文章。私密改公开、下架重发或恢复后重发均不补发。
- 后台回复或审核使回复实际变为通过后，提交成功才异步复查并通知直接父留言的作者。父留言须开启 `notifyReply`、有已确认的有效订阅且能看到整条分支。账号须启用且当前邮箱与已验证订阅一致。自己回复自己、重复通过和回滚都不发信。邮件只引导登录查看，不附私密原文，投递失败不回滚内容。
