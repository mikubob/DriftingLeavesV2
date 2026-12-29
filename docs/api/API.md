# DriftingLeaves API

**统一前缀 `/api`**　七份业务分册共列出 175 个 HTTP 操作和 1 个 WebSocket 入口。分册表格使用相对路径，前端将请求基址设为 `/api`，调用 `/site` 时实际请求 `/api/site`。代理转发时保留完整路径。

**已接入**　[公开文章列表、详情与导航](API_BLOG.md#articles)、[验证码、邮件码、登录与退出](API_ACCESS.md#login)、[本人资料与密码](API_ACCESS.md#profile)、[网页授权和绑定管理](API_ACCESS.md#oauth)、三站[公共资料](API_SITE.md#public)、[简历经历与技能](API_SITE.md#public)、[页面浏览采集](API_STATS.md#views)、[在线票据和 WebSocket](API_STATS.md#online)、[分类和标签管理](../../README.md#taxonomy)、[权限字典](API_SYSTEM.md#permissions)、[菜单树与同级排序](API_SYSTEM.md#menus)、[角色与权限分配](API_SYSTEM.md#roles)、[后台账号管理、手机会话与强制退出](API_SYSTEM.md#users)、[操作日志查询与清理](API_SYSTEM.md#logs)、[文件库、上传、重解析与删除](API_MEDIA.md#files)、[原文件预览与公开展示图](API_MEDIA.md#read)、[站点设置、名片、社交、简历和友链后台](API_SITE.md#site)、[订阅管理](API_ADMIN.md#subscriptions)、[写作与回收站](API_ADMIN.md#articles)、[后台文章预览](API_MEDIA.md#read)、[曲库管理](API_MEDIA.md#music)、[评论与留言审核](API_ADMIN.md#review)、[工作台与待审队列](API_STATS.md#dashboard)、[访客与浏览明细](API_STATS.md#visitors)、[后台统计报表](API_STATS.md#reports)和[网页未知路由上报](API_STATS.md#views)。应用存活检查 `GET /api/health` 返回 `data.status="UP"`，独立于业务接口。

| 按业务查找 | HTTP 数 | 常用入口 |
| --- | ---: | --- |
| [账号与登录](API_ACCESS.md) | 16 | [数据库角色](API_ACCESS.md#roles) · [注册和登录](API_ACCESS.md#login) · [OAuth](API_ACCESS.md#oauth) · [资料和密码](API_ACCESS.md#profile) |
| [博客与互动](API_BLOG.md) | 25 | [文章](API_BLOG.md#articles) · [点赞](API_BLOG.md#likes) · [讨论](API_BLOG.md#discussion) · [个人记录](API_BLOG.md#mine) · [订阅](API_BLOG.md#subscription) |
| [写作与审核](API_ADMIN.md) | 33 | [编辑器](API_ADMIN.md#articles) · [分类与标签](API_ADMIN.md#taxonomy) · [对话审核](API_ADMIN.md#review) · [订阅管理](API_ADMIN.md#subscriptions) |
| [文件与音乐](API_MEDIA.md) | 18 | [上传](API_MEDIA.md#files) · [下载](API_MEDIA.md#read) · [曲库](API_MEDIA.md#music) · [音频识别](API_MEDIA.md#metadata) |
| [站点与简历](API_SITE.md) | 37 | [公开页面](API_SITE.md#public) · [配置](API_SITE.md#site) · [展示列表](API_SITE.md#catalogs) · [友链](API_SITE.md#links) |
| [工作台与统计](API_STATS.md) | 16 | [移动提醒](API_STATS.md#dashboard) · [报表](API_STATS.md#reports) · [访客](API_STATS.md#visitors) · [实时在线](API_STATS.md#online) |
| [用户与系统](API_SYSTEM.md) | 30 | [用户与设备](API_SYSTEM.md#users) · [角色授权](API_SYSTEM.md#roles) · [权限](API_SYSTEM.md#permissions) · [菜单](API_SYSTEM.md#menus) · [日志](API_SYSTEM.md#logs) |

[请求与响应](#request) · [状态码与错误处理](#status) · [通用操作](#forms) · [业务边界](#ownership)

**后端实现定位**　[包与类放置图](../architecture/README.md) · [接口和类检索](../architecture/index.html) · [表与 Mapper](../architecture/storage.md) · [开发与测试检查](../architecture/changes.md)

<a id="request"></a>

## 第一次调用

以下示例使用默认主页来源，站点设置未公开，未填写名片和社交链接。

```http
GET /api/site HTTP/1.1
Host: 127.0.0.1:5922
Origin: http://127.0.0.1:5173
```

```json
{
  "code": "OK",
  "msg": "成功",
  "data": {"site": null, "profile": null, "socials": []},
  "errors": []
}
```

JSON 接口先看 HTTP 状态。成功时 `code="OK"`，表中列出 `data` 的内容。多字段组成对象，`T[]` 直接取数组，`Page<T>` 取 `records`。空列表返回 `[]`。文件、跳转、XML 和实时消息按各自说明处理。

- **200**　默认成功。查询、登录、签发票据、编辑、点赞、删除等均使用此格式。无返回值时仍发送 JSON，`data=null`。
- **201**　创建了可独立管理的新记录，例如注册账号、新建文章、上传文件、发表评论。表中用 `201` 标注，返回新记录和 ID。发布已有草稿是修改，返回 200。

<a id="fields"></a>
<a id="forms"></a>

## 表单和列表

路径省略 `/api`，花括号表示变量，`?` 表示可省略，`—` 表示无额外参数。GET 和 DELETE 默认用查询串，其他请求默认用 JSON。Web 与 Android 使用同一组业务地址，凭据见[账号与登录](API_ACCESS.md#login)。

| 场景 | 调用方式 |
| --- | --- |
| 编辑表单 | 新增用 POST，完整编辑用 PUT。只发送表单字段。PATCH 只改提交的字段，至少一项。可空字段传 `null` 清空。一次保存全部生效或全部回滚 |
| 小列表 | 管理数组按表中声明的条件筛选。支持 `id` 时可精确选中一条，找不到返回空数组。按 `sortOrder`、ID 升序，无排序值时按 ID 升序 |
| 分页查询 | `page` 默认 1、范围 1～100000，`pageSize` 默认 10、范围 1～100，超末页返回空列表。支持 `id` 的分页接口按 ID 查询仍返回一页，记录不在范围内时不暴露数据 |
| 批量状态 | JSON 示例 `{"ids":["7","12"],"status":1}`。除另有定义外，1 表示启用或展示，0 表示停用或隐藏 |
| 删除 | [分类和标签](API_ADMIN.md#taxonomy)用 `POST …/BatchDelete` 提交 JSON 对象 `{"ids":["7"]}`。其余按查询串删除的接口，单条用 `?ids=7`，多条用 `?ids=7,12`。显式路径 ID 见各分册。[清除密码](API_ACCESS.md#profile)使用 DELETE 和 JSON 请求体 |
| 读取顺序 | 分类调用 `GET /admin/categories/sort-order`。社交、技能和菜单复用未筛选列表或树。曲库、经历、友链仅打开排序时调用 `GET …/order`，返回 `OrderItem[]`，每项仅 `id, label, sortOrder`，按排序值、ID 升序，包含隐藏项 |
| 保存顺序 | 分类用 `PUT /admin/categories/BatchUpdateSortOrder`，其他资源用 `PUT …/order`。提交完整有序 `ids`，菜单限同一父级。每项恰好一次，缺项、重复或多项均不写入，成功后从 0 重排。不要拿当前分页或筛选结果覆盖整组 |
| 批量边界 | 除完整排序外，`ids` 为 1～100 个不同 ID。查询参数可写成 `?ids=7,12` 或 `?ids=7&ids=12`。空项、前导零、重复或超出 `Long` 正整数范围时返回 400。先核对整批目标及权限。分类、标签、菜单、权限、角色、账号、社交链接、经历、技能和友链批量删除时，若校验后有目标被其他请求删除，返回 404 并回滚本次写入。文件删除按项报告 |

- **JSON 字段**　请求体只接受声明的字段。状态和排序值使用整数，不能传小数、布尔值或带引号的数字。ID 用十进制字符串。部分更新省略字段时保留原值，只有允许清空的字段才能传 `null`。授权列表传 `[]` 表示清空对应关联。
- **编辑和启停**　编辑账号、角色、权限、菜单、社交链接、经历、技能、友链、文章或曲目时，若目标在校验后、更新前已删除，返回 `404 NOT_FOUND`。这些资源、订阅和分类的批量状态操作发现缺项时整批回滚。重复保存原值或重复设置相同状态可成功。
- **并发编辑**　完整排序会核对当前可见的 ID 集合，包含隐藏项。集合不符时重新读取列表再提交。同一批 ID 的重排和同一行的编辑没有版本校验，后一次保存可能覆盖前一次。
- **类型**　除单独说明的会话摘要等字段外，ID 是无前导零的正整数十进制字符串，响应中的 ID 列表逐项遵循相同规则。计数、字节数、`total` 和 `totalPages` 也是十进制字符串。页码、每页条数、音频时长、排序值、状态和 0/1 开关为整数。`liked, isOwn, replyable, hasChildren, canReview, articleAuthor, siteAuthor, siteAdmin, secret, recorded, hasPassword, publicImage` 为布尔值。
- **时间**　维护时间指 `createTime, updateTime`。日期时间字段和查询参数使用[全局配置](../../README.md#时间处理)的本地时间，默认时区 `Asia/Shanghai`、格式 `yyyy-MM-dd HH:mm`，如 `2026-10-29 10:00`，不带时区后缀。日期默认用 `yyyy-MM-dd`，时间默认用 `HH:mm:ss`。简历、建站日期和统计筛选都使用全局日期格式。报表的统计日和月份仍按 UTC 划分，友链限额按上海自然日。
- **链接**　`slug` 由英文字母、数字组成，可用单个连字符连接词段，同类唯一且区分大小写。外链为 HTTP(S) 绝对地址，最多 2048 字符。本站附件地址见[文件读取](API_MEDIA.md#read)。[文章详情](API_BLOG.md#articles)返回 Markdown 原文。服务端生成的[留言](API_ADMIN.md#review)与[简历](API_SITE.md#public)展示 HTML 分别按白名单过滤。

<a id="ownership"></a>

## 业务边界

| 场景 | 负责决定的模块 | 调用方直接使用的结果 |
| --- | --- | --- |
| 登录、管理账号、分配权限 | 认证处理登录方式与会话，授权读取角色和菜单，用户管理负责资料、角色关联、启停和删号清理 | 当前身份由会话提供。授权检查无需再调用用户管理流程 |
| 阅读与点赞 | 公开正文和阅读量归文章，个人点赞状态归互动，访问统计单独采集 | 换号只刷新个人状态，不再加载正文或重复统计浏览 |
| 发布文章 | 文章模块一次校验正文、权限、关联和状态。保存附件地址时核对文件用途和访问范围 | 保存后的完整文章。邮件、审计和缓存刷新不要求页面追加请求 |
| 评论与留言 | 共用父链遍历和回复定位。文章决定是否开放评论，评论按文章归属审核。留言独立处理私密范围、审核与回复通知 | 仅返回当前人可看的内容、计数和回复对象 |
| 移动待审 | 工作台负责提醒和预览，评论、留言各自校验归属、审核和删除 | 通过发言 ID 定位对话，队列不另设审核写入口 |
| 编辑音乐 | 文件模块识别音频，曲库合并默认值和手改值 | Web 和 Android 只记录手改项，显示保存后的生效值 |

## 权限

所有 `/admin` 操作先查后台入口，再查对应权限。读取本人互动、友链申请及订阅需博客会话。文档给出权限组时，读取、新增、编辑、删除默认依次使用 `:query, :create, :update, :delete`，状态与排序默认用 `:update`。专用的排序读取同时查 `:query` 和 `:update`。审核、发布、授权等专门操作按各节标注。权限范围、菜单和角色按请求读取[数据库授权](API_ACCESS.md#roles)。撤权提交后，新请求按有效会话和已提交授权判断。已通过鉴权的请求可能继续完成，详见[并发处理指南](../write-concurrency.md)。`admin` 终端与路径不要求同名角色。操作权限码为接口契约，角色名称和 ID 不参与放行。内置权限防删、恢复管理和注册候选的限制见[授权策略](../architecture/storage.md#authorization-policy)。

<a id="status"></a>

## 状态码与错误处理

请求失败使用 4xx 或 5xx，`data=null`。前端按 HTTP 状态处理通用问题，只有需要不同操作时才判断 `code`。`msg` 用于展示，`errors` 中的 `field, message` 用于标记输入项。

```json
{"code":"VALIDATION_ERROR","msg":"请检查输入","data":null,"errors":[{"field":"status","message":"审核仅支持通过或驳回"}]}
```

| HTTP | 含义与处理 |
| --- | --- |
| 400 | 缺少必填项、格式或取值错误、表单验证码无效。修正输入 |
| 401 | 登录凭据错误时在登录页提示。受保护接口缺少有效会话时重新登录 |
| 403 | 已登录但无权、账号停用、来源被拒或封禁。保留当前会话，仅 `REAUTH_REQUIRED` 需要再次验证身份 |
| 404 | 路径指向的资源不存在或当前人不可见。列表筛选无匹配仍返回 200 和空结果 |
| 409 | 输入合法，但与当前数据冲突，如别名重复、存在引用、账号切换或状态不允许。核对当前状态后再操作 |
| 413 / 415 / 416 | 分别表示请求过大、媒体类型不支持、文件读取范围无法满足 |
| 429 | 请求频率或当日次数超限，按 `Retry-After` 指定的秒数等待 |
| 500 / 503 | 分别表示未预期的服务端错误、服务暂时不可用。写入结果不明时先核对记录，避免重复创建 |

[文件批量删除](API_MEDIA.md#files)逐项报告结果。[订阅申请](API_BLOG.md#subscription)分别说明保存和发信结果。两者都不能仅凭 200 提示全部成功。
