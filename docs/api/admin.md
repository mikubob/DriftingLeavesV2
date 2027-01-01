# DriftingLeaves Admin 后台接口设计

管理员[创建账号](#users-add)并[分配作者角色](#user-roles)。作者[新建文章](#article-add)并送审，管理员在原管理页[审核文章](#article-review)和[审核回复](#comments-review)。

[1. 后台登录与导航](#auth)　[2. 用户与角色分配](#users)　[3. 角色与授权](#roles)　[4. 动作权限](#permissions)　[5. 菜单管理](#menus)　[6. 分类管理](#categories)　[7. 标签管理](#tags)　[8. 文章管理、审核与回收站](#articles)　[9. 评论管理](#comments)　[10. 留言管理](#messages)　[11. 友链与分组](#links)　[12. 站点设置与站长资料](#site)　[13. 社交链接](#social-links)　[14. 订阅管理](#subscriptions)　[15. CV 经历类型与经历](#experiences)　[16. CV 技能分组与技能](#skills)　[17. 分站统计与访问记录](#traffic)　[18. 访客与 IP 封禁](#visitors)　[19. 登录日志](#login-logs)　[20. 操作日志](#operation-logs)　[21. 业务图片上传](#images)　[22. 文件管理](#files)

**调用约定**

- 请求路径已含基址 `/api`。HTTP 接口使用请求头 `Authorization: Bearer <token>` 携带后台令牌。[在线人数订阅](#online)在 WebSocket 首条消息中认证。除登录和退出外，所有后台接口还要求 `admin:access`。HTTP 接口缺少有效后台令牌或使用博客令牌返回 401，权限不足返回 403。
- HTTP 接口统一返回 `code`、`msg`、`data`。HTTP 状态与 `code` 相同。200 成功，400 参数错误，401 未登录或凭据失效，403 无权访问，404 未找到，409 数据冲突，429 请求过于频繁，500 服务异常。
- HTTP 业务接口响应携带 `Cache-Control: no-store`，浏览器和代理不得缓存。
- 业务 ID 为正整数，后端使用 `Long`，前端使用 `number`。JSON 中的 ID 和 ID 数组元素均不加引号，可空 ID 保留 `null`。访客记录 `visitorId` 是数字，浏览器 UUID `visitorKey` 是字符串。操作日志 `targetId` 可能保存 IP，即使内容是数字也返回字符串。
- 数量、大小和状态使用 JSON 数字。枚举只接受表中列出的值。超过 `9007199254740991` 的整数在 JavaScript 中可能丢失精度。
- 必填文本去除首尾空白后不能为空。密码、验证码和授权票据按原值校验。参数格式错误、超长或超出范围返回 400。
- 跨域请求须来自允许的站点。按需携带 `Authorization`、`Content-Type`、`Accept`。
- 日期时间统一使用北京时间，精确到秒，格式为 `yyyy-MM-dd HH:mm:ss`。纯日期格式为 `yyyy-MM-dd`。查询参数中的空格编码为 `%20`。
- 分页传正整数 `pageNum`、`pageSize`，默认 1、10。`pageSize` 最大为 100，超出返回 400。`data.total` 为总条数，`data.rows` 为本页数组，空页返回 `[]`。
- 新增通常返回 ID，修改和删除成功返回 `data: null`。PUT 提交对应表单的完整内容。可空字段传 `null` 清除，允许清空的列表传 `[]`。关键字去除首尾空白，空串按未筛选处理，最多 100 个字符。
- 用户、角色、动作权限、分类、标签、文章、评论、留言、友链、经历、技能、社交链接、订阅和文件列表按关键字原文做包含匹配。百分号、下划线和反斜杠均按普通字符处理。前端只做 URL 编码，例如查找含下划线的用户名传 `keyword=_`，查找含百分号的文件名传 `keyword=%25`。
- 响应表中的“非必须”允许值为空。嵌套行属于上一级对象或数组元素。

**失败样例**

```json
{
  "code": 403,
  "msg": "没有审核文章的权限",
  "data": null
}
```

<a id="auth"></a>
## 1. 后台登录与导航

后台和[博客](./blog.md#auth)共用账号和角色权限，分别登录、查询本人信息和退出。两端令牌不能互用。这里以作者登录后台为例。所有账号均为虚构样例，初始化脚本没有预置用户或密码。

| 初始角色 | 菜单节点 | 权限项 | 使用范围 |
| --- | --- | --- | --- |
| ADMIN 管理员 | 26 | 145 | 按实际授权管理全站 |
| AUTHOR 作者 | 4 | 12 | 后台首页、内容管理、文章管理、评论管理 |
| USER 普通用户 | 0 | 0 | 仅前台 |

账号可有多个角色。合并启用角色的有效授权并去重，菜单和操作权限分开计算。兼有全站和本人权限时，该动作可处理全站数据。仅有本人权限时，单条、搜索和批量操作都按登录用户限定归属。

浏览和搜索共用同一个 GET 接口和列表权限。筛选条件不改变可访问的数据范围。忽略仅含空白的筛选条件。`admin:access` 只控制后台入口，具体动作以启用角色授予的权限码为准。

预置角色和自定义角色遵循相同的 RBAC 规则。`ADMIN` 只在初始化时获得全部菜单和权限，新增项需要手动授权。编辑、停用或删除 `USER` 时注意，新用户注册依赖标识为 `USER` 的启用角色。

具有相应权限时可停用、删除本人或最后一个用户，也可清空自己的角色、菜单或权限。停用和删除账号会注销两端会话。仅撤销后台入口时，原后台令牌从下一次访问受保护接口起返回 403，博客会话不受影响。若无人能恢复授权，需通过数据库处理。

<a id="concurrency"></a>
**并发操作约定**

项目按单管理员、低并发场景设计，接受下列操作交错执行时产生的低概率风险。每个请求独立校验。若双方在对方写入前都已通过校验，两个请求可能都返回 200，前端不会收到额外的冲突提示。

| 同时进行的操作 | 可能出现的结果 |
| --- | --- |
| 删除 USER 角色与邮箱注册或第三方首次登录 | 新账号关联了已删除的角色 |
| 删除账号与绑定第三方平台 | 已删除账号仍有平台绑定记录 |
| 删除文章评论或留言与提交回复 | 回复可能随讨论一并删除，也可能留下找不到上级的孤立回复 |
| 删除分类、标签与保存文章 | 文章仍引用已删除的分类或标签 |
| 删除友链分组、经历类型、技能分组与保存对应条目 | 新增或编辑的条目可能仍引用已删除的分组或类型 |

若校验时已发现目标缺失、无权操作或状态冲突，按各接口约定返回错误。批量写入的事务规则仍然生效。账号登录方式的并发限制见[博客个人中心](blog.md#account)。

**批量操作**

- `ids` 和排序 `items` 每次提交 1～100 项。非法 ID、空数组、超过上限或排序 ID 重复返回 400。普通 ID 列表去重后处理，排序只更新提交的项。批量显隐提交 `ids` 和 `isVisible`，0 隐藏，1 显示。
- 全量覆盖的 `roleIds`、`menuIds`、`permissionIds`、`tagIds` 必须传数组，去重保存，允许 `[]` 清空。它们不受批量操作的 100 项上限限制。
- 普通删除跳过不存在的记录。其他操作缺少目标或关联项返回 404，越权返回 403，状态冲突返回 409。数据库批量写入整批成功或整批回滚。[文件删除](#files-delete)按文件逐项处理，可用原列表重试。

[1.1 登录后台](#login) · [1.2 查询当前账号与权限](#me) · [1.3 查询本人的路由菜单树](#routes) · [1.4 退出后台](#logout)

<a id="login"></a>
### 1.1 登录后台

#### 1.1.1 基本信息

> 请求路径：/api/admin/auth/login
>
> 请求方式：POST
>
> 接口描述：使用用户名或已验证邮箱及本站密码登录。账号启用且具备 `admin:access` 时才签发后台令牌。
>
> 访问权限：公开提交，进入后台需 `admin:access`

后台仅支持密码登录。服务端记录登录入口 `ADMIN` 和认证结果，成功后更新最近登录时间、IP 和所在地。同一 IP 每 60 秒最多请求 10 次，与博客分开计数。账号匹配和密码约束与 [Blog 登录](./blog.md#login)一致。后台创建、修改账号也遵循[用户名规则](./blog.md#register)。

#### 1.1.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| account | string | 必须 | 用户名或已验证邮箱，去除首尾空白，含 @ 时只按邮箱查询 |
| password | string | 必须 | 本站密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
POST /api/admin/auth/login
```

```json
{
  "account": "ye",
  "password": "<password>"
}
```

#### 1.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- token | string | 必须 | 后台令牌，仅用于管理端 |
| \|- expiresIn | number | 必须 | 令牌剩余有效秒数，以实际返回为准 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "token": "<token>",
    "expiresIn": 7200
  }
}
```

**常见错误**　400 参数格式或长度错误，401 账号或密码错误，403 账号停用或无后台访问权，429 登录过于频繁。

<a id="me"></a>
### 1.2 查询当前账号与权限

#### 1.2.1 基本信息

> 请求路径：/api/admin/me
>
> 请求方式：GET
>
> 接口描述：读取当前用户及有效权限。页面根据 permissions 显示按钮，后端按同一权限码校验。
>
> 访问权限：后台登录且具备 `admin:access`

#### 1.2.2 请求参数

无

请求参数样例：

```http
GET /api/admin/me
```

#### 1.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 用户 ID |
| \|- username | string | 必须 | 用户名 |
| \|- nickname | string | 必须 | 昵称 |
| \|- email | string | 非必须 | 当前绑定邮箱 |
| \|- emailVerifiedTime | string | 非必须 | 当前邮箱验证时间，未验证为空 |
| \|- avatar | string | 非必须 | 头像签名地址，有效期 1 小时，图片响应禁止缓存，示例省略签名参数 |
| \|- intro | string | 非必须 | 个人简介 |
| \|- hasPassword | number | 必须 | 是否设置了本站密码，1 是，0 否 |
| \|- sources | string[] | 必须 | 已绑定平台，可同时绑定 GITHUB 和 GITEE |
| \|- roles | string[] | 必须 | 已启用的角色标识 |
| \|- permissions | string[] | 必须 | 有效权限码，按角色合并去重 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 12,
    "username": "ye",
    "nickname": "叶舟",
    "email": "ye@example.com",
    "emailVerifiedTime": "2026-05-16 09:00:00",
    "avatar": "https://img.example.com/avatar/ye.webp",
    "intro": "记录河岸的四季。",
    "hasPassword": 1,
    "sources": [],
    "roles": [
      "AUTHOR"
    ],
    "permissions": [
      "admin:access",
      "blog:article:list:own",
      "blog:article:details:own",
      "blog:article:add",
      "blog:article:options",
      "blog:article:update:own",
      "blog:article:submit",
      "blog:article:trash:own",
      "blog:article:restore:own",
      "blog:comment:list:own",
      "blog:comment:reply:own",
      "blog:comment:progress:own"
    ]
  }
}
```

**常见错误**　401 后台令牌缺失、无效或来自博客端，403 无后台访问权限。

<a id="routes"></a>
### 1.3 查询本人的路由菜单树

#### 1.3.1 基本信息

> 请求路径：/api/admin/routes
>
> 请求方式：GET
>
> 接口描述：按有效角色菜单授权返回启用的节点，子节点按同级顺序、ID 升序。
>
> 访问权限：`admin:access`

父菜单停用或未获授权时，整条分支不返回。隐藏项仍可用于页面跳转，前端按隐藏标记控制导航和面包屑。隐藏菜单不会撤销动作权限。完整管理树见[菜单管理](#menus)。

#### 1.3.2 请求参数

无

请求参数样例：

```http
GET /api/admin/routes
```

#### 1.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 导航树，示例为作者初始的全部四个节点 |
| \|- id | number | 必须 | 菜单 ID |
| \|- title | string | 必须 | 菜单标题 |
| \|- icon | string | 非必须 | 图标名 |
| \|- path | string | 必须 | 前端路由路径 |
| \|- component | string | 非必须 | 页面组件。目录用 RouteView，内嵌页用 Iframe |
| \|- redirect | string | 非必须 | 重定向路径 |
| \|- affix | number | 必须 | 是否固定页签，1 是，0 否 |
| \|- parentId | number | 非必须 | 父菜单 ID，顶层为空 |
| \|- name | string | 非必须 | 路由名，用于缓存和跳转 |
| \|- hideInMenu | number | 必须 | 是否隐藏导航项，1 是，0 否 |
| \|- url | string | 非必须 | 内嵌页或外链的 HTTP(S) 网址 |
| \|- hideInBreadcrumb | number | 必须 | 是否隐藏面包屑，1 是，0 否 |
| \|- hideChildrenInMenu | number | 必须 | 是否隐藏子菜单，1 是，0 否 |
| \|- keepAlive | number | 必须 | 是否缓存页面，1 是，0 否 |
| \|- target | string | 非必须 | 外链打开方式，如 _blank、_self、_parent |
| \|- orderNum | number | 必须 | 同级显示顺序 |
| \|- isDisable | number | 必须 | 0 启用，1 禁用 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- children | object[] | 必须 | 子节点，字段与当前节点相同 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 1,
      "title": "后台首页",
      "icon": "HomeOutlined",
      "path": "/dashboard",
      "component": "/dashboard",
      "redirect": null,
      "affix": 0,
      "parentId": null,
      "name": "Dashboard",
      "hideInMenu": 0,
      "url": null,
      "hideInBreadcrumb": 1,
      "hideChildrenInMenu": 0,
      "keepAlive": 1,
      "target": null,
      "orderNum": 1,
      "isDisable": 0,
      "createTime": "2026-05-16 09:00:00",
      "updateTime": "2026-05-18 10:30:00",
      "children": []
    },
    {
      "id": 3,
      "title": "内容管理",
      "icon": "FolderOutlined",
      "path": "/content",
      "component": "RouteView",
      "redirect": "/content/article",
      "affix": 0,
      "parentId": null,
      "name": "Content",
      "hideInMenu": 0,
      "url": null,
      "hideInBreadcrumb": 0,
      "hideChildrenInMenu": 0,
      "keepAlive": 1,
      "target": null,
      "orderNum": 3,
      "isDisable": 0,
      "createTime": "2026-05-16 09:00:00",
      "updateTime": "2026-05-18 10:30:00",
      "children": [
        {
          "id": 31,
          "title": "文章管理",
          "icon": "FileTextOutlined",
          "path": "/content/article",
          "component": "/content/article",
          "redirect": null,
          "affix": 0,
          "parentId": 3,
          "name": "ContentArticle",
          "hideInMenu": 0,
          "url": null,
          "hideInBreadcrumb": 0,
          "hideChildrenInMenu": 0,
          "keepAlive": 1,
          "target": null,
          "orderNum": 1,
          "isDisable": 0,
          "createTime": "2026-05-16 09:00:00",
          "updateTime": "2026-05-18 10:30:00",
          "children": []
        },
        {
          "id": 32,
          "title": "评论管理",
          "icon": "CommentOutlined",
          "path": "/content/comment",
          "component": "/content/comment",
          "redirect": null,
          "affix": 0,
          "parentId": 3,
          "name": "ContentComment",
          "hideInMenu": 0,
          "url": null,
          "hideInBreadcrumb": 0,
          "hideChildrenInMenu": 0,
          "keepAlive": 1,
          "target": null,
          "orderNum": 2,
          "isDisable": 0,
          "createTime": "2026-05-16 09:00:00",
          "updateTime": "2026-05-18 10:30:00",
          "children": []
        }
      ]
    }
  ]
}
```

**常见错误**　403 当前账号无后台访问权。

<a id="logout"></a>
### 1.4 退出后台

#### 1.4.1 基本信息

> 请求路径：/api/admin/auth/logout
>
> 请求方式：POST
>
> 接口描述：仅注销当前后台令牌，清空本地用户、路由和权限。博客会话保持有效。
>
> 访问权限：持有有效后台令牌，无需 `admin:access`

#### 1.4.2 请求参数

无

请求参数样例：

```http
POST /api/admin/auth/logout
```

#### 1.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　401 当前会话已失效。

<a id="users"></a>
## 2. 用户与角色分配

用户资料和角色分开保存。用户名和非空邮箱分别按不区分大小写的方式判重。列表和详情不返回密码或密码哈希。头像字段保存对象键，`avatarUrl` 是一小时有效的签名地址。文件删除后保留原键，预览地址返回 `null`。

[2.1 查询与搜索用户](#users-list) · [2.2 查询用户详情](#users-detail) · [2.3 新增用户](#users-add) · [2.4 编辑用户](#users-edit) · [2.5 启停用户](#users-status) · [2.6 删除用户](#users-delete) · [2.7 分配或撤销用户角色](#user-roles)

<a id="users-list"></a>
### 2.1 查询与搜索用户

#### 2.1.1 基本信息

> 请求路径：/api/admin/users
>
> 请求方式：GET
>
> 接口描述：按用户 ID 倒序分页。关键字、状态和角色条件同时生效，角色筛选包含停用角色。
>
> 访问权限：`system:user:list`

#### 2.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 用户名、昵称或邮箱，按原文匹配子串，最多 100 个字符 |
| status | number | 非必须 | 1 启用，0 禁用 |
| roleId | number | 非必须 | 角色 ID |

请求参数样例：

```http
GET /api/admin/users?pageNum=1&pageSize=10&keyword=ye&status=1&roleId=2
```

#### 2.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 用户 ID |
| \|- \|- username | string | 必须 | 用户名 |
| \|- \|- nickname | string | 必须 | 昵称 |
| \|- \|- email | string | 非必须 | 当前绑定邮箱 |
| \|- \|- avatar | string | 非必须 | 头像对象键 |
| \|- \|- avatarUrl | string | 非必须 | 头像预览地址 |
| \|- \|- intro | string | 非必须 | 个人简介 |
| \|- \|- emailVerifiedTime | string | 非必须 | 当前邮箱的验证时间，未验证时为空 |
| \|- \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- \|- lastLoginTime | string | 非必须 | 最近成功登录时间 |
| \|- \|- lastLoginIp | string | 非必须 | 最近登录 IP |
| \|- \|- lastLoginLocation | string | 非必须 | 最近登录所在地 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 12,
        "username": "ye",
        "nickname": "叶舟",
        "email": "ye@example.com",
        "avatar": "avatar/32fa79141bc1400197949b0486ec89da.webp",
        "avatarUrl": "https://img.example.com/avatar/32fa79141bc1400197949b0486ec89da.webp",
        "intro": "记录河岸的四季。",
        "emailVerifiedTime": "2026-05-16 09:00:00",
        "status": 1,
        "lastLoginTime": "2026-05-18 10:30:00",
        "lastLoginIp": "192.0.2.8",
        "lastLoginLocation": "浙江 杭州",
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="users-detail"></a>
### 2.2 查询用户详情

#### 2.2.1 基本信息

> 请求路径：/api/admin/users/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取用户资料和已关联的角色 ID，包含停用角色。
>
> 访问权限：`system:user:details`

#### 2.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 用户 ID |

请求参数样例：

```http
GET /api/admin/users/12
```

#### 2.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 用户 ID |
| \|- username | string | 必须 | 用户名 |
| \|- nickname | string | 必须 | 昵称 |
| \|- email | string | 非必须 | 当前绑定邮箱 |
| \|- avatar | string | 非必须 | 头像对象键 |
| \|- avatarUrl | string | 非必须 | 头像预览地址 |
| \|- intro | string | 非必须 | 个人简介 |
| \|- emailVerifiedTime | string | 非必须 | 当前邮箱的验证时间，未验证时为空 |
| \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- lastLoginTime | string | 非必须 | 最近成功登录时间 |
| \|- lastLoginIp | string | 非必须 | 最近登录 IP |
| \|- lastLoginLocation | string | 非必须 | 最近登录所在地 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- roleIds | number[] | 必须 | 已关联的角色 ID，包括停用的角色 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 12,
    "username": "ye",
    "nickname": "叶舟",
    "email": "ye@example.com",
    "avatar": "avatar/32fa79141bc1400197949b0486ec89da.webp",
    "avatarUrl": "https://img.example.com/avatar/32fa79141bc1400197949b0486ec89da.webp",
    "intro": "记录河岸的四季。",
    "emailVerifiedTime": "2026-05-16 09:00:00",
    "status": 1,
    "lastLoginTime": "2026-05-18 10:30:00",
    "lastLoginIp": "192.0.2.8",
    "lastLoginLocation": "浙江 杭州",
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00",
    "roleIds": [
      2
    ]
  }
}
```

**常见错误**　404 用户不存在。

<a id="users-add"></a>
### 2.3 新增用户

#### 2.3.1 基本信息

> 请求路径：/api/admin/users
>
> 请求方式：POST
>
> 接口描述：创建启用账号，邮箱初始未验证，默认不分配角色。
>
> 访问权限：`system:user:add`

创建作者时，先保存用户，再用返回的 ID [分配作者角色](#user-roles)。邮箱验证前使用用户名登录。初始密码保留首尾空白，服务端只保存 BCrypt 哈希。

新增或更换头像时，提交[用户头像上传](#user-image)返回的 `key`，文件用途须为 `USER_AVATAR`。用户也可在[个人中心](./blog.md#avatar)直接更换。

#### 2.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| username | string | 必须 | 用户名，限汉字、英文字母、数字、下划线和短横线，1～64 个字符 |
| nickname | string | 必须 | 昵称，最多 64 个字符 |
| email | string | 非必须 | 当前绑定邮箱，最多 254 个字符 |
| avatar | string | 非必须 | 头像对象键，最多 512 个字符 |
| intro | string | 非必须 | 个人简介，最多 500 个字符 |
| password | string | 必须 | 初始密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
POST /api/admin/users
```

```json
{
  "username": "ye",
  "nickname": "叶舟",
  "email": "ye@example.com",
  "avatar": "avatar/32fa79141bc1400197949b0486ec89da.webp",
  "intro": "记录河岸的四季。",
  "password": "<initial-password>"
}
```

#### 2.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 用户 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 12
}
```

**常见错误**　400 资料或密码格式无效，404 头像未登记或用途不符，409 用户名或非空邮箱已被使用。

<a id="users-edit"></a>
### 2.4 编辑用户

#### 2.4.1 基本信息

> 请求路径：/api/admin/users/{id}
>
> 请求方式：PUT
>
> 接口描述：邮箱变更或清空时一并清空验证时间。用户可在[个人中心](./blog.md#email)验证新地址。
>
> 访问权限：`system:user:update`

编辑资料保留密码、状态和角色。邮箱未变更时保留验证时间。头像文件已删除时可原样提交旧键，或传 `null` 清空。

#### 2.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，用户 ID |
| username | string | 必须 | 请求体，用户名，限汉字、英文字母、数字、下划线和短横线，1～64 个字符 |
| nickname | string | 必须 | 请求体，昵称，最多 64 个字符 |
| email | string | 非必须 | 请求体，当前绑定邮箱，最多 254 个字符 |
| avatar | string | 非必须 | 请求体，头像对象键，最多 512 个字符 |
| intro | string | 非必须 | 请求体，个人简介，最多 500 个字符 |

请求参数样例：

```http
PUT /api/admin/users/12
```

```json
{
  "username": "ye",
  "nickname": "叶舟",
  "email": "ye@example.com",
  "avatar": "avatar/32fa79141bc1400197949b0486ec89da.webp",
  "intro": "记录河岸的四季，周六更新。"
}
```

#### 2.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 用户或新选的头像不存在，409 用户名或非空邮箱已被使用。

<a id="users-status"></a>
### 2.5 启停用户

#### 2.5.1 基本信息

> 请求路径：/api/admin/users/{id}/status
>
> 请求方式：PUT
>
> 接口描述：停用后注销该用户的博客和后台会话，重新启用后须重新登录。允许停用本人。
>
> 访问权限：`system:user:status:update`

#### 2.5.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，用户 ID |
| status | number | 必须 | 请求体，1 启用，0 禁用 |

请求参数样例：

```http
PUT /api/admin/users/12/status
```

```json
{
  "status": 0
}
```

#### 2.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 用户不存在。

<a id="users-delete"></a>
### 2.6 删除用户

#### 2.6.1 基本信息

> 请求路径：/api/admin/users
>
> 请求方式：DELETE
>
> 接口描述：清理身份绑定、角色关联、点赞和订阅。友链和历史访问记录保留，用户 ID 置空。允许删除本人或最后一个用户。有文章、评论或留言的用户不能删除。
>
> 访问权限：`system:user:delete`

先检查整批用户。回收站文章、待审内容和回复也会阻止删除。删除成功后注销两端会话，日志和文件登记保留原用户 ID。删除期间请避免该用户同时绑定第三方平台，以免残留绑定记录。

#### 2.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 用户 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/users
```

```json
{
  "ids": [
    12
  ]
}
```

#### 2.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 有用户仍有文章、评论或留言，整批不删除。可改为停用。

<a id="user-roles"></a>
### 2.7 分配或撤销用户角色

#### 2.7.1 基本信息

> 请求路径：/api/admin/users/{id}/roles
>
> 请求方式：PUT
>
> 接口描述：提交完整角色 ID 列表，去重后按实际增减分别鉴权。允许清空本人的角色。
>
> 访问权限：新增用 `system:user:role:add`，移除用 `system:user:role:delete`

从[用户详情](#users-detail)取当前角色，从[角色列表](#roles-list)取可选项。示例授予作者角色，同时保留普通用户角色时传 `[2,3]`。同时新增和移除时需要两项权限，未发生变化时有任一项权限即可。新授权从下次请求起生效。例如，提交 `{"roleIds":[]}` 会撤销目标用户的全部角色。

#### 2.7.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，用户 ID |
| roleIds | number[] | 必须 | 请求体，完整角色 ID 列表，[] 清空此用户的角色 |

请求参数样例：

```http
PUT /api/admin/users/12/roles
```

```json
{
  "roleIds": [
    2
  ]
}
```

#### 2.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 缺少 roleIds，403 缺少本次增减所需的权限，404 用户或角色不存在。

<a id="roles"></a>
## 3. 角色与授权

预置角色也可编辑、启停和删除。授予 `system:user:role:add` 的账号可以为自己或他人分配任意现有角色，请谨慎授权。菜单和动作权限分别提交，每次只修改指定角色的一类关联。必须显式提交数组，去重后在同一事务中保存。撤销某项授权后，其他启用角色授予的相同菜单或权限仍然有效。

[3.1 查询与搜索角色](#roles-list) · [3.2 查询角色详情](#roles-detail) · [3.3 新增角色](#roles-add) · [3.4 编辑角色](#roles-edit) · [3.5 启停角色](#roles-status) · [3.6 删除角色](#roles-delete) · [3.7 设置角色菜单](#role-menus) · [3.8 设置角色权限](#role-permissions)

<a id="roles-list"></a>
### 3.1 查询与搜索角色

#### 3.1.1 基本信息

> 请求路径：/api/admin/roles
>
> 请求方式：GET
>
> 接口描述：按显示顺序和 ID 升序分页，可按角色名称或标识模糊搜索，也可按状态筛选。
>
> 访问权限：`system:role:list`

#### 3.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 角色名或标识，按原文匹配子串，最多 100 个字符 |
| status | number | 非必须 | 1 启用，0 禁用 |

请求参数样例：

```http
GET /api/admin/roles?pageNum=1&pageSize=10&keyword=AUTHOR
```

#### 3.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 角色 ID |
| \|- \|- roleName | string | 必须 | 角色名称 |
| \|- \|- roleKey | string | 必须 | 唯一角色标识 |
| \|- \|- orderNum | number | 必须 | 显示顺序 |
| \|- \|- remark | string | 非必须 | 角色备注 |
| \|- \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 2,
        "roleName": "作者",
        "roleKey": "AUTHOR",
        "orderNum": 2,
        "remark": null,
        "status": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="roles-detail"></a>
### 3.2 查询角色详情

#### 3.2.1 基本信息

> 请求路径：/api/admin/roles/{id}
>
> 请求方式：GET
>
> 接口描述：返回角色资料及该角色直接关联的菜单和权限 ID，包含已停用的授权项。
>
> 访问权限：`system:role:details`

#### 3.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 角色 ID |

请求参数样例：

```http
GET /api/admin/roles/2
```

#### 3.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 角色 ID |
| \|- roleName | string | 必须 | 角色名称 |
| \|- roleKey | string | 必须 | 唯一角色标识 |
| \|- orderNum | number | 必须 | 显示顺序 |
| \|- remark | string | 非必须 | 角色备注 |
| \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- menuIds | number[] | 必须 | 已授权菜单 ID |
| \|- permissionIds | number[] | 必须 | 已授权权限 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 2,
    "roleName": "作者",
    "roleKey": "AUTHOR",
    "orderNum": 2,
    "remark": null,
    "status": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00",
    "menuIds": [
      1,
      3,
      31,
      32
    ],
    "permissionIds": [
      1,
      48,
      49,
      50,
      51,
      52,
      53,
      54,
      55,
      66,
      67,
      68
    ]
  }
}
```

**常见错误**　404 角色不存在。

<a id="roles-add"></a>
### 3.3 新增角色

#### 3.3.1 基本信息

> 请求路径：/api/admin/roles
>
> 请求方式：POST
>
> 接口描述：创建角色，默认启用。保存后分别设置菜单和权限。
>
> 访问权限：`system:role:add`

#### 3.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| roleName | string | 必须 | 角色名称，最多 64 个字符 |
| roleKey | string | 必须 | 唯一角色标识，最多 64 个字符 |
| orderNum | number | 必须 | 显示顺序 |
| remark | string | 非必须 | 角色备注，最多 255 个字符 |

请求参数样例：

```http
POST /api/admin/roles
```

```json
{
  "roleName": "校对员",
  "roleKey": "PROOFREADER",
  "orderNum": 4,
  "remark": null
}
```

#### 3.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 角色 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 4
}
```

**常见错误**　409 角色标识重复。

<a id="roles-edit"></a>
### 3.4 编辑角色

#### 3.4.1 基本信息

> 请求路径：/api/admin/roles/{id}
>
> 请求方式：PUT
>
> 接口描述：编辑角色资料，保留状态和授权。备注省略或传 null 时清空。
>
> 访问权限：`system:role:update`

#### 3.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，角色 ID |
| roleName | string | 必须 | 请求体，角色名称，最多 64 个字符 |
| roleKey | string | 必须 | 请求体，唯一角色标识，最多 64 个字符 |
| orderNum | number | 必须 | 请求体，显示顺序 |
| remark | string | 非必须 | 请求体，角色备注，最多 255 个字符 |

请求参数样例：

```http
PUT /api/admin/roles/2
```

```json
{
  "roleName": "作者",
  "roleKey": "AUTHOR",
  "orderNum": 2,
  "remark": "可在后台提交本人文章。"
}
```

#### 3.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 角色不存在。409 角色标识重复。

<a id="roles-status"></a>
### 3.5 启停角色

#### 3.5.1 基本信息

> 请求路径：/api/admin/roles/{id}/status
>
> 请求方式：PUT
>
> 接口描述：停用后保留关联，原令牌从下次请求起失去该角色提供的授权。其他启用角色的授权仍有效。
>
> 访问权限：`system:role:status:update`

#### 3.5.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，角色 ID |
| status | number | 必须 | 请求体，1 启用，0 禁用 |

请求参数样例：

```http
PUT /api/admin/roles/2/status
```

```json
{
  "status": 0
}
```

#### 3.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 角色不存在。

<a id="roles-delete"></a>
### 3.6 删除角色

#### 3.6.1 基本信息

> 请求路径：/api/admin/roles
>
> 请求方式：DELETE
>
> 接口描述：批量删除角色并清理对应的用户角色、角色菜单和角色权限关联。跳过不存在的角色，保留用户、菜单和权限。
>
> 访问权限：`system:role:delete`

#### 3.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 角色 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/roles
```

```json
{
  "ids": [
    2
  ]
}
```

#### 3.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="role-menus"></a>
### 3.7 设置角色菜单

#### 3.7.1 基本信息

> 请求路径：/api/admin/roles/{id}/menus
>
> 请求方式：PUT
>
> 接口描述：从[菜单树](#menus-list)选择，提交完整菜单 ID 数组，只增删有变化的关联。空数组清空授权，未同时选择父目录时返回 400。
>
> 访问权限：`system:role:menu:assign`

当前勾选项见[角色详情](#roles-detail)。例如，原授权为 `[1,3,31,32]`，提交 `[1,3,31,33]` 时只新增 33、移除 32。重复提交相同的菜单集合不会改写授权记录。

#### 3.7.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，角色 ID |
| menuIds | number[] | 必须 | 请求体，完整菜单 ID 列表，示例为作者初始授权 |

请求参数样例：

```http
PUT /api/admin/roles/2/menus
```

```json
{
  "menuIds": [
    1,
    3,
    31,
    32
  ]
}
```

#### 3.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 缺少数组、ID 无效或未选择父目录，403 无权变更，404 角色或菜单不存在。

<a id="role-permissions"></a>
### 3.8 设置角色权限

#### 3.8.1 基本信息

> 请求路径：/api/admin/roles/{id}/permissions
>
> 请求方式：PUT
>
> 接口描述：从[权限列表](#permissions-list)选择，提交完整权限 ID 数组，空数组清空。同时增减须具备两项权限，未变更时具备任一项即可。
>
> 访问权限：新增用 `system:permission:role:add`，移除用 `system:permission:role:delete`

当前勾选项见[角色详情](#roles-detail)。

#### 3.8.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，角色 ID |
| permissionIds | number[] | 必须 | 请求体，完整权限 ID 列表，示例为作者初始授权 |

请求参数样例：

```http
PUT /api/admin/roles/2/permissions
```

```json
{
  "permissionIds": [
    1,
    48,
    49,
    50,
    51,
    52,
    53,
    54,
    55,
    66,
    67,
    68
  ]
}
```

#### 3.8.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 缺少数组或 ID 无效，403 无权授予或撤销，404 角色或权限不存在。

<a id="permissions"></a>
## 4. 动作权限

新增或编辑权限时，所属菜单必须存在且启用。权限码按具体动作填写，不允许使用通配符 `*`。停用菜单只影响路由，停用权限后，已登录用户从下一次请求起失去该权限。授予和撤销见[设置角色权限](#role-permissions)。修改或删除权限码会影响依赖该权限码的接口。

[4.1 查询与搜索权限](#permissions-list) · [4.2 查询权限详情](#permissions-detail) · [4.3 新增权限](#permissions-add) · [4.4 编辑权限](#permissions-edit) · [4.5 启停权限](#permissions-status) · [4.6 删除权限](#permissions-delete)

<a id="permissions-list"></a>
### 4.1 查询与搜索权限

#### 4.1.1 基本信息

> 请求路径：/api/admin/permissions
>
> 请求方式：GET
>
> 接口描述：按权限 ID 升序分页，可按权限码或说明、所属菜单和状态筛选。
>
> 访问权限：`system:permission:list`

#### 4.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 权限码或说明，按原文匹配子串，最多 100 个字符 |
| menuId | number | 非必须 | 所属菜单 ID |
| status | number | 非必须 | 1 启用，0 禁用 |

请求参数样例：

```http
GET /api/admin/permissions?pageNum=1&pageSize=10&keyword=review&menuId=31
```

#### 4.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 权限 ID |
| \|- \|- menuId | number | 必须 | 所属菜单 ID |
| \|- \|- permissionKey | string | 必须 | 唯一操作权限码 |
| \|- \|- permissionDesc | string | 必须 | 权限说明 |
| \|- \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 59,
        "menuId": 31,
        "permissionKey": "blog:article:review",
        "permissionDesc": "审核文章",
        "status": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="permissions-detail"></a>
### 4.2 查询权限详情

#### 4.2.1 基本信息

> 请求路径：/api/admin/permissions/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取权限详情。
>
> 访问权限：`system:permission:details`

示例中的权限 ID 取自初始化顺序。授权以实际查询的 ID 为准。

#### 4.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 权限 ID |

请求参数样例：

```http
GET /api/admin/permissions/59
```

#### 4.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 权限 ID |
| \|- menuId | number | 必须 | 所属菜单 ID |
| \|- permissionKey | string | 必须 | 唯一操作权限码 |
| \|- permissionDesc | string | 必须 | 权限说明 |
| \|- status | number | 必须 | 1 启用，0 禁用 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 59,
    "menuId": 31,
    "permissionKey": "blog:article:review",
    "permissionDesc": "审核文章",
    "status": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 权限不存在。

<a id="permissions-add"></a>
### 4.3 新增权限

#### 4.3.1 基本信息

> 请求路径：/api/admin/permissions
>
> 请求方式：POST
>
> 接口描述：创建启用的权限项。示例用于补回已删除的文章审核权限，现有同名权限无需再建。
>
> 访问权限：`system:permission:add`

补回权限后，在[角色授权](#role-permissions)中重新选择该项。

#### 4.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| menuId | number | 必须 | 所属菜单 ID |
| permissionKey | string | 必须 | 唯一操作权限码，最多 100 个字符 |
| permissionDesc | string | 必须 | 权限说明，最多 100 个字符 |

请求参数样例：

```http
POST /api/admin/permissions
```

```json
{
  "menuId": 31,
  "permissionKey": "blog:article:review",
  "permissionDesc": "审核文章"
}
```

#### 4.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 权限 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 146
}
```

**常见错误**　400 权限码包含通配符，409 权限码已存在或所属菜单无效。

<a id="permissions-edit"></a>
### 4.4 编辑权限

#### 4.4.1 基本信息

> 请求路径：/api/admin/permissions/{id}
>
> 请求方式：PUT
>
> 接口描述：保存权限资料，其他设置保持不变。
>
> 访问权限：`system:permission:update`

#### 4.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，权限 ID |
| menuId | number | 必须 | 请求体，所属菜单 ID |
| permissionKey | string | 必须 | 请求体，唯一操作权限码，最多 100 个字符 |
| permissionDesc | string | 必须 | 请求体，权限说明，最多 100 个字符 |

请求参数样例：

```http
PUT /api/admin/permissions/59
```

```json
{
  "menuId": 31,
  "permissionKey": "blog:article:review",
  "permissionDesc": "审核待发布文章"
}
```

#### 4.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 权限码包含通配符，404 权限不存在，409 权限码已存在或所属菜单无效。

<a id="permissions-status"></a>
### 4.5 启停权限

#### 4.5.1 基本信息

> 请求路径：/api/admin/permissions/{id}/status
>
> 请求方式：PUT
>
> 接口描述：修改权限状态。停用后相关授权立即失效。
>
> 访问权限：`system:permission:status:update`

#### 4.5.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，权限 ID |
| status | number | 必须 | 请求体，1 启用，0 禁用 |

请求参数样例：

```http
PUT /api/admin/permissions/59/status
```

```json
{
  "status": 0
}
```

#### 4.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 权限不存在。

<a id="permissions-delete"></a>
### 4.6 删除权限

#### 4.6.1 基本信息

> 请求路径：/api/admin/permissions
>
> 请求方式：DELETE
>
> 接口描述：权限 ID 去重后批量删除，跳过缺失项，同一事务内清理相应的角色授权。
>
> 访问权限：`system:permission:delete`

#### 4.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 权限 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/permissions
```

```json
{
  "ids": [
    59
  ]
}
```

#### 4.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="menus"></a>
## 5. 菜单管理

下表列出 [SQL 初始菜单](../../SQL/drifting_leaves.sql) 与各模块的对应关系。表中的路径用于前端跳转，接口路径统一以 `/api` 开头。

| 菜单 ID | 后台页面 | 前端路由 | 功能入口 |
| --- | --- | --- |
| 1 | 后台首页 | `/dashboard` | [本人导航](#routes) |
| 2 | 系统管理 | `/system` | [账号与授权](#users) |
| 3 | 内容管理 | `/content` | [文章和互动](#articles) |
| 4 | 简历管理 | `/cv` | [经历和技能](#experiences) |
| 5 | 访问管理 | `/traffic` | [分端查询](#traffic) |
| 6 | 日志管理 | `/log` | [两类日志](#login-logs) |
| 21 | 系统管理 / 用户管理 | `/system/user` | [账号资料](#users) |
| 22 | 系统管理 / 角色管理 | `/system/role` | [角色授权](#roles) |
| 23 | 系统管理 / 权限管理 | `/system/permission` | [动作权限](#permissions) |
| 24 | 系统管理 / 菜单管理 | `/system/menu` | [菜单树](#menus) |
| 25 | 系统管理 / 站点设置 | `/system/website` | [网站与站长](#site) |
| 26 | 系统管理 / 社交链接 | `/system/social-link` | [三端共用](#social-links) |
| 27 | 系统管理 / 邮件订阅 | `/system/subscription` | [投递状态](#subscriptions) |
| 28 | 系统管理 / 文件管理 | `/system/file` | [查询、预览与删除](#files) |
| 31 | 内容管理 / 文章管理 | `/content/article` | [投稿、审核与回收](#articles) |
| 32 | 内容管理 / 评论管理 | `/content/comment` | [审核与回复](#comments) |
| 33 | 内容管理 / 分类管理 | `/content/category` | [单层分类](#categories) |
| 34 | 内容管理 / 标签管理 | `/content/tag` | [标签维护](#tags) |
| 35 | 内容管理 / 留言管理 | `/content/leave-word` | [审核与回复](#messages) |
| 36 | 内容管理 / 友链管理 | `/content/friend-link` | [分组与审核](#links) |
| 41 | 简历管理 / 经历管理 | `/cv/experience` | [经历类型与条目](#experiences) |
| 42 | 简历管理 / 技能管理 | `/cv/skill` | [技能分组与条目](#skills) |
| 51 | 访问管理 / 访问统计 | `/traffic/statistics` | [统计与明细](#traffic) |
| 52 | 访问管理 / 访客管理 | `/traffic/visitor` | [访客与封禁](#visitors) |
| 61 | 日志管理 / 登录日志 | `/log/login` | [登录结果](#login-logs) |
| 62 | 日志管理 / 操作日志 | `/log/operation` | [后台写操作](#operation-logs) |

[5.1 查询与搜索菜单树](#menus-list) · [5.2 查询菜单详情](#menus-detail) · [5.3 新增菜单](#menus-add) · [5.4 编辑菜单](#menus-edit) · [5.5 启停菜单](#menus-status) · [5.6 删除菜单](#menus-delete)

<a id="menus-list"></a>
### 5.1 查询与搜索菜单树

#### 5.1.1 基本信息

> 请求路径：/api/admin/menus
>
> 请求方式：GET
>
> 接口描述：返回完整菜单树，包含停用和导航隐藏的节点。搜索时保留匹配节点及其上级目录。
>
> 访问权限：`system:menu:list`

#### 5.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| keyword | string | 非必须 | 标题或路由名，最多 100 个字符 |
| isDisable | number | 非必须 | 0 启用，1 禁用 |

请求参数样例：

```http
GET /api/admin/menus?keyword=Dashboard
```

#### 5.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 菜单树，示例为筛选后的结果 |
| \|- id | number | 必须 | 菜单 ID |
| \|- title | string | 必须 | 菜单标题 |
| \|- icon | string | 非必须 | 图标名 |
| \|- path | string | 必须 | 前端路由路径 |
| \|- component | string | 非必须 | 页面组件。目录用 RouteView，内嵌页用 Iframe |
| \|- redirect | string | 非必须 | 重定向路径 |
| \|- affix | number | 必须 | 是否固定页签，1 是，0 否 |
| \|- parentId | number | 非必须 | 父菜单 ID，顶层为空 |
| \|- name | string | 非必须 | 路由名，用于缓存和跳转 |
| \|- hideInMenu | number | 必须 | 是否隐藏导航项，1 是，0 否 |
| \|- url | string | 非必须 | 内嵌页或外链的 HTTP(S) 网址 |
| \|- hideInBreadcrumb | number | 必须 | 是否隐藏面包屑，1 是，0 否 |
| \|- hideChildrenInMenu | number | 必须 | 是否隐藏子菜单，1 是，0 否 |
| \|- keepAlive | number | 必须 | 是否缓存页面，1 是，0 否 |
| \|- target | string | 非必须 | 外链打开方式，如 _blank、_self、_parent |
| \|- orderNum | number | 必须 | 同级显示顺序 |
| \|- isDisable | number | 必须 | 0 启用，1 禁用 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- children | object[] | 必须 | 子节点，字段与当前节点相同 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 1,
      "title": "后台首页",
      "icon": "HomeOutlined",
      "path": "/dashboard",
      "component": "/dashboard",
      "redirect": null,
      "affix": 0,
      "parentId": null,
      "name": "Dashboard",
      "hideInMenu": 0,
      "url": null,
      "hideInBreadcrumb": 1,
      "hideChildrenInMenu": 0,
      "keepAlive": 1,
      "target": null,
      "orderNum": 1,
      "isDisable": 0,
      "createTime": "2026-05-16 09:00:00",
      "updateTime": "2026-05-18 10:30:00",
      "children": []
    }
  ]
}
```

**常见错误**　400 启停条件无效。

<a id="menus-detail"></a>
### 5.2 查询菜单详情

#### 5.2.1 基本信息

> 请求路径：/api/admin/menus/{id}
>
> 请求方式：GET
>
> 接口描述：回显菜单资料和当前状态。
>
> 访问权限：`system:menu:details`

#### 5.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 菜单 ID |

请求参数样例：

```http
GET /api/admin/menus/1
```

#### 5.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 菜单 ID |
| \|- title | string | 必须 | 菜单标题 |
| \|- icon | string | 非必须 | 图标名 |
| \|- path | string | 必须 | 前端路由路径 |
| \|- component | string | 非必须 | 页面组件。目录用 RouteView，内嵌页用 Iframe |
| \|- redirect | string | 非必须 | 重定向路径 |
| \|- affix | number | 必须 | 是否固定页签，1 是，0 否 |
| \|- parentId | number | 非必须 | 父菜单 ID，顶层为空 |
| \|- name | string | 非必须 | 路由名，用于缓存和跳转 |
| \|- hideInMenu | number | 必须 | 是否隐藏导航项，1 是，0 否 |
| \|- url | string | 非必须 | 内嵌页或外链的 HTTP(S) 网址 |
| \|- hideInBreadcrumb | number | 必须 | 是否隐藏面包屑，1 是，0 否 |
| \|- hideChildrenInMenu | number | 必须 | 是否隐藏子菜单，1 是，0 否 |
| \|- keepAlive | number | 必须 | 是否缓存页面，1 是，0 否 |
| \|- target | string | 非必须 | 外链打开方式，如 _blank、_self、_parent |
| \|- orderNum | number | 必须 | 同级显示顺序 |
| \|- isDisable | number | 必须 | 0 启用，1 禁用 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 1,
    "title": "后台首页",
    "icon": "HomeOutlined",
    "path": "/dashboard",
    "component": "/dashboard",
    "redirect": null,
    "affix": 0,
    "parentId": null,
    "name": "Dashboard",
    "hideInMenu": 0,
    "url": null,
    "hideInBreadcrumb": 1,
    "hideChildrenInMenu": 0,
    "keepAlive": 1,
    "target": null,
    "orderNum": 1,
    "isDisable": 0,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 菜单不存在。

<a id="menus-add"></a>
### 5.3 新增菜单

#### 5.3.1 基本信息

> 请求路径：/api/admin/menus
>
> 请求方式：POST
>
> 接口描述：创建启用的菜单。示例在内容管理下添加内嵌页。
>
> 访问权限：`system:menu:add`

目录组件填 `RouteView`。内嵌页填 `Iframe` 和 `url`，`target` 留空。外链填 `url` 与 `target`，打开方式可选 `_blank`、`_self`、`_parent`。

#### 5.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| title | string | 必须 | 菜单标题，最多 50 个字符 |
| icon | string | 非必须 | 图标名，最多 50 个字符 |
| path | string | 必须 | 前端路由路径，最多 255 个字符 |
| component | string | 非必须 | 页面组件。目录用 RouteView，内嵌页用 Iframe，最多 255 个字符 |
| redirect | string | 非必须 | 重定向路径，最多 255 个字符 |
| affix | number | 必须 | 是否固定页签，1 是，0 否 |
| parentId | number | 非必须 | 父菜单 ID，顶层为空 |
| name | string | 非必须 | 路由名，用于缓存和跳转，最多 255 个字符 |
| hideInMenu | number | 必须 | 是否隐藏导航项，1 是，0 否 |
| url | string | 非必须 | 内嵌页或外链的 HTTP(S) 网址，最多 255 个字符 |
| hideInBreadcrumb | number | 必须 | 是否隐藏面包屑，1 是，0 否 |
| hideChildrenInMenu | number | 必须 | 是否隐藏子菜单，1 是，0 否 |
| keepAlive | number | 必须 | 是否缓存页面，1 是，0 否 |
| target | string | 非必须 | 外链打开方式，如 _blank、_self、_parent，最多 255 个字符 |
| orderNum | number | 必须 | 同级显示顺序 |

请求参数样例：

```http
POST /api/admin/menus
```

```json
{
  "title": "写作指引",
  "icon": "BookOutlined",
  "path": "/content/guide",
  "component": "Iframe",
  "redirect": null,
  "affix": 0,
  "parentId": 3,
  "name": "WritingGuide",
  "hideInMenu": 0,
  "url": "https://example.com/guide",
  "hideInBreadcrumb": 0,
  "hideChildrenInMenu": 0,
  "keepAlive": 1,
  "target": null,
  "orderNum": 7
}
```

#### 5.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 菜单 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 63
}
```

**常见错误**　400 网址、打开方式或层级无效，404 父菜单不存在。

<a id="menus-edit"></a>
### 5.4 编辑菜单

#### 5.4.1 基本信息

> 请求路径：/api/admin/menus/{id}
>
> 请求方式：PUT
>
> 接口描述：更新路由、显示属性和同级顺序。移动时父节点不能是自身或其下级。
>
> 访问权限：`system:menu:update`

内嵌页和外链按[新增菜单](#menus-add)的规则填写。移到顶层时传 `"parentId": null`。改为站内页面时传 `"url": null` 和 `"target": null`。编辑保留原启停状态。

#### 5.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，菜单 ID |
| title | string | 必须 | 请求体，菜单标题，最多 50 个字符 |
| icon | string | 非必须 | 请求体，图标名，最多 50 个字符 |
| path | string | 必须 | 请求体，前端路由路径，最多 255 个字符 |
| component | string | 非必须 | 请求体，页面组件。目录用 RouteView，内嵌页用 Iframe，最多 255 个字符 |
| redirect | string | 非必须 | 请求体，重定向路径，最多 255 个字符 |
| affix | number | 必须 | 请求体，是否固定页签，1 是，0 否 |
| parentId | number | 非必须 | 请求体，父菜单 ID，顶层为空 |
| name | string | 非必须 | 请求体，路由名，用于缓存和跳转，最多 255 个字符 |
| hideInMenu | number | 必须 | 请求体，是否隐藏导航项，1 是，0 否 |
| url | string | 非必须 | 请求体，内嵌页或外链的 HTTP(S) 网址，最多 255 个字符 |
| hideInBreadcrumb | number | 必须 | 请求体，是否隐藏面包屑，1 是，0 否 |
| hideChildrenInMenu | number | 必须 | 请求体，是否隐藏子菜单，1 是，0 否 |
| keepAlive | number | 必须 | 请求体，是否缓存页面，1 是，0 否 |
| target | string | 非必须 | 请求体，外链打开方式，如 _blank、_self、_parent，最多 255 个字符 |
| orderNum | number | 必须 | 请求体，同级显示顺序 |

请求参数样例：

```http
PUT /api/admin/menus/63
```

```json
{
  "title": "写作指南",
  "icon": "BookOutlined",
  "path": "/content/guide",
  "component": "Iframe",
  "redirect": null,
  "affix": 0,
  "parentId": 3,
  "name": "WritingGuide",
  "hideInMenu": 0,
  "url": "https://example.com/guide",
  "hideInBreadcrumb": 0,
  "hideChildrenInMenu": 0,
  "keepAlive": 1,
  "target": null,
  "orderNum": 7
}
```

#### 5.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 网址、打开方式或层级无效，404 菜单或父菜单不存在。

<a id="menus-status"></a>
### 5.5 启停菜单

#### 5.5.1 基本信息

> 请求路径：/api/admin/menus/{id}/status
>
> 请求方式：PUT
>
> 接口描述：停用后从本人路由树移除该分支，保留下级菜单的启停状态和已有授权。
>
> 访问权限：`system:menu:status:update`

#### 5.5.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，菜单 ID |
| isDisable | number | 必须 | 请求体，1 禁用，0 启用，与角色 status 含义相反 |

请求参数样例：

```http
PUT /api/admin/menus/63/status
```

```json
{
  "isDisable": 1
}
```

#### 5.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 菜单不存在。

<a id="menus-delete"></a>
### 5.6 删除菜单

#### 5.6.1 基本信息

> 请求路径：/api/admin/menus/{id}
>
> 请求方式：DELETE
>
> 接口描述：先移走子菜单和所属权限。解除角色菜单关联后删除菜单记录。
>
> 访问权限：`system:menu:delete`

#### 5.6.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 菜单 ID |

请求参数样例：

```http
DELETE /api/admin/menus/63
```

#### 5.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 仍有子菜单或权限引用该菜单。

<a id="categories"></a>
## 6. 分类管理

分类只有一层，每篇文章最多选一个。名称和别名在分类表中分别唯一。隐藏仍占用，删除后可复用。作者通过[编辑选项](#article-options)选择已有项目。

[6.1 查询与搜索分类](#categories-list) · [6.2 查询分类详情](#categories-detail) · [6.3 新增分类](#categories-add) · [6.4 编辑分类](#categories-edit) · [6.5 调整分类顺序](#categories-order) · [6.6 显示或隐藏分类](#categories-visible) · [6.7 删除分类](#categories-delete)

<a id="categories-list"></a>
### 6.1 查询与搜索分类

#### 6.1.1 基本信息

> 请求路径：/api/admin/categories
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序分页查询分类。列表和详情的关联文章数包含所有状态的文章及回收站中的文章。
>
> 访问权限：`blog:category:list`

#### 6.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 名称或别名，最多 100 个字符 |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/categories?pageNum=1&pageSize=10&keyword=notes&isVisible=1
```

#### 6.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 分类 ID |
| \|- \|- name | string | 必须 | 分类名称 |
| \|- \|- slug | string | 必须 | 分类别名 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- articleCount | number | 必须 | 关联文章数 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 5,
        "name": "随笔",
        "slug": "notes",
        "orderNum": 1,
        "isVisible": 1,
        "articleCount": 2,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="categories-detail"></a>
### 6.2 查询分类详情

#### 6.2.1 基本信息

> 请求路径：/api/admin/categories/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取分类详情。
>
> 访问权限：`blog:category:details`

#### 6.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 分类 ID |

请求参数样例：

```http
GET /api/admin/categories/5
```

#### 6.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 分类 ID |
| \|- name | string | 必须 | 分类名称 |
| \|- slug | string | 必须 | 分类别名 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- articleCount | number | 必须 | 关联文章数 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 5,
    "name": "随笔",
    "slug": "notes",
    "orderNum": 1,
    "isVisible": 1,
    "articleCount": 2,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 分类不存在。

<a id="categories-add"></a>
### 6.3 新增分类

#### 6.3.1 基本信息

> 请求路径：/api/admin/categories
>
> 请求方式：POST
>
> 接口描述：新增分类，默认显示，排序为 0。
>
> 访问权限：`blog:category:add`

#### 6.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 分类名称，最多 64 个字符 |
| slug | string | 必须 | 分类别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |

请求参数样例：

```http
POST /api/admin/categories
```

```json
{
  "name": "随笔",
  "slug": "notes"
}
```

#### 6.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 分类 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 5
}
```

**常见错误**　409 名称或别名重复。

<a id="categories-edit"></a>
### 6.4 编辑分类

#### 6.4.1 基本信息

> 请求路径：/api/admin/categories/{id}
>
> 请求方式：PUT
>
> 接口描述：保存名称和别名。显隐和排序单独修改。
>
> 访问权限：`blog:category:update`

#### 6.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，分类 ID |
| name | string | 必须 | 请求体，分类名称，最多 64 个字符 |
| slug | string | 必须 | 请求体，分类别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |

请求参数样例：

```http
PUT /api/admin/categories/5
```

```json
{
  "name": "生活随笔",
  "slug": "notes"
}
```

#### 6.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 分类不存在。409 名称或别名重复。

<a id="categories-order"></a>
### 6.5 调整分类顺序

#### 6.5.1 基本信息

> 请求路径：/api/admin/categories/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。
>
> 访问权限：`blog:category:sort`

#### 6.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 分类 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/categories/order
```

```json
{
  "items": [
    {
      "id": 5,
      "orderNum": 1
    }
  ]
}
```

#### 6.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复。

<a id="categories-visible"></a>
### 6.6 显示或隐藏分类

#### 6.6.1 基本信息

> 请求路径：/api/admin/categories/visibility
>
> 请求方式：PUT
>
> 接口描述：批量切换分类的展示状态，保留原排序。
>
> 访问权限：`blog:category:visible`

#### 6.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 分类 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/categories/visibility
```

```json
{
  "ids": [
    5
  ],
  "isVisible": 0
}
```

#### 6.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态。

<a id="categories-delete"></a>
### 6.7 删除分类

#### 6.7.1 基本信息

> 请求路径：/api/admin/categories
>
> 请求方式：DELETE
>
> 接口描述：先清空关联文章的分类，再批量删除分类。保留文章，跳过不存在的 ID。
>
> 访问权限：`blog:category:delete`

#### 6.7.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 分类 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/categories
```

```json
{
  "ids": [
    5
  ]
}
```

#### 6.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="tags"></a>
## 7. 标签管理

每篇文章可以选择多个标签。名称和别名在标签表中分别唯一。隐藏仍占用，删除后可复用。作者通过[编辑选项](#article-options)选择已有项目。

[7.1 查询与搜索标签](#tags-list) · [7.2 查询标签详情](#tags-detail) · [7.3 新增标签](#tags-add) · [7.4 编辑标签](#tags-edit) · [7.5 调整标签顺序](#tags-order) · [7.6 显示或隐藏标签](#tags-visible) · [7.7 删除标签](#tags-delete)

<a id="tags-list"></a>
### 7.1 查询与搜索标签

#### 7.1.1 基本信息

> 请求路径：/api/admin/tags
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序分页查询标签。列表和详情的关联文章数包含所有状态的文章及回收站中的文章。
>
> 访问权限：`blog:tag:list`

#### 7.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 名称或别名，最多 100 个字符 |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/tags?pageNum=1&pageSize=10&keyword=walk&isVisible=1
```

#### 7.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 标签 ID |
| \|- \|- name | string | 必须 | 标签名称 |
| \|- \|- slug | string | 必须 | 标签别名 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- articleCount | number | 必须 | 关联文章数 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 8,
        "name": "散步",
        "slug": "walk",
        "orderNum": 1,
        "isVisible": 1,
        "articleCount": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="tags-detail"></a>
### 7.2 查询标签详情

#### 7.2.1 基本信息

> 请求路径：/api/admin/tags/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取标签详情。
>
> 访问权限：`blog:tag:details`

#### 7.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 标签 ID |

请求参数样例：

```http
GET /api/admin/tags/8
```

#### 7.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 标签 ID |
| \|- name | string | 必须 | 标签名称 |
| \|- slug | string | 必须 | 标签别名 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- articleCount | number | 必须 | 关联文章数 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 8,
    "name": "散步",
    "slug": "walk",
    "orderNum": 1,
    "isVisible": 1,
    "articleCount": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 标签不存在。

<a id="tags-add"></a>
### 7.3 新增标签

#### 7.3.1 基本信息

> 请求路径：/api/admin/tags
>
> 请求方式：POST
>
> 接口描述：新增标签，默认显示，排序为 0。
>
> 访问权限：`blog:tag:add`

#### 7.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 标签名称，最多 64 个字符 |
| slug | string | 必须 | 标签别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |

请求参数样例：

```http
POST /api/admin/tags
```

```json
{
  "name": "散步",
  "slug": "walk"
}
```

#### 7.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 标签 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 8
}
```

**常见错误**　409 名称或别名重复。

<a id="tags-edit"></a>
### 7.4 编辑标签

#### 7.4.1 基本信息

> 请求路径：/api/admin/tags/{id}
>
> 请求方式：PUT
>
> 接口描述：保存名称和别名。显隐和排序单独修改。
>
> 访问权限：`blog:tag:update`

#### 7.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，标签 ID |
| name | string | 必须 | 请求体，标签名称，最多 64 个字符 |
| slug | string | 必须 | 请求体，标签别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |

请求参数样例：

```http
PUT /api/admin/tags/8
```

```json
{
  "name": "河边散步",
  "slug": "walk"
}
```

#### 7.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 标签不存在。409 名称或别名重复。

<a id="tags-order"></a>
### 7.5 调整标签顺序

#### 7.5.1 基本信息

> 请求路径：/api/admin/tags/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。
>
> 访问权限：`blog:tag:sort`

#### 7.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 标签 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/tags/order
```

```json
{
  "items": [
    {
      "id": 8,
      "orderNum": 1
    }
  ]
}
```

#### 7.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复。

<a id="tags-visible"></a>
### 7.6 显示或隐藏标签

#### 7.6.1 基本信息

> 请求路径：/api/admin/tags/visibility
>
> 请求方式：PUT
>
> 接口描述：批量切换标签的展示状态，保留原排序。
>
> 访问权限：`blog:tag:visible`

#### 7.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 标签 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/tags/visibility
```

```json
{
  "ids": [
    8
  ],
  "isVisible": 0
}
```

#### 7.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态。

<a id="tags-delete"></a>
### 7.7 删除标签

#### 7.7.1 基本信息

> 请求路径：/api/admin/tags
>
> 请求方式：DELETE
>
> 接口描述：先解除文章与标签的关联，再批量删除标签。保留文章，跳过不存在的 ID。
>
> 访问权限：`blog:tag:delete`

#### 7.7.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 标签 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/tags
```

```json
{
  "ids": [
    8
  ]
}
```

#### 7.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="articles"></a>
## 8. 文章管理、审核与回收站

文章的状态、阅读范围和回收状态分别判断。私密文章的管理阅读权要求同时具备 `admin:access` 和 `blog:article:details`，作者本人按归属读取。统计排行和访问明细也遵守此规则。作者保存自己的上线稿时，旧内容立即从前台撤下。重新审核通过或由管理员按下方规则发布后才恢复展示。

| 操作 | 文章状态 | 前台结果 |
| --- | --- | --- |
| 保存草稿或送审 | 0 草稿，1 待审核 | 都不可读，重新送审清空驳回原因 |
| 审核 | 2 已发布，3 已驳回 | 通过后按阅读范围展示，驳回须填原因 |
| 管理员发布或下架 | 2 已发布，4 已下架 | 下架后不可读 |
| 移入回收站 | 保留原状态及关联，写入回收时间 | 立即不可读 |
| 从回收站恢复 | 0 草稿 | 清除驳回原因、回收和到期时间，保留两项首次时间 |

保存或送审仅限未回收的文章。保存草稿可从任意状态转为草稿。本人可从草稿、已发布、已驳回或已下架送审。待审稿需修改时先保存为草稿再送审。送审清空驳回原因。管理员编辑他人文章时只允许保存草稿。

审核只接受待审稿。直接发布只接受草稿和已下架文章，已驳回的稿件应先修改保存。下架只接受已发布文章。重复送审、重复发布或下架、非法状态转换均返回 409。回收站中只能查看、恢复或永久删除。

`updateTime` 表示最近一次保存稿件的时间，含新建和编辑送审。审核、上下架、回收、恢复、阅读和互动均不修改它。首次发布记录 `publishTime`。首次满足已发布、公开且未回收时才写 `firstPublicTime`，提交成功后触发[新文章通知](./blog.md#subscription)。登录可见或私密文章后来转为公开也适用。编辑、重新发布或恢复后重审不会重复发送。

[8.1 查询、搜索文章与回收站](#article-list) · [8.2 查询文章编辑选项](#article-options) · [8.3 回显文章和审核进度](#article-detail) · [8.4 新建文章并选择是否送审](#article-add) · [8.5 编辑文章并选择是否重新送审](#article-edit) · [8.6 审核文章](#article-review) · [8.7 直接发布或下架文章](#article-publish) · [8.8 移入回收站或恢复为草稿](#article-trash) · [8.9 设置回收站保留天数](#article-retention) · [8.10 永久删除回收站文章](#article-purge)

<a id="article-list"></a>
### 8.1 查询、搜索文章与回收站

#### 8.1.1 基本信息

> 请求路径：/api/admin/articles
>
> 请求方式：GET
>
> 接口描述：同一列表切换普通稿件和回收站。仅返回列表字段，不加载 Markdown 或 HTML。
>
> 访问权限：全站用 `blog:article:list`，仅本人用 `blog:article:list:own`

仅有 `:own` 权限时只返回本人的稿件，指定其他作者返回 403。普通列表和回收站都按最近保存时间、文章 ID 倒序排列。按标签筛选时仍返回该稿件的全部标签 ID，按提交时首次出现的顺序排列。

#### 8.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| inTrash | number | 非必须 | 0 普通列表，1 回收站，默认 0 |
| keyword | string | 非必须 | 标题关键字，最多 100 个字符 |
| status | number | 非必须 | 状态，见本节状态表 |
| authorId | number | 非必须 | 作者 ID，仅全站列表可按作者筛选 |
| visibility | number | 非必须 | 0 公开，1 登录可见，2 私密 |
| categoryId | number | 非必须 | 分类 ID |
| tagId | number | 非必须 | 标签 ID |

请求参数样例：

```http
GET /api/admin/articles?pageNum=1&pageSize=10&inTrash=0&status=2&tagId=8
```

#### 8.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 文章 ID |
| \|- \|- authorId | number | 必须 | 作者 ID |
| \|- \|- authorName | string | 必须 | 作者昵称 |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 唯一网址别名 |
| \|- \|- summary | string | 非必须 | 文章摘要 |
| \|- \|- cover | string | 非必须 | 封面对象键，需展示时使用 coverUrl |
| \|- \|- categoryId | number | 非必须 | 单个分类 ID，空表示未分类 |
| \|- \|- tagIds | number[] | 必须 | 关联标签 ID 列表 |
| \|- \|- articleType | number | 必须 | 1 原创，2 转载，3 翻译 |
| \|- \|- visibility | number | 必须 | 0 公开，1 登录可见，2 仅作者和管理员可见 |
| \|- \|- isTop | number | 必须 | 是否置顶，1 是，0 否 |
| \|- \|- allowComment | number | 必须 | 本文是否允许评论，1 是，0 否 |
| \|- \|- status | number | 必须 | 0 草稿，1 待审核，2 已发布，3 已驳回，4 已下架 |
| \|- \|- visitCount | number | 必须 | 累计阅读量，非负整数 |
| \|- \|- publishTime | string | 非必须 | 首次发布时间 |
| \|- \|- trashTime | string | 非必须 | 回收时间，空表示未回收 |
| \|- \|- purgeTime | string | 非必须 | 本次到期时间，空表示不自动清理或未回收 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 最近一次保存稿件的时间 |
| \|- \|- coverUrl | string | 非必须 | 封面预览地址，无封面或文件已删除时为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 101,
        "authorId": 12,
        "authorName": "叶舟",
        "title": "春日散步",
        "slug": "spring-walk",
        "summary": "周末的河岸。",
        "cover": "articles/cover/spring.webp",
        "categoryId": 5,
        "tagIds": [
          8
        ],
        "articleType": 1,
        "visibility": 0,
        "isTop": 0,
        "allowComment": 1,
        "status": 2,
        "visitCount": 12,
        "publishTime": "2026-05-18 10:30:00",
        "trashTime": null,
        "purgeTime": null,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00",
        "coverUrl": "https://img.example.com/articles/cover/spring.webp"
      }
    ]
  }
}
```

**常见错误**　403 作者无权查询他人文章。

<a id="article-options"></a>
### 8.2 查询文章编辑选项

#### 8.2.1 基本信息

> 请求路径：/api/admin/articles/options
>
> 请求方式：GET
>
> 接口描述：只返回可见分类和标签，按显示顺序、ID 升序。隐藏的原有关联由文章详情回显。
>
> 访问权限：`blog:article:options`

新增关联只能选用现有可见项。编辑时可保留或移除原有隐藏项，移除后不能重新选用。新选隐藏项返回 409，分类或标签不存在返回 404。

#### 8.2.2 请求参数

无

请求参数样例：

```http
GET /api/admin/articles/options
```

#### 8.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- categories | object[] | 必须 | 可选分类 |
| \|- \|- id | number | 必须 | 分类 ID |
| \|- \|- name | string | 必须 | 分类名称 |
| \|- \|- slug | string | 必须 | 分类别名 |
| \|- tags | object[] | 必须 | 可选标签 |
| \|- \|- id | number | 必须 | 标签 ID |
| \|- \|- name | string | 必须 | 标签名称 |
| \|- \|- slug | string | 必须 | 标签别名 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "categories": [
      {
        "id": 5,
        "name": "随笔",
        "slug": "notes"
      }
    ],
    "tags": [
      {
        "id": 8,
        "name": "散步",
        "slug": "walk"
      }
    ]
  }
}
```

**常见错误**　403 无权读取编辑选项。

<a id="article-detail"></a>
### 8.3 回显文章和审核进度

#### 8.3.1 基本信息

> 请求路径：/api/admin/articles/{id}
>
> 请求方式：GET
>
> 接口描述：编辑页读取 Markdown、审核信息和已有分类标签。隐藏项标记为隐藏，只能保留或移除。查看回收站稿件时只读，不增加阅读量。
>
> 访问权限：全站用 `blog:article:details`，仅本人用 `blog:article:details:own`

[Blog 阅读详情](./blog.md#read)只返回过滤后的 HTML。后台编辑取原文，不调用阅读接口。

#### 8.3.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 文章 ID |

请求参数样例：

```http
GET /api/admin/articles/101
```

#### 8.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 文章 ID |
| \|- authorId | number | 必须 | 作者 ID |
| \|- authorName | string | 必须 | 作者昵称 |
| \|- title | string | 必须 | 文章标题 |
| \|- slug | string | 必须 | 唯一网址别名 |
| \|- summary | string | 非必须 | 文章摘要 |
| \|- cover | string | 非必须 | 封面对象键 |
| \|- categoryId | number | 非必须 | 单个分类 ID，空表示未分类 |
| \|- categoryName | string | 非必须 | 原分类名称，未分类时为空 |
| \|- categoryVisible | number | 非必须 | 原分类 1 可见，0 隐藏，未分类时为空 |
| \|- tagIds | number[] | 必须 | 关联标签 ID 列表 |
| \|- tags | object[] | 必须 | 按 tagIds 顺序回显原有关联，含隐藏项，无标签时为 [] |
| \|- \|- id | number | 必须 | 标签 ID |
| \|- \|- name | string | 必须 | 标签名称 |
| \|- \|- isVisible | number | 必须 | 1 可见，0 隐藏 |
| \|- articleType | number | 必须 | 1 原创，2 转载，3 翻译 |
| \|- visibility | number | 必须 | 0 公开，1 登录可见，2 仅作者和管理员可见 |
| \|- isTop | number | 必须 | 是否置顶，1 是，0 否 |
| \|- allowComment | number | 必须 | 本文是否允许评论，1 是，0 否 |
| \|- status | number | 必须 | 0 草稿，1 待审核，2 已发布，3 已驳回，4 已下架 |
| \|- visitCount | number | 必须 | 累计阅读量，非负整数 |
| \|- publishTime | string | 非必须 | 首次发布时间 |
| \|- trashTime | string | 非必须 | 回收时间，空表示未回收 |
| \|- purgeTime | string | 非必须 | 本次到期时间，空表示不自动清理或未回收 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 最近一次保存稿件的时间 |
| \|- originalAuthor | string | 非必须 | 转载或翻译时填写原作者 |
| \|- sourceUrl | string | 非必须 | 转载或翻译时填写原文链接 |
| \|- contentMd | string | 必须 | Markdown 正文 |
| \|- rejectReason | string | 非必须 | 本次驳回原因 |
| \|- firstPublicTime | string | 非必须 | 首次公开时间 |
| \|- coverUrl | string | 非必须 | 封面预览地址，无封面或文件已删除时为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 101,
    "authorId": 12,
    "authorName": "叶舟",
    "title": "春日散步",
    "slug": "spring-walk",
    "summary": "周末的河岸。",
    "cover": "articles/cover/spring.webp",
    "categoryId": 5,
    "categoryName": "随笔",
    "categoryVisible": 1,
    "tagIds": [
      8
    ],
    "tags": [
      {
        "id": 8,
        "name": "散步",
        "isVisible": 0
      }
    ],
    "articleType": 1,
    "visibility": 0,
    "isTop": 0,
    "allowComment": 1,
    "status": 2,
    "visitCount": 12,
    "publishTime": "2026-05-18 10:30:00",
    "trashTime": null,
    "purgeTime": null,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00",
    "originalAuthor": null,
    "sourceUrl": null,
    "contentMd": "## 河岸\n\n沿着小路走到桥下。",
    "rejectReason": null,
    "firstPublicTime": "2026-05-18 10:30:00",
    "coverUrl": "https://img.example.com/articles/cover/spring.webp"
  }
}
```

**常见错误**　403 无权查看他人稿件，404 稿件不存在。

<a id="article-add"></a>
### 8.4 新建文章并选择是否送审

#### 8.4.1 基本信息

> 请求路径：/api/admin/articles
>
> 请求方式：POST
>
> 接口描述：作者取自登录会话。保存草稿或直接送审，返回文章 ID。
>
> 访问权限：`blog:article:add`。提交本人稿件另需 `blog:article:submit`

封面和插图见[文章图片上传](#article-image)。新选封面须已登记为 `ARTICLE_COVER`，否则返回 400。后端将 Markdown 渲染为过滤后的 HTML，连同原文、主表和标签关联一起保存。转载和翻译需填写原作者和原文链接，原创稿不保留来源。审核结果和阅读量由服务端维护。

#### 8.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| title | string | 必须 | 文章标题，最多 255 个字符 |
| slug | string | 必须 | 唯一网址别名，最多 191 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |
| summary | string | 非必须 | 文章摘要，最多 500 个字符 |
| cover | string | 非必须 | 封面对象键，最多 512 个字符 |
| categoryId | number | 非必须 | 单个分类 ID，空表示未分类 |
| tagIds | number[] | 必须 | 标签 ID，去重保存，[] 表示无标签 |
| articleType | number | 必须 | 1 原创，2 转载，3 翻译 |
| originalAuthor | string | 非必须 | 转载或翻译时填写原作者，最多 128 个字符 |
| sourceUrl | string | 非必须 | 转载或翻译时填写原文链接，仅允许 HTTP(S)，最多 2048 个字符 |
| visibility | number | 必须 | 0 公开，1 登录可见，2 仅作者和管理员可见 |
| allowComment | number | 必须 | 本文是否允许评论，1 是，0 否 |
| contentMd | string | 必须 | Markdown 正文，UTF-8 最多 1 MB |
| submit | number | 必须 | 0 保存为草稿，1 同时提交本人文章审核 |

请求参数样例：

```http
POST /api/admin/articles
```

```json
{
  "title": "春日散步",
  "slug": "spring-walk",
  "summary": "周末的河岸。",
  "cover": "articles/cover/spring.webp",
  "categoryId": 5,
  "tagIds": [
    8
  ],
  "articleType": 1,
  "originalAuthor": null,
  "sourceUrl": null,
  "visibility": 0,
  "allowComment": 1,
  "contentMd": "## 河岸\n\n沿着小路走到桥下。",
  "submit": 1
}
```

#### 8.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 新文章 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 101
}
```

**常见错误**　403 无新增或送审权限，404 分类或标签不存在，409 别名已占用或选中了隐藏项。

<a id="article-edit"></a>
### 8.5 编辑文章并选择是否重新送审

#### 8.5.1 基本信息

> 请求路径：/api/admin/articles/{id}
>
> 请求方式：PUT
>
> 接口描述：完整保存现有稿件，已上线内容立即撤下。待审稿须先保存为草稿。重复送审返回 409，正文和标签保持不变。
>
> 访问权限：全站用 `blog:article:update`，仅本人用 `blog:article:update:own`。提交本人稿件另需 `blog:article:submit`

示例为作者重新送审，省略 `isTop`，保留已关联但后来隐藏的标签 `8`。只可编辑未回收的文章，保留作者和阅读量。正文和来源沿用[新建文章](#article-add)的规则。管理员编辑他人稿件时先存为草稿，再[直接发布](#article-publish)。

编辑送审时先按作者、回收状态和稿件状态更新文章。仅当主表更新 1 行时才保存正文和标签。若稿件已回收或已进入待审状态，整次修改回滚并返回 409。保存草稿时保留原驳回原因，送审时清空。封面文件已删除时，可保留原键或清空。

#### 8.5.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，文章 ID |
| title | string | 必须 | 请求体，文章标题，最多 255 个字符 |
| slug | string | 必须 | 请求体，唯一网址别名，最多 191 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |
| summary | string | 非必须 | 请求体，文章摘要，最多 500 个字符 |
| cover | string | 非必须 | 请求体，封面对象键，最多 512 个字符 |
| categoryId | number | 非必须 | 请求体，单个分类 ID，空表示未分类，可保留原隐藏分类 |
| tagIds | number[] | 必须 | 请求体，标签 ID，去重保存，[] 表示无标签，可保留原隐藏标签 |
| articleType | number | 必须 | 请求体，1 原创，2 转载，3 翻译 |
| originalAuthor | string | 非必须 | 请求体，转载或翻译时填写原作者，最多 128 个字符 |
| sourceUrl | string | 非必须 | 请求体，转载或翻译时填写原文链接，仅允许 HTTP(S)，最多 2048 个字符 |
| visibility | number | 必须 | 请求体，0 公开，1 登录可见，2 仅作者和管理员可见 |
| allowComment | number | 必须 | 请求体，本文是否允许评论，1 是，0 否 |
| contentMd | string | 必须 | 请求体，Markdown 正文，UTF-8 最多 1 MB |
| submit | number | 必须 | 请求体，0 保存为草稿，1 同时提交本人文章审核 |
| isTop | number | 非必须 | 请求体，全站编辑可传 1 置顶、0 取消。作者省略，保留原值 |

请求参数样例：

```http
PUT /api/admin/articles/101
```

```json
{
  "title": "春日散步",
  "slug": "spring-walk",
  "summary": "周末的河岸。",
  "cover": "articles/cover/spring.webp",
  "categoryId": 5,
  "tagIds": [
    8
  ],
  "articleType": 1,
  "originalAuthor": null,
  "sourceUrl": null,
  "visibility": 0,
  "allowComment": 1,
  "contentMd": "## 河岸\n\n沿着小路走到桥下，往前就是河湾。",
  "submit": 1
}
```

#### 8.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 分类或标签不存在，409 别名已占用、新增隐藏关联、重复送审或稿件已回收，403 无相应的编辑、置顶或送审权限。

<a id="article-review"></a>
### 8.6 审核文章

#### 8.6.1 基本信息

> 请求路径：/api/admin/articles/{id}/review
>
> 请求方式：PUT
>
> 接口描述：仅处理未回收的待审稿。通过即发布，驳回时记录原因。
>
> 访问权限：`blog:article:review`

审核通过只需审核权限。驳回时可传 `{"decision":3,"rejectReason":"请补充原文链接"}`。通过时填写非空驳回原因返回 400。

#### 8.6.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，文章 ID |
| decision | number | 必须 | 请求体，2 通过并发布，3 驳回 |
| rejectReason | string | 非必须 | 请求体，驳回时必填，通过时为空，最多 500 个字符 |

请求参数样例：

```http
PUT /api/admin/articles/101/review
```

```json
{
  "decision": 2,
  "rejectReason": null
}
```

#### 8.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 驳回原因缺失，409 稿件已处理或已回收。

<a id="article-publish"></a>
### 8.7 直接发布或下架文章

#### 8.7.1 基本信息

> 请求路径：/api/admin/articles/{id}/publication
>
> 请求方式：PUT
>
> 接口描述：仅可直接发布草稿或已下架文章，仅可下架已发布文章。首次发布写入发布时间，后续保留。
>
> 访问权限：发布用 `blog:article:publish`，下架用 `blog:article:offline`

下架时提交 `{"published":0}`。再次发布保留原首次发布时间和首次公开时间。

#### 8.7.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，文章 ID |
| published | number | 必须 | 请求体，1 发布，0 下架 |

请求参数样例：

```http
PUT /api/admin/articles/101/publication
```

```json
{
  "published": 1
}
```

#### 8.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　403 没有对应权限，409 文章已回收或当前状态不可操作。

<a id="article-trash"></a>
### 8.8 移入回收站或恢复为草稿

#### 8.8.1 基本信息

> 请求路径：/api/admin/articles/trash
>
> 请求方式：PUT
>
> 接口描述：按 ID 批量回收或恢复，逐篇核对归属。恢复后保留正文、分类、标签和两项首次时间。
>
> 访问权限：回收用 `blog:article:trash` 或 `blog:article:trash:own`，恢复用 `blog:article:restore` 或 `blog:article:restore:own`

移入时保留 slug，按当时的天数计算 `purgeTime`，重复回收成功且不延期。恢复时提交 `{"ids":[101],"inTrash":0}`，清空驳回原因、`trashTime` 和 `purgeTime`。作者批量操作中包含他人稿件时，整批拒绝。

#### 8.8.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 文章 ID 列表，每次 1～100 项 |
| inTrash | number | 必须 | 1 移入回收站，0 恢复为草稿 |

请求参数样例：

```http
PUT /api/admin/articles/trash
```

```json
{
  "ids": [
    101
  ],
  "inTrash": 1
}
```

#### 8.8.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　403 含无权操作的文章，409 恢复目标不在回收站。

<a id="article-retention"></a>
### 8.9 设置回收站保留天数

#### 8.9.1 基本信息

> 请求路径：/api/admin/articles/trash-days
>
> 请求方式：PUT
>
> 接口描述：回收站每天自动清理一次到期文章。默认保留 7 天，设为 0 后新移入的文章不自动清理。已有回收记录的到期时间保持不变。
>
> 访问权限：`blog:article:trash:config`

当前值见[站点设置](#site-detail)。到期时间表示文章从该时刻起可以自动删除。每天北京时间 03:20 执行一次清理任务，每次分批处理，每批最多 100 篇。定时任务在最终删除时再次确认文章仍在回收站，且到期时间不晚于本批查询时刻。文章恢复后重新移入回收站，按新到期时间判断。若本批回滚，本次任务结束，次日重新查询到期文章。已提交的批次不受影响。

#### 8.9.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| articleTrashDays | number | 必须 | 回收站保留天数，0 不自动清理，允许 0～65535 的整数 |

请求参数样例：

```http
PUT /api/admin/articles/trash-days
```

```json
{
  "articleTrashDays": 7
}
```

#### 8.9.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 天数须为 0 至 65535 的整数。

<a id="article-purge"></a>
### 8.10 永久删除回收站文章

#### 8.10.1 基本信息

> 请求路径：/api/admin/articles
>
> 请求方式：DELETE
>
> 接口描述：手动永久删除仍在回收站的文章，无需等到期。同时清理正文、评论、点赞和标签关联。保留分类、标签及历史访问记录。
>
> 访问权限：`blog:article:delete`

手动删除按去重后的 ID 核对整批目标，任一文章不在回收站时返回 409。永久删除保留文件登记，历史访问记录的 `articleId` 置空。手动删除和定时清理都要核对文章实际删除数与本批目标数。数量不符时整批回滚，正文、评论、点赞、标签关联和访问记录也一并恢复。

#### 8.10.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 回收站文章 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/articles
```

```json
{
  "ids": [
    101
  ]
}
```

#### 8.10.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　403 无永久删除权限，409 文章不在回收站。

<a id="comments"></a>
## 9. 评论管理

普通用户与作者的回复遵循评论审核开关，管理员通过后台以管理身份回复免审。主评论和回复均要求文章已发布、未回收且可读，全站和本文评论开关都开启。关闭开关后可继续查看已有讨论。删除评论时一并删除其全部下级回复。

[9.1 查询文章评论和回复](#comments-list) · [9.2 查询评论上下文](#comments-detail) · [9.3 回复文章评论](#comments-reply) · [9.4 查询本人回复的审核进度](#comments-progress) · [9.5 审核评论和回复](#comments-review) · [9.6 删除评论](#comments-delete)

<a id="comments-list"></a>
### 9.1 查询文章评论和回复

#### 9.1.1 基本信息

> 请求路径：/api/admin/comments
>
> 请求方式：GET
>
> 接口描述：管理员可查评论和回复。作者只看本人文章下已通过的内容。
>
> 访问权限：全站用 `blog:comment:list`，本人文章用 `blog:comment:list:own`

按发表时间、ID 倒序分页。只有 `blog:comment:list:own` 时可按正文关键字和本人文章 ID 筛选，结果仅包含本人文章下已通过的评论和回复。指定其他文章或传入 `status` 返回 403。查自己的待审和已通过回复用[回复进度](#comments-progress)。

#### 9.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 正文关键字，最多 100 个字符 |
| status | number | 非必须 | 0 待审核，1 已通过。仅全站列表可按状态筛选 |
| articleId | number | 非必须 | 所属文章 ID |

请求参数样例：

```http
GET /api/admin/comments?pageNum=1&pageSize=10&articleId=101
```

#### 9.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 评论 ID |
| \|- \|- articleId | number | 必须 | 文章 ID |
| \|- \|- articleTitle | string | 必须 | 文章标题 |
| \|- \|- userId | number | 必须 | 发言人 ID |
| \|- \|- nickname | string | 必须 | 发言人昵称 |
| \|- \|- rootId | number | 非必须 | 所属主记录 ID，主记录为空 |
| \|- \|- replyId | number | 非必须 | 直接回复目标 ID，主记录为空 |
| \|- \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- \|- createTime | string | 必须 | 发表时间 |
| \|- \|- content | string | 必须 | 评论正文 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 301,
        "articleId": 101,
        "articleTitle": "春日散步",
        "userId": 18,
        "nickname": "小林",
        "rootId": null,
        "replyId": null,
        "status": 1,
        "createTime": "2026-05-19 08:30:00",
        "content": "桥边的小路有多长？"
      }
    ]
  }
}
```

**常见错误**　403 作者越权查询。

<a id="comments-detail"></a>
### 9.2 查询评论上下文

#### 9.2.1 基本信息

> 请求路径：/api/admin/comments/{id}
>
> 请求方式：GET
>
> 接口描述：查看目标评论、所属主评论和直接回复对象，便于审核。
>
> 访问权限：`blog:comment:details`

#### 9.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 评论或回复 ID |

请求参数样例：

```http
GET /api/admin/comments/302
```

#### 9.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 评论 ID |
| \|- articleId | number | 必须 | 文章 ID |
| \|- articleTitle | string | 必须 | 文章标题 |
| \|- userId | number | 必须 | 发言人 ID |
| \|- nickname | string | 必须 | 发言人昵称 |
| \|- rootId | number | 非必须 | 所属主记录 ID，主记录为空 |
| \|- replyId | number | 非必须 | 直接回复目标 ID，主记录为空 |
| \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- createTime | string | 必须 | 发表时间 |
| \|- content | string | 必须 | 评论正文 |
| \|- rootContent | string | 非必须 | 主记录正文，当前为主记录时为空 |
| \|- replyContent | string | 非必须 | 直接回复目标的正文，主评论为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 302,
    "articleId": 101,
    "articleTitle": "春日散步",
    "userId": 12,
    "nickname": "叶舟",
    "rootId": 301,
    "replyId": 301,
    "status": 0,
    "createTime": "2026-05-19 09:00:00",
    "content": "从桥头到河湾约两公里。",
    "rootContent": "桥边的小路有多长？",
    "replyContent": "桥边的小路有多长？"
  }
}
```

**常见错误**　404 评论不存在。

<a id="comments-reply"></a>
### 9.3 回复文章评论

#### 9.3.1 基本信息

> 请求路径：/api/admin/comments/{id}/replies
>
> 请求方式：POST
>
> 接口描述：路径 ID 为直接目标，主评论由服务端推导。只能回复同篇文章下已通过的评论或回复。
>
> 访问权限：管理回复用 `blog:comment:reply`，作者用 `blog:comment:reply:own`

只有通过后台以 `blog:comment:reply` 回复才免审。仅有 `blog:comment:reply:own` 时须核对文章归属。示例为作者回复本人文章。默认待审，关闭评论审核后新回复直接通过。管理员回复直接通过，两种身份都受两个评论开放开关限制。

#### 9.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，直接回复的评论 ID |
| content | string | 必须 | 请求体，回复正文，最多 2000 个字符 |

请求参数样例：

```http
POST /api/admin/comments/301/replies
```

```json
{
  "content": "从桥头到河湾约两公里。"
}
```

#### 9.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 回复 ID |
| \|- status | number | 必须 | 0 待审核，1 已通过 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 302,
    "status": 0
  }
}
```

**常见错误**　403 评论已关闭或作者无权回复，404 文章不可读或目标不可见。

<a id="comments-progress"></a>
### 9.4 查询本人回复的审核进度

#### 9.4.1 基本信息

> 请求路径：/api/admin/comments/my-replies
>
> 请求方式：GET
>
> 接口描述：只查本人文章下由自己发出的待审核和已通过回复，已删除的回复不再显示。
>
> 访问权限：`blog:comment:progress:own`

#### 9.4.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| articleId | number | 必须 | 本人文章 ID |

请求参数样例：

```http
GET /api/admin/comments/my-replies?pageNum=1&pageSize=10&articleId=101
```

#### 9.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 评论 ID |
| \|- \|- articleId | number | 必须 | 文章 ID |
| \|- \|- replyId | number | 必须 | 直接回复目标 ID |
| \|- \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- \|- createTime | string | 必须 | 发表时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 302,
        "articleId": 101,
        "replyId": 301,
        "status": 0,
        "createTime": "2026-05-19 09:00:00"
      }
    ]
  }
}
```

**常见错误**　403 文章不属于本人。

<a id="comments-review"></a>
### 9.5 审核评论和回复

#### 9.5.1 基本信息

> 请求路径：/api/admin/comments/review
>
> 请求方式：PUT
>
> 接口描述：批量通过待审核的评论或回复。回复通过后按通知偏好通知直接被回复人。
>
> 访问权限：`blog:comment:review`

按请求中的 ID 数量校验 1～100 项，再去重并批量通过。任一记录不存在或已处理，整批回滚。重复审核不会重发通知。

回复首次审核通过或免审通过后，事务提交成功才按[订阅规则](blog.md#subscription)通知有阅读权的直接被回复人，跳过自回复。

审核接口仅用于通过。不通过的评论或回复由具备删除权限的管理员[永久删除](#comments-delete)。审核权限与删除权限独立。

#### 9.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 评论和回复 ID 列表，每次 1～100 项 |

请求参数样例：

```http
PUT /api/admin/comments/review
```

```json
{
  "ids": [
    302,
    303
  ]
}
```

#### 9.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 含已处理或不可审核的记录，整批不生效。

<a id="comments-delete"></a>
### 9.6 删除评论

#### 9.6.1 基本信息

> 请求路径：/api/admin/comments
>
> 请求方式：DELETE
>
> 接口描述：永久删除所选评论及其全部下级回复，包括待审核回复。保留其他分支。
>
> 访问权限：`blog:comment:delete`

可同时选择不同文章下的评论。选中相互包含的分支时只删除一次，已不存在的 ID 跳过。删除中间回复不会删除它的主评论和同级回复。

#### 9.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 评论 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/comments
```

```json
{
  "ids": [
    301
  ]
}
```

#### 9.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="messages"></a>
## 10. 留言管理

主留言决定整段讨论是否私密。主留言人可查看本人的讨论。查看他人的私密讨论需 `admin:access` 和 `blog:leave-word:details`，后台列表、审核、回复、删除还须具备各自动作权限。无管理查看权时，列表及计数排除其他人的私密讨论。

[10.1 查询与搜索留言](#messages-list) · [10.2 查询留言与回复详情](#messages-detail) · [10.3 审核主留言](#messages-review) · [10.4 管理员回复留言](#messages-reply) · [10.5 删除留言](#messages-delete)

<a id="messages-list"></a>
### 10.1 查询与搜索留言

#### 10.1.1 基本信息

> 请求路径：/api/admin/messages
>
> 请求方式：GET
>
> 接口描述：主留言和管理员回复按发表时间、ID 倒序分页。私密筛选和计数以主留言的可见范围为准。
>
> 访问权限：`blog:leave-word:list`

#### 10.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 正文关键字，最多 100 个字符 |
| status | number | 非必须 | 0 待审核，1 已通过 |
| isPrivate | number | 非必须 | 1 私密，0 公开 |

请求参数样例：

```http
GET /api/admin/messages?pageNum=1&pageSize=10&status=0
```

#### 10.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 留言 ID |
| \|- \|- userId | number | 必须 | 发言人 ID |
| \|- \|- nickname | string | 必须 | 发言人昵称 |
| \|- \|- rootId | number | 非必须 | 所属主记录 ID，主记录为空 |
| \|- \|- replyId | number | 非必须 | 直接回复目标 ID，主记录为空 |
| \|- \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- \|- createTime | string | 必须 | 发表时间 |
| \|- \|- content | string | 必须 | 留言正文 |
| \|- \|- isPrivate | number | 非必须 | 主留言 1 私密，0 公开。回复为空，继承主留言 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 403,
        "userId": 18,
        "nickname": "小林",
        "rootId": null,
        "replyId": null,
        "status": 0,
        "createTime": "2026-05-19 08:30:00",
        "content": "请问可以转载这篇文章吗？",
        "isPrivate": 1
      }
    ]
  }
}
```

**常见错误**　403 无权查看留言。

<a id="messages-detail"></a>
### 10.2 查询留言与回复详情

#### 10.2.1 基本信息

> 请求路径：/api/admin/messages/{id}
>
> 请求方式：GET
>
> 接口描述：按主留言或回复 ID 查询当前记录及讨论上下文。
>
> 访问权限：`blog:leave-word:details`

#### 10.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 留言或回复 ID |

请求参数样例：

```http
GET /api/admin/messages/404
```

#### 10.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 留言 ID |
| \|- userId | number | 必须 | 发言人 ID |
| \|- nickname | string | 必须 | 发言人昵称 |
| \|- rootId | number | 非必须 | 所属主记录 ID，主记录为空 |
| \|- replyId | number | 非必须 | 直接回复目标 ID，主记录为空 |
| \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- createTime | string | 必须 | 发表时间 |
| \|- content | string | 必须 | 留言正文 |
| \|- isPrivate | number | 非必须 | 主留言 1 私密，0 公开。回复为空，继承主留言 |
| \|- rootContent | string | 非必须 | 主记录正文，当前为主记录时为空 |
| \|- replyContent | string | 非必须 | 直接回复目标的正文，主留言为空 |
| \|- privateThread | number | 必须 | 整段讨论是否私密，1 是，0 否 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 404,
    "userId": 1,
    "nickname": "青叶",
    "rootId": 403,
    "replyId": 403,
    "status": 1,
    "createTime": "2026-05-19 09:00:00",
    "content": "可以，请注明作者和原文链接。",
    "isPrivate": null,
    "rootContent": "请问可以转载这篇文章吗？",
    "replyContent": "请问可以转载这篇文章吗？",
    "privateThread": 1
  }
}
```

**常见错误**　404 留言不存在或不可见。

<a id="messages-review"></a>
### 10.3 审核主留言

#### 10.3.1 基本信息

> 请求路径：/api/admin/messages/review
>
> 请求方式：PUT
>
> 接口描述：仅批量通过可见的待审主留言。更新行数与去重后的 ID 数不符时整批回滚，私密范围不变。
>
> 访问权限：`blog:leave-word:review`

审核接口仅用于通过。不通过的留言由具备删除权限的管理员[永久删除](#messages-delete)。审核权限与删除权限独立。

#### 10.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 主留言 ID 列表，每次 1～100 项 |

请求参数样例：

```http
PUT /api/admin/messages/review
```

```json
{
  "ids": [
    403
  ]
}
```

#### 10.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 含已处理或不可审核的记录，整批不生效。

<a id="messages-reply"></a>
### 10.4 管理员回复留言

#### 10.4.1 基本信息

> 请求路径：/api/admin/messages/{id}/replies
>
> 请求方式：POST
>
> 接口描述：管理员回复免审。目标或主留言未通过或已删除时返回 404。仅插入 1 行并提交成功后异步通知。
>
> 访问权限：`blog:leave-word:reply`，处理他人的私密讨论另需 `blog:leave-word:details`

示例假定主留言已通过审核。回复继承主留言的私密范围。插入 0 行或事务回滚时不返回回复 ID，也不发信。发信前复核讨论可见性和直接被回复人的[订阅资格](./blog.md#subscription)。不通知自己。私密邮件不附双方正文或回复人资料。

#### 10.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，要回复的主留言或管理员回复 ID |
| content | string | 必须 | 请求体，回复正文，最多 2000 个字符 |

请求参数样例：

```http
POST /api/admin/messages/403/replies
```

```json
{
  "content": "可以，请注明作者和原文链接。"
}
```

#### 10.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 管理员回复 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 404
}
```

**常见错误**　403 留言已关闭或无权回复，404 目标未通过或已删除。

<a id="messages-delete"></a>
### 10.5 删除留言

#### 10.5.1 基本信息

> 请求路径：/api/admin/messages
>
> 请求方式：DELETE
>
> 接口描述：删除主留言时永久删除整段讨论。删除回复时只删除该回复及其全部下级。跳过不存在的记录，越权时整批不删除。
>
> 访问权限：`blog:leave-word:delete`

#### 10.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 留言 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/messages
```

```json
{
  "ids": [
    403
  ]
}
```

#### 10.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项，403 无权删除该讨论。

<a id="links"></a>
## 11. 友链与分组

[Blog 友链申请](./blog.md#link-apply)要求邮箱已验证，同一 IP 每 60 秒最多申请 10 次。申请默认待审，后台可直接添加。前台只展示审核通过且可见的友链。分组和组内友链各自排序，未分组放在最后。

[11.1 查询友链分组](#link-groups-list) · [11.2 新增友链分组](#link-groups-add) · [11.3 修改友链分组](#link-groups-edit) · [11.4 调整友链分组顺序](#link-groups-order) · [11.5 删除友链分组](#link-groups-delete) · [11.6 查询与搜索友链](#links-list) · [11.7 查询友链详情](#links-detail) · [11.8 新增友链](#links-add) · [11.9 编辑友链](#links-edit) · [11.10 调整友链顺序](#links-order) · [11.11 显示或隐藏友链](#links-visible) · [11.12 删除友链](#links-delete) · [11.13 审核友链申请](#links-review)

<a id="link-groups-list"></a>
### 11.1 查询友链分组

#### 11.1.1 基本信息

> 请求路径：/api/admin/link-groups
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序列出全部分组，供编辑和审核选择。
>
> 访问权限：`blog:link:group:list`

#### 11.1.2 请求参数

无

请求参数样例：

```http
GET /api/admin/link-groups
```

#### 11.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 友链分组列表 |
| \|- id | number | 必须 | 友链分组 ID |
| \|- name | string | 必须 | 友链分组名称，不能重名 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 9,
      "name": "摄影",
      "orderNum": 1
    }
  ]
}
```

**常见错误**　403 缺少查看权限。

<a id="link-groups-add"></a>
### 11.2 新增友链分组

#### 11.2.1 基本信息

> 请求路径：/api/admin/link-groups
>
> 请求方式：POST
>
> 接口描述：新建友链分组，默认排序为 0。
>
> 访问权限：`blog:link:group:add`

#### 11.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 友链分组名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
POST /api/admin/link-groups
```

```json
{
  "name": "摄影"
}
```

#### 11.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 友链分组 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 9
}
```

**常见错误**　400 名称为空或超过 64 个字符，409 名称已存在。

<a id="link-groups-edit"></a>
### 11.3 修改友链分组

#### 11.3.1 基本信息

> 请求路径：/api/admin/link-groups/{id}
>
> 请求方式：PUT
>
> 接口描述：修改名称，保留排序和关联。
>
> 访问权限：`blog:link:group:update`

#### 11.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，友链分组 ID |
| name | string | 必须 | 请求体，友链分组名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
PUT /api/admin/link-groups/9
```

```json
{
  "name": "摄影与旅行"
}
```

#### 11.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 ID 或名称无效，404 分组不存在，409 名称已存在。

<a id="link-groups-order"></a>
### 11.4 调整友链分组顺序

#### 11.4.1 基本信息

> 请求路径：/api/admin/link-groups/order
>
> 请求方式：PUT
>
> 接口描述：只更新提交的分组，同序按 ID 升序。任一分组不存在时整批回滚。
>
> 访问权限：`blog:link:group:sort`

#### 11.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 友链分组 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/link-groups/order
```

```json
{
  "items": [
    {
      "id": 8,
      "orderNum": 1
    },
    {
      "id": 9,
      "orderNum": 1
    }
  ]
}
```

#### 11.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项无效或 ID 重复，404 分组不存在。

<a id="link-groups-delete"></a>
### 11.5 删除友链分组

#### 11.5.1 基本信息

> 请求路径：/api/admin/link-groups
>
> 请求方式：DELETE
>
> 接口描述：分组 ID 去重后批量删除，跳过不存在的分组。原组内友链移到未分组，审核状态、显隐和组内顺序不变。
>
> 访问权限：`blog:link:group:delete`

#### 11.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 友链分组 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/link-groups
```

```json
{
  "ids": [
    8,
    9
  ]
}
```

#### 11.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 ID 列表为空、超过 100 项或含无效 ID。

<a id="links-list"></a>
### 11.6 查询与搜索友链

#### 11.6.1 基本信息

> 请求路径：/api/admin/links
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序分页。按网站名称或网址原文搜索，可同时筛选审核状态、分组和显隐。
>
> 访问权限：`blog:link:list`

#### 11.6.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 网站名称或网址，最多 100 个字符 |
| status | number | 非必须 | 0 待审核，1 已通过 |
| groupId | number | 非必须 | 分组 ID |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/links?pageNum=1&pageSize=10&keyword=hill&status=1&groupId=9&isVisible=1
```

#### 11.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 友链 ID |
| \|- \|- name | string | 必须 | 网站名称 |
| \|- \|- url | string | 必须 | 网站 HTTP(S) 地址 |
| \|- \|- description | string | 非必须 | 网站简介 |
| \|- \|- logo | string | 非必须 | Logo 对象键或稳定图片地址 |
| \|- \|- logoUrl | string | 非必须 | Logo 预览地址 |
| \|- \|- groupId | number | 非必须 | 分组 ID，空表示未分组 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 501,
        "name": "山间小站",
        "url": "https://hill.example.com",
        "description": "徒步与摄影",
        "logo": "https://hill.example.com/logo.png",
        "logoUrl": "https://hill.example.com/logo.png",
        "groupId": 9,
        "orderNum": 1,
        "isVisible": 1,
        "status": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="links-detail"></a>
### 11.7 查询友链详情

#### 11.7.1 基本信息

> 请求路径：/api/admin/links/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 查询友链，仅此接口返回申请人 ID 和当前已验证邮箱。
>
> 访问权限：`blog:link:details`

#### 11.7.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 友链 ID |

请求参数样例：

```http
GET /api/admin/links/501
```

#### 11.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 友链 ID |
| \|- name | string | 必须 | 网站名称 |
| \|- url | string | 必须 | 网站 HTTP(S) 地址 |
| \|- description | string | 非必须 | 网站简介 |
| \|- logo | string | 非必须 | Logo 对象键或稳定图片地址 |
| \|- logoUrl | string | 非必须 | Logo 预览地址 |
| \|- groupId | number | 非必须 | 分组 ID，空表示未分组 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- status | number | 必须 | 0 待审核，1 已通过 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- userId | number | 非必须 | 申请人 ID，直接添加或账号删除时为空 |
| \|- contactEmail | string | 非必须 | 申请人当前已验证邮箱，账号不存在或邮箱未验证时为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 501,
    "name": "山间小站",
    "url": "https://hill.example.com",
    "description": "徒步与摄影",
    "logo": "https://hill.example.com/logo.png",
    "logoUrl": "https://hill.example.com/logo.png",
    "groupId": 9,
    "orderNum": 1,
    "isVisible": 1,
    "status": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00",
    "userId": 18,
    "contactEmail": "lin@example.com"
  }
}
```

**常见错误**　404 友链不存在。

<a id="links-add"></a>
### 11.8 新增友链

#### 11.8.1 基本信息

> 请求路径：/api/admin/links
>
> 请求方式：POST
>
> 接口描述：直接添加即通过，默认显示、排序为 0，申请人为空。
>
> 访问权限：`blog:link:add`

Logo 可填写稳定的 HTTP(S) 图片地址，或使用[友链图片上传](#link-image)返回且仍登记为 `LINK_LOGO` 的对象键。外链直接返回，服务端不下载图片。

#### 11.8.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 网站名称，最多 100 个字符 |
| url | string | 必须 | 网站 HTTP(S) 地址，最多 2048 个字符 |
| description | string | 非必须 | 网站简介，最多 500 个字符 |
| logo | string | 非必须 | Logo 对象键或稳定图片地址，最多 2048 个字符 |
| groupId | number | 非必须 | 分组 ID，空表示未分组 |

请求参数样例：

```http
POST /api/admin/links
```

```json
{
  "name": "云端小屋",
  "url": "https://cloud.example.com",
  "description": "徒步与摄影",
  "logo": "links/cloud.webp",
  "groupId": 9
}
```

#### 11.8.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 友链 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 502
}
```

**常见错误**　400 网址或 Logo 无效，404 分组不存在。

<a id="links-edit"></a>
### 11.9 编辑友链

#### 11.9.1 基本信息

> 请求路径：/api/admin/links/{id}
>
> 请求方式：PUT
>
> 接口描述：修改网站资料和分组，可清空简介、Logo 和分组。保留申请人、审核状态、显隐和顺序。
>
> 访问权限：`blog:link:update`

已删除的文件可保留原对象键，预览地址为 `null`。更换图片时按新增规则检查。

#### 11.9.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，友链 ID |
| name | string | 必须 | 请求体，网站名称，最多 100 个字符 |
| url | string | 必须 | 请求体，网站 HTTP(S) 地址，最多 2048 个字符 |
| description | string | 非必须 | 请求体，网站简介，最多 500 个字符 |
| logo | string | 非必须 | 请求体，Logo 对象键或稳定图片地址，最多 2048 个字符 |
| groupId | number | 非必须 | 请求体，分组 ID，空表示未分组 |

请求参数样例：

```http
PUT /api/admin/links/501
```

```json
{
  "name": "山间小站",
  "url": "https://hill.example.com",
  "description": "分享周末徒步路线和风景照。",
  "logo": "https://hill.example.com/logo.png",
  "groupId": 9
}
```

#### 11.9.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 网址或 Logo 无效，404 友链或分组不存在。

<a id="links-order"></a>
### 11.10 调整友链顺序

#### 11.10.1 基本信息

> 请求路径：/api/admin/links/order
>
> 请求方式：PUT
>
> 接口描述：只调整提交项在各自分组内的顺序，同序按 ID 升序。任一友链不存在时整批回滚。
>
> 访问权限：`blog:link:sort`

#### 11.10.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 友链 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/links/order
```

```json
{
  "items": [
    {
      "id": 501,
      "orderNum": 1
    }
  ]
}
```

#### 11.10.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复，404 友链不存在。

<a id="links-visible"></a>
### 11.11 显示或隐藏友链

#### 11.11.1 基本信息

> 请求路径：/api/admin/links/visibility
>
> 请求方式：PUT
>
> 接口描述：按去重后的 ID 批量设置显隐，保留原排序。任一友链不存在时整批回滚。
>
> 访问权限：`blog:link:visible`

#### 11.11.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 友链 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/links/visibility
```

```json
{
  "ids": [
    501
  ],
  "isVisible": 0
}
```

#### 11.11.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态，404 友链不存在。

<a id="links-delete"></a>
### 11.12 删除友链

#### 11.12.1 基本信息

> 请求路径：/api/admin/links
>
> 请求方式：DELETE
>
> 接口描述：按去重后的 ID 批量删除，跳过不存在的友链。保留分组、文件和申请限流计数。
>
> 访问权限：`blog:link:delete`

#### 11.12.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 友链 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/links
```

```json
{
  "ids": [
    501
  ]
}
```

#### 11.12.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="links-review"></a>
### 11.13 审核友链申请

#### 11.13.1 基本信息

> 请求路径：/api/admin/links/review
>
> 请求方式：PUT
>
> 接口描述：按去重后的 ID 批量通过待审申请并分组。任一申请不存在或已处理时整批回滚。
>
> 访问权限：`blog:link:review`

申请人联系邮箱仅在[友链详情](#links-detail)显示。审核保留显隐和排序，未指定分组时清空原分组。

审核接口仅用于通过。不通过的友链申请由具备删除权限的管理员[永久删除](#links-delete)。审核权限与删除权限独立。

#### 11.13.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 友链申请 ID 列表，每次 1～100 项 |
| groupId | number | 非必须 | 通过时分配的分组 ID，空表示未分组 |

请求参数样例：

```http
PUT /api/admin/links/review
```

```json
{
  "ids": [
    501,
    503
  ],
  "groupId": 9
}
```

#### 11.13.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 参数无效，404 分组不存在，409 含不存在或已处理的申请，整批不生效。

<a id="site"></a>
## 12. 站点设置与站长资料

网站和站长各有一份资料。每张表单只更新本节列出的字段。图片字段只保存[站点图片上传](#site-image)返回的对象键。新选图片未登记或用途与字段不符时，整张表单返回 400。文件已删除时可以原样提交旧键或传 `null` 清除。保存成功后，[Home 和 Blog](./home.md#site) 下次读取即可看到新资料和开放开关。

[12.1 查询站点设置](#site-detail) · [12.2 编辑网站资料](#site-edit) · [12.3 编辑站长资料](#owner) · [12.4 设置开放开关](#features) · [12.5 设置审核开关](#reviews) · [12.6 设置日志保留天数](#log-retention)

<a id="site-detail"></a>
### 12.1 查询站点设置

#### 12.1.1 基本信息

> 请求路径：/api/admin/site
>
> 请求方式：GET
>
> 接口描述：读取网站资料、站长资料、开放和审核开关，以及回收站、登录日志和操作日志的保留天数。图片同时返回对象键和一小时有效的预览地址。
>
> 访问权限：`system:website:details`

[回收站保留天数](#article-retention)由文章管理设置。登录日志与操作日志的[保留天数](#log-retention)分别设置。

#### 12.1.2 请求参数

无

请求参数样例：

```http
GET /api/admin/site
```

#### 12.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- siteName | string | 必须 | 网站名称 |
| \|- description | string | 非必须 | 网站简介 |
| \|- logo | string | 非必须 | 网站 Logo 对象键 |
| \|- logoUrl | string | 非必须 | Logo 预览地址 |
| \|- favicon | string | 非必须 | 浏览器图标对象键 |
| \|- faviconUrl | string | 非必须 | 网站图标预览地址 |
| \|- recordInfo | string | 非必须 | 备案信息 |
| \|- startTime | string | 非必须 | 建站时间 |
| \|- headerNotification | string | 非必须 | 顶部通知 |
| \|- sidebarAnnouncement | string | 非必须 | 侧栏公告 |
| \|- footerCopyright | string | 非必须 | 页脚版权 |
| \|- owner | object | 必须 | 独立的站长资料卡 |
| \|- \|- nickname | string | 非必须 | 站长公开昵称 |
| \|- \|- avatar | string | 非必须 | 站长头像对象键 |
| \|- \|- avatarUrl | string | 非必须 | 头像预览地址 |
| \|- \|- intro | string | 非必须 | 站长简介 |
| \|- \|- cardBackground | string | 非必须 | 资料卡背景图对象键 |
| \|- \|- cardBackgroundUrl | string | 非必须 | 资料卡背景预览地址 |
| \|- commentEnabled | number | 必须 | 评论和回复，1 开启，0 关闭 |
| \|- guestbookEnabled | number | 必须 | 留言和回复，1 开启，0 关闭 |
| \|- linkApplyEnabled | number | 必须 | 友链申请，1 开启，0 关闭，申请还需登录并验证邮箱 |
| \|- commentReview | number | 必须 | 评论和作者回复审核，1 开启，0 关闭 |
| \|- guestbookReview | number | 必须 | 主留言审核，1 开启，0 关闭 |
| \|- articleTrashDays | number | 必须 | 回收站保留天数，0 不自动清理 |
| \|- loginLogRetentionDays | number | 必须 | 登录日志保留天数，0 不自动清理 |
| \|- operationLogRetentionDays | number | 必须 | 操作日志保留天数，0 不自动清理 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "siteName": "DriftingLeaves",
    "description": "记录沿途风景和开发笔记。",
    "logo": "site/02b43f5fbbd54b9eb735270fb2130ad2.webp",
    "logoUrl": "https://img.example.com/site/02b43f5fbbd54b9eb735270fb2130ad2.webp?signature=example",
    "favicon": "site/01bbd764568a4aedbd9c5080a13a64d5.png",
    "faviconUrl": "https://img.example.com/site/01bbd764568a4aedbd9c5080a13a64d5.png?signature=example",
    "recordInfo": null,
    "startTime": "2025-09-01 00:00:00",
    "headerNotification": "欢迎来访",
    "sidebarAnnouncement": "每周六更新。",
    "footerCopyright": "© 2026 DriftingLeaves",
    "owner": {
      "nickname": "青叶",
      "avatar": "owner/f5f6d42a2b2f46128ad64b703f7beaea.webp",
      "avatarUrl": "https://img.example.com/owner/f5f6d42a2b2f46128ad64b703f7beaea.webp?signature=example",
      "intro": "喜欢散步和写代码。",
      "cardBackground": "owner/2bdaeefa49934a438748efa65a36546d.webp",
      "cardBackgroundUrl": "https://img.example.com/owner/2bdaeefa49934a438748efa65a36546d.webp?signature=example"
    },
    "commentEnabled": 1,
    "guestbookEnabled": 1,
    "linkApplyEnabled": 1,
    "commentReview": 1,
    "guestbookReview": 1,
    "articleTrashDays": 7,
    "loginLogRetentionDays": 90,
    "operationLogRetentionDays": 180
  }
}
```

**常见错误**　403 没有查看站点设置的权限。

<a id="site-edit"></a>
### 12.2 编辑网站资料

#### 12.2.1 基本信息

> 请求路径：/api/admin/site/profile
>
> 请求方式：PUT
>
> 接口描述：更新名称、简介、备案、建站时间、公告、版权和网站图片。新发邮件使用最新网站名称和页脚版权。新选 Logo 和浏览器图标须分别来自 LOGO 和 FAVICON 上传。
>
> 访问权限：`system:website:update`

#### 12.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| siteName | string | 必须 | 网站名称，最多 100 个字符 |
| description | string | 非必须 | 网站简介，最多 500 个字符 |
| logo | string | 非必须 | 网站 Logo 对象键，最多 512 个字符 |
| favicon | string | 非必须 | 浏览器图标对象键，最多 512 个字符 |
| recordInfo | string | 非必须 | 备案信息，最多 255 个字符 |
| startTime | string | 非必须 | 建站时间 |
| headerNotification | string | 非必须 | 顶部通知，最多 255 个字符 |
| sidebarAnnouncement | string | 非必须 | 侧栏公告，最多 1000 个字符 |
| footerCopyright | string | 非必须 | 页脚版权，最多 255 个字符 |

请求参数样例：

```http
PUT /api/admin/site/profile
```

```json
{
  "siteName": "DriftingLeaves",
  "description": "记录沿途风景和开发笔记。",
  "logo": "site/02b43f5fbbd54b9eb735270fb2130ad2.webp",
  "favicon": "site/01bbd764568a4aedbd9c5080a13a64d5.png",
  "recordInfo": null,
  "startTime": "2025-09-01 00:00:00",
  "headerNotification": "欢迎来访",
  "sidebarAnnouncement": "每周六更新。",
  "footerCopyright": "© 2026 DriftingLeaves"
}
```

#### 12.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 网站名称为空、建站时间无效或图片引用无效。

<a id="owner"></a>
### 12.3 编辑站长资料

#### 12.3.1 基本信息

> 请求路径：/api/admin/site/owner
>
> 请求方式：PUT
>
> 接口描述：独立维护站长昵称、头像、简介和资料卡背景图，不修改登录账号。新选头像和背景图须分别来自 AVATAR 和 BACKGROUND 上传。
>
> 访问权限：`system:website:owner:update`

#### 12.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| nickname | string | 非必须 | 站长公开昵称，最多 64 个字符 |
| avatar | string | 非必须 | 站长头像对象键，最多 512 个字符 |
| intro | string | 非必须 | 站长简介，最多 500 个字符 |
| cardBackground | string | 非必须 | 资料卡背景图对象键，最多 512 个字符 |

请求参数样例：

```http
PUT /api/admin/site/owner
```

```json
{
  "nickname": "青叶",
  "avatar": "owner/f5f6d42a2b2f46128ad64b703f7beaea.webp",
  "intro": "喜欢散步和写代码。",
  "cardBackground": "owner/2bdaeefa49934a438748efa65a36546d.webp"
}
```

#### 12.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 图片引用无效。

<a id="features"></a>
### 12.4 设置开放开关

#### 12.4.1 基本信息

> 请求路径：/api/admin/site/features
>
> 请求方式：PUT
>
> 接口描述：三个开关默认开启。关闭后停止对应的新增操作，含管理员回复。已有公开内容继续展示，文章点赞不受影响。
>
> 访问权限：`system:website:feature:update`

#### 12.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| commentEnabled | number | 必须 | 评论和回复，1 开启，0 关闭 |
| guestbookEnabled | number | 必须 | 留言和回复，1 开启，0 关闭 |
| linkApplyEnabled | number | 必须 | 友链申请，1 开启，0 关闭 |

请求参数样例：

```http
PUT /api/admin/site/features
```

```json
{
  "commentEnabled": 1,
  "guestbookEnabled": 1,
  "linkApplyEnabled": 1
}
```

#### 12.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 开关只能为 0 或 1。

<a id="reviews"></a>
### 12.5 设置审核开关

#### 12.5.1 基本信息

> 请求路径：/api/admin/site/reviews
>
> 请求方式：PUT
>
> 接口描述：两项默认开启，只决定新内容的初始状态。管理员回复免审，历史待审内容、文章投稿审核和友链申请审核保持原规则。
>
> 访问权限：`system:website:review:update`

#### 12.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| commentReview | number | 必须 | 评论和作者回复审核，1 开启，0 关闭 |
| guestbookReview | number | 必须 | 主留言审核，1 开启，0 关闭 |

请求参数样例：

```http
PUT /api/admin/site/reviews
```

```json
{
  "commentReview": 1,
  "guestbookReview": 1
}
```

#### 12.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 开关只能为 0 或 1。

<a id="log-retention"></a>
### 12.6 设置日志保留天数

#### 12.6.1 基本信息

> 请求路径：/api/admin/site/log-retention
>
> 请求方式：PUT
>
> 接口描述：同时保存登录日志和操作日志各自的保留天数，默认均为 90 天。设为 0 只关闭对应日志的自动清理。每天北京时间 03:00 清理登录日志，03:10 清理操作日志。
>
> 访问权限：`system:website:log-retention:update`

当前值见[站点设置](#site-detail)。两项均必填，保存时不修改回收站保留天数。每个任务执行时读取对应的最新保留天数，用执行时间减去保留天数得到截止时间，已有日志也按新期限处理。未初始化站点时跳过清理。

登录日志按登录时间判断，操作日志按操作时间判断。只删除早于截止时间的记录，等于截止时间的记录保留。从最早的记录开始，每批最多删除 500 条，单批删除不足 500 条时结束，单次任务没有总条数上限。

#### 12.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| loginLogRetentionDays | number | 必须 | 登录日志保留天数，0 不自动清理，允许 0～65535 的整数 |
| operationLogRetentionDays | number | 必须 | 操作日志保留天数，0 不自动清理，允许 0～65535 的整数 |

请求参数样例：

```http
PUT /api/admin/site/log-retention
```

```json
{
  "loginLogRetentionDays": 90,
  "operationLogRetentionDays": 180
}
```

#### 12.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 天数须为 0 至 65535 的整数。

<a id="social-links"></a>
## 13. 社交链接

[Home、Blog、CV](./home.md#social) 共用可见项。内置图标选择前端支持的名称，自定义图标和二维码填[上传](#social-image)返回的对象键。公开邮箱单独填写，不读取账号绑定信息。保存后，三端下次请求即可读取新内容。

- 内置图标名以英文字母或数字开头，其余字符可用英文字母、数字、下划线和短横线。自定义图标用 `ICON` 上传，二维码用 `QR` 上传，两个用途不能混用。
- 打开网址只接受含主机名的 HTTP(S) 地址。发送邮件填写纯邮箱地址，不含 `mailto:` 前缀。复制账号填写非空文本。
- 图片已删除时，后台保留原键，预览地址返回 `null`。编辑时只有类型和原键都未改变才能保留该引用。新选图片未登记或用途错误返回 400。

[13.1 查询与搜索社交链接](#social-links-list) · [13.2 查询社交链接详情](#social-links-detail) · [13.3 新增社交链接](#social-links-add) · [13.4 编辑社交链接](#social-links-edit) · [13.5 调整社交链接顺序](#social-links-order) · [13.6 显示或隐藏社交链接](#social-links-visible) · [13.7 删除社交链接](#social-links-delete)

<a id="social-links-list"></a>
### 13.1 查询与搜索社交链接

#### 13.1.1 基本信息

> 请求路径：/api/admin/social-links
>
> 请求方式：GET
>
> 接口描述：按名称、动作类型和显示状态筛选社交链接，按显示顺序、ID 升序分页。
>
> 访问权限：`system:social-link:list`

#### 13.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 名称关键字，最多 100 个字符 |
| actionType | number | 非必须 | 动作类型，1 至 4 |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/social-links?pageNum=1&pageSize=10&keyword=GitHub&actionType=1&isVisible=1
```

#### 13.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 社交链接 ID |
| \|- \|- name | string | 必须 | 链接名称 |
| \|- \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- \|- icon | string | 必须 | 内置图标名或图片对象键 |
| \|- \|- iconUrl | string | 非必须 | 自定义图标预览地址，内置图标为空 |
| \|- \|- actionType | number | 必须 | 1 打开网址，2 发送邮件，3 展示二维码，4 复制账号 |
| \|- \|- actionValue | string | 必须 | 依次为 HTTP(S) 网址、纯邮箱地址、二维码对象键或账号文本 |
| \|- \|- actionUrl | string | 非必须 | 仅展示二维码时返回图片预览地址，其他动作为空 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 41,
        "name": "GitHub",
        "iconType": 1,
        "icon": "github",
        "iconUrl": null,
        "actionType": 1,
        "actionValue": "https://github.com/example",
        "actionUrl": null,
        "orderNum": 1,
        "isVisible": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="social-links-detail"></a>
### 13.2 查询社交链接详情

#### 13.2.1 基本信息

> 请求路径：/api/admin/social-links/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取社交链接详情。图片已删除时保留原对象键，预览地址为空。
>
> 访问权限：`system:social-link:details`

#### 13.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 社交链接 ID |

请求参数样例：

```http
GET /api/admin/social-links/41
```

#### 13.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 社交链接 ID |
| \|- name | string | 必须 | 链接名称 |
| \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- icon | string | 必须 | 内置图标名或图片对象键 |
| \|- iconUrl | string | 非必须 | 自定义图标预览地址，内置图标为空 |
| \|- actionType | number | 必须 | 1 打开网址，2 发送邮件，3 展示二维码，4 复制账号 |
| \|- actionValue | string | 必须 | 依次为 HTTP(S) 网址、纯邮箱地址、二维码对象键或账号文本 |
| \|- actionUrl | string | 非必须 | 仅展示二维码时返回图片预览地址，其他动作为空 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 41,
    "name": "GitHub",
    "iconType": 1,
    "icon": "github",
    "iconUrl": null,
    "actionType": 1,
    "actionValue": "https://github.com/example",
    "actionUrl": null,
    "orderNum": 1,
    "isVisible": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 社交链接不存在。

<a id="social-links-add"></a>
### 13.3 新增社交链接

#### 13.3.1 基本信息

> 请求路径：/api/admin/social-links
>
> 请求方式：POST
>
> 接口描述：按图标类型和动作类型填写对应值。新图片须已登记且用途匹配。默认显示，排序为 0。
>
> 访问权限：`system:social-link:add`

#### 13.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 链接名称，最多 64 个字符 |
| iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| icon | string | 必须 | 内置图标名或图片对象键，最多 512 个字符 |
| actionType | number | 必须 | 1 打开网址，2 发送邮件，3 展示二维码，4 复制账号 |
| actionValue | string | 必须 | 依次为 HTTP(S) 网址、纯邮箱地址、二维码对象键或账号文本，最多 2048 个字符 |

请求参数样例：

```http
POST /api/admin/social-links
```

```json
{
  "name": "GitHub",
  "iconType": 1,
  "icon": "github",
  "actionType": 1,
  "actionValue": "https://github.com/example"
}
```

#### 13.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 社交链接 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 41
}
```

**常见错误**　400 图标或动作值与类型不符。

<a id="social-links-edit"></a>
### 13.4 编辑社交链接

#### 13.4.1 基本信息

> 请求路径：/api/admin/social-links/{id}
>
> 请求方式：PUT
>
> 接口描述：修改图标或动作时，同时替换对应的值。保留排序和显示状态。
>
> 访问权限：`system:social-link:update`

#### 13.4.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，社交链接 ID |
| name | string | 必须 | 请求体，链接名称，最多 64 个字符 |
| iconType | number | 必须 | 请求体，1 内置图标，2 自定义图片 |
| icon | string | 必须 | 请求体，内置图标名或图片对象键，最多 512 个字符 |
| actionType | number | 必须 | 请求体，1 打开网址，2 发送邮件，3 展示二维码，4 复制账号 |
| actionValue | string | 必须 | 请求体，依次为 HTTP(S) 网址、纯邮箱地址、二维码对象键或账号文本，最多 2048 个字符 |

请求参数样例：

```http
PUT /api/admin/social-links/41
```

```json
{
  "name": "公众号",
  "iconType": 2,
  "icon": "social/chat.webp",
  "actionType": 3,
  "actionValue": "social/qr.webp"
}
```

#### 13.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 社交链接不存在。400 图标或动作值与类型不符。

<a id="social-links-order"></a>
### 13.5 调整社交链接顺序

#### 13.5.1 基本信息

> 请求路径：/api/admin/social-links/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。任一链接不存在时整批回滚。
>
> 访问权限：`system:social-link:sort`

#### 13.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 社交链接 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/social-links/order
```

```json
{
  "items": [
    {
      "id": 41,
      "orderNum": 1
    }
  ]
}
```

#### 13.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复。404 社交链接不存在。

<a id="social-links-visible"></a>
### 13.6 显示或隐藏社交链接

#### 13.6.1 基本信息

> 请求路径：/api/admin/social-links/visibility
>
> 请求方式：PUT
>
> 接口描述：批量切换社交链接的展示状态，保留原排序。任一链接不存在时整批回滚。
>
> 访问权限：`system:social-link:visible`

#### 13.6.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 社交链接 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/social-links/visibility
```

```json
{
  "ids": [
    41
  ],
  "isVisible": 0
}
```

#### 13.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态。404 社交链接不存在。

<a id="social-links-delete"></a>
### 13.7 删除社交链接

#### 13.7.1 基本信息

> 请求路径：/api/admin/social-links
>
> 请求方式：DELETE
>
> 接口描述：按 ID 批量删除社交链接，跳过不存在的记录，保留已上传图片。
>
> 访问权限：`system:social-link:delete`

#### 13.7.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 社交链接 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/social-links
```

```json
{
  "ids": [
    41
  ]
}
```

#### 13.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="subscriptions"></a>
## 14. 订阅管理

[用户订阅](./blog.md#subscription)和管理员暂停投递互相独立。发信前检查账号启用、当前邮箱已验证、仍订阅、未暂停和对应偏好开启。

[14.1 查询与搜索订阅](#subscriptions-list) · [14.2 查询订阅详情](#subscriptions-detail) · [14.3 暂停或恢复投递](#subscriptions-status) · [14.4 删除订阅记录](#subscriptions-delete)

<a id="subscriptions-list"></a>
### 14.1 查询与搜索订阅

#### 14.1.1 基本信息

> 请求路径：/api/admin/subscriptions
>
> 请求方式：GET
>
> 接口描述：在用户名和当前绑定邮箱中按原文搜索，可同时筛选订阅和暂停状态。按最近订阅时间、用户 ID 倒序分页。
>
> 访问权限：`system:subscription:list`

#### 14.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 用户名或当前绑定邮箱，最多 100 个字符 |
| isSubscribed | number | 非必须 | 1 已订阅，0 已退订 |
| isDisabled | number | 非必须 | 1 已暂停，0 正常 |

请求参数样例：

```http
GET /api/admin/subscriptions?pageNum=1&pageSize=10&keyword=lin&isSubscribed=1&isDisabled=0
```

#### 14.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- userId | number | 必须 | 订阅用户 ID |
| \|- \|- nickname | string | 必须 | 昵称 |
| \|- \|- email | string | 非必须 | 当前绑定邮箱 |
| \|- \|- emailVerifiedTime | string | 非必须 | 邮箱验证时间 |
| \|- \|- notifyArticle | number | 必须 | 新文章通知，1 开启，0 关闭 |
| \|- \|- notifyCommentReply | number | 必须 | 评论回复通知，1 开启，0 关闭 |
| \|- \|- notifyGuestbookReply | number | 必须 | 留言回复通知，1 开启，0 关闭 |
| \|- \|- isSubscribed | number | 必须 | 是否已订阅，1 是，0 否 |
| \|- \|- isDisabled | number | 必须 | 管理员是否暂停投递，1 是，0 否 |
| \|- \|- subscribeTime | string | 必须 | 最近订阅时间 |
| \|- \|- unsubscribeTime | string | 非必须 | 最近退订时间，重新订阅后保留 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "userId": 18,
        "nickname": "小林",
        "email": "lin@example.com",
        "emailVerifiedTime": "2026-05-16 09:00:00",
        "notifyArticle": 1,
        "notifyCommentReply": 1,
        "notifyGuestbookReply": 0,
        "isSubscribed": 1,
        "isDisabled": 0,
        "subscribeTime": "2026-05-16 09:00:00",
        "unsubscribeTime": null
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="subscriptions-detail"></a>
### 14.2 查询订阅详情

#### 14.2.1 基本信息

> 请求路径：/api/admin/subscriptions/{userId}
>
> 请求方式：GET
>
> 接口描述：按用户 ID 查询偏好、订阅时间和投递状态。
>
> 访问权限：`system:subscription:details`

#### 14.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| userId | number | 必须 | 订阅用户 ID |

请求参数样例：

```http
GET /api/admin/subscriptions/18
```

#### 14.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- userId | number | 必须 | 订阅用户 ID |
| \|- nickname | string | 必须 | 昵称 |
| \|- email | string | 非必须 | 当前绑定邮箱 |
| \|- emailVerifiedTime | string | 非必须 | 邮箱验证时间 |
| \|- notifyArticle | number | 必须 | 新文章通知，1 开启，0 关闭 |
| \|- notifyCommentReply | number | 必须 | 评论回复通知，1 开启，0 关闭 |
| \|- notifyGuestbookReply | number | 必须 | 留言回复通知，1 开启，0 关闭 |
| \|- isSubscribed | number | 必须 | 是否已订阅，1 是，0 否 |
| \|- isDisabled | number | 必须 | 管理员是否暂停投递，1 是，0 否 |
| \|- subscribeTime | string | 必须 | 最近订阅时间 |
| \|- unsubscribeTime | string | 非必须 | 最近退订时间，重新订阅后保留 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "userId": 18,
    "nickname": "小林",
    "email": "lin@example.com",
    "emailVerifiedTime": "2026-05-16 09:00:00",
    "notifyArticle": 1,
    "notifyCommentReply": 1,
    "notifyGuestbookReply": 0,
    "isSubscribed": 1,
    "isDisabled": 0,
    "subscribeTime": "2026-05-16 09:00:00",
    "unsubscribeTime": null,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 暂无订阅记录。

<a id="subscriptions-status"></a>
### 14.3 暂停或恢复投递

#### 14.3.1 基本信息

> 请求路径：/api/admin/subscriptions/{userId}/status
>
> 请求方式：PUT
>
> 接口描述：只修改暂停状态。恢复投递不会替用户重新订阅，用户重新订阅也不会解除暂停。
>
> 访问权限：`system:subscription:status:update`

#### 14.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| userId | number | 必须 | 路径，订阅用户 ID |
| isDisabled | number | 必须 | 请求体，1 暂停，0 恢复 |

请求参数样例：

```http
PUT /api/admin/subscriptions/18/status
```

```json
{
  "isDisabled": 1
}
```

#### 14.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 暂无订阅记录。

<a id="subscriptions-delete"></a>
### 14.4 删除订阅记录

#### 14.4.1 基本信息

> 请求路径：/api/admin/subscriptions/{userId}
>
> 请求方式：DELETE
>
> 接口描述：删除订阅和偏好，保留账号。无记录时也返回成功。用户可重新选择偏好，调用首次订阅接口再次订阅。
>
> 访问权限：`system:subscription:delete`

#### 14.4.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| userId | number | 必须 | 订阅用户 ID |

请求参数样例：

```http
DELETE /api/admin/subscriptions/18
```

#### 14.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 用户 ID 无效。

<a id="experiences"></a>
## 15. CV 经历类型与经历

先维护经历类型，再录入经历。类型和组内经历分别排序，前台见 [CV 经历](./cv.md#experiences)。两级排序都只修改提交项，顺序相同按 ID 升序。类型和经历的排序、经历的显隐操作中，任一目标不存在时返回 404，整批回滚。

日期使用 `yyyy-MM-dd`，年份范围为 1000～9999，允许同日开始和结束。`endDate` 为 `null` 表示至今。保存时保留非空 Markdown 的排版并生成过滤后的 HTML，清空详情时两者同时清空。

通过[上传经历 Logo](#experience-image)取得对象键。保存时校验新选图片的登记用途，文件删除后可保留原键或清空，预览地址和简历图片地址均为 `null`。删除经历保留上传文件。

[15.1 查询经历类型](#experience-types-list) · [15.2 新增经历类型](#experience-types-add) · [15.3 修改经历类型](#experience-types-edit) · [15.4 调整经历类型顺序](#experience-types-order) · [15.5 删除经历类型](#experience-types-delete) · [15.6 查询与搜索经历](#experiences-list) · [15.7 查询经历详情](#experiences-detail) · [15.8 新增经历](#experiences-add) · [15.9 编辑经历](#experiences-edit) · [15.10 调整经历顺序](#experiences-order) · [15.11 显示或隐藏经历](#experiences-visible) · [15.12 删除经历](#experiences-delete)

<a id="experience-types-list"></a>
### 15.1 查询经历类型

#### 15.1.1 基本信息

> 请求路径：/api/admin/experience-types
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序列出全部类型，包括空类型。
>
> 访问权限：`cv:experience:type:list`

#### 15.1.2 请求参数

无

请求参数样例：

```http
GET /api/admin/experience-types
```

#### 15.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 经历类型列表 |
| \|- id | number | 必须 | 经历类型 ID |
| \|- name | string | 必须 | 经历类型名称，不能重名 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 11,
      "name": "项目经历",
      "orderNum": 1
    }
  ]
}
```

**常见错误**　403 缺少查看权限。

<a id="experience-types-add"></a>
### 15.2 新增经历类型

#### 15.2.1 基本信息

> 请求路径：/api/admin/experience-types
>
> 请求方式：POST
>
> 接口描述：新建经历类型，默认排序为 0。
>
> 访问权限：`cv:experience:type:add`

#### 15.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 经历类型名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
POST /api/admin/experience-types
```

```json
{
  "name": "项目经历"
}
```

#### 15.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 经历类型 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 11
}
```

**常见错误**　409 名称已存在。

<a id="experience-types-edit"></a>
### 15.3 修改经历类型

#### 15.3.1 基本信息

> 请求路径：/api/admin/experience-types/{id}
>
> 请求方式：PUT
>
> 接口描述：修改名称，保留排序和关联。
>
> 访问权限：`cv:experience:type:update`

#### 15.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，经历类型 ID |
| name | string | 必须 | 请求体，经历类型名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
PUT /api/admin/experience-types/11
```

```json
{
  "name": "个人项目"
}
```

#### 15.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 记录不存在，409 名称已存在。

<a id="experience-types-order"></a>
### 15.4 调整经历类型顺序

#### 15.4.1 基本信息

> 请求路径：/api/admin/experience-types/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。
>
> 访问权限：`cv:experience:type:sort`

#### 15.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 经历类型 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/experience-types/order
```

```json
{
  "items": [
    {
      "id": 11,
      "orderNum": 1
    }
  ]
}
```

#### 15.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复。

<a id="experience-types-delete"></a>
### 15.5 删除经历类型

#### 15.5.1 基本信息

> 请求路径：/api/admin/experience-types
>
> 请求方式：DELETE
>
> 接口描述：批量删除类型。任一类型仍有关联经历（包括隐藏项）时整批拒绝。
>
> 访问权限：`cv:experience:type:delete`

#### 15.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 经历类型 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/experience-types
```

```json
{
  "ids": [
    11
  ]
}
```

#### 15.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 仍有关联经历，包括隐藏的经历。

<a id="experiences-list"></a>
### 15.6 查询与搜索经历

#### 15.6.1 基本信息

> 请求路径：/api/admin/experiences
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序分页。标题或副标题按关键字原文做包含匹配，可同时筛选类型和显示状态。
>
> 访问权限：`cv:experience:list`

#### 15.6.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| typeId | number | 非必须 | 经历类型 ID |
| keyword | string | 非必须 | 标题或副标题，最多 100 个字符 |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/experiences?pageNum=1&pageSize=10&typeId=11&isVisible=1&keyword=%E5%BC%80%E5%8F%91
```

#### 15.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 经历 ID |
| \|- \|- typeId | number | 必须 | 经历类型 ID |
| \|- \|- title | string | 必须 | 标题 |
| \|- \|- subtitle | string | 非必须 | 副标题 |
| \|- \|- logo | string | 非必须 | 经历 Logo 对象键 |
| \|- \|- logoUrl | string | 非必须 | Logo 签名地址，有效期 1 小时，文件删除后为空 |
| \|- \|- externalUrl | string | 非必须 | HTTP(S) 外链 |
| \|- \|- startDate | string | 必须 | 开始日期 |
| \|- \|- endDate | string | 非必须 | 结束日期，空表示至今 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 101,
        "typeId": 11,
        "title": "山野手记",
        "subtitle": "独立开发",
        "logo": "cv/field.webp",
        "logoUrl": "https://img.example.com/cv/field.webp",
        "externalUrl": "https://example.com/field",
        "startDate": "2025-09-01",
        "endDate": null,
        "orderNum": 1,
        "isVisible": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="experiences-detail"></a>
### 15.7 查询经历详情

#### 15.7.1 基本信息

> 请求路径：/api/admin/experiences/{id}
>
> 请求方式：GET
>
> 接口描述：读取编辑用的 Markdown 原文、Logo 对象键和预览地址。
>
> 访问权限：`cv:experience:details`

#### 15.7.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 经历 ID |

请求参数样例：

```http
GET /api/admin/experiences/101
```

#### 15.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 经历 ID |
| \|- typeId | number | 必须 | 经历类型 ID |
| \|- title | string | 必须 | 标题 |
| \|- subtitle | string | 非必须 | 副标题 |
| \|- logo | string | 非必须 | 经历 Logo 对象键 |
| \|- logoUrl | string | 非必须 | Logo 签名地址，有效期 1 小时，文件删除后为空 |
| \|- externalUrl | string | 非必须 | HTTP(S) 外链 |
| \|- startDate | string | 必须 | 开始日期 |
| \|- endDate | string | 非必须 | 结束日期，空表示至今 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |
| \|- contentMd | string | 非必须 | Markdown 详情 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 101,
    "typeId": 11,
    "title": "山野手记",
    "subtitle": "独立开发",
    "logo": "cv/field.webp",
    "logoUrl": "https://img.example.com/cv/field.webp",
    "externalUrl": "https://example.com/field",
    "startDate": "2025-09-01",
    "endDate": null,
    "orderNum": 1,
    "isVisible": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00",
    "contentMd": "开发了**路线检索**功能。"
  }
}
```

**常见错误**　404 经历不存在。

<a id="experiences-add"></a>
### 15.8 新增经历

#### 15.8.1 基本信息

> 请求路径：/api/admin/experiences
>
> 请求方式：POST
>
> 接口描述：选择类型和开始日期。结束日期留空表示至今。默认显示，排序为 0。保存时渲染 Markdown 并过滤 HTML。
>
> 访问权限：`cv:experience:add`

#### 15.8.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| typeId | number | 必须 | 经历类型 ID |
| title | string | 必须 | 标题，最多 200 个字符 |
| subtitle | string | 非必须 | 副标题，最多 200 个字符 |
| logo | string | 非必须 | 经历 Logo 对象键，最多 512 个字符，新选图片须登记为 EXPERIENCE_LOGO |
| contentMd | string | 非必须 | Markdown 详情，UTF-8 最多 65535 字节 |
| externalUrl | string | 非必须 | HTTP(S) 外链，最多 2048 个字符 |
| startDate | string | 必须 | 开始日期 |
| endDate | string | 非必须 | 结束日期，空表示至今 |

请求参数样例：

```http
POST /api/admin/experiences
```

```json
{
  "typeId": 11,
  "title": "山野手记",
  "subtitle": "独立开发",
  "logo": "cv/field.webp",
  "contentMd": "开发了**路线检索**功能。",
  "externalUrl": "https://example.com/field",
  "startDate": "2025-09-01",
  "endDate": null
}
```

#### 15.8.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 经历 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 101
}
```

**常见错误**　400 日期、外链或图片引用无效，或 Markdown 超过 65535 字节，404 类型不存在。

<a id="experiences-edit"></a>
### 15.9 编辑经历

#### 15.9.1 基本信息

> 请求路径：/api/admin/experiences/{id}
>
> 请求方式：PUT
>
> 接口描述：提交完整表单，可更换类型，保留顺序和显示状态。可选字段传 null 清空。
>
> 访问权限：`cv:experience:update`

#### 15.9.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，经历 ID |
| typeId | number | 必须 | 请求体，经历类型 ID |
| title | string | 必须 | 请求体，标题，最多 200 个字符 |
| subtitle | string | 非必须 | 请求体，副标题，最多 200 个字符 |
| logo | string | 非必须 | 请求体，经历 Logo 对象键，最多 512 个字符，新选图片须登记为 EXPERIENCE_LOGO |
| contentMd | string | 非必须 | 请求体，Markdown 详情，UTF-8 最多 65535 字节 |
| externalUrl | string | 非必须 | 请求体，HTTP(S) 外链，最多 2048 个字符 |
| startDate | string | 必须 | 请求体，开始日期 |
| endDate | string | 非必须 | 请求体，结束日期，空表示至今 |

请求参数样例（移到类型 12，清空 Logo 并设置结束日期）：

```http
PUT /api/admin/experiences/101
```

```json
{
  "typeId": 12,
  "title": "山野手记",
  "subtitle": "独立开发",
  "logo": null,
  "contentMd": "开发了**路线检索**功能。",
  "externalUrl": "https://example.com/field",
  "startDate": "2025-09-01",
  "endDate": "2026-05-01"
}
```

#### 15.9.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 日期、外链或图片引用无效，或 Markdown 超过 65535 字节，404 经历或类型不存在。

<a id="experiences-order"></a>
### 15.10 调整经历顺序

#### 15.10.1 基本信息

> 请求路径：/api/admin/experiences/order
>
> 请求方式：PUT
>
> 接口描述：只调整提交项在所属类型内的顺序，同序按 ID 升序。排序不改变类型。
>
> 访问权限：`cv:experience:sort`

#### 15.10.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 经历 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/experiences/order
```

```json
{
  "items": [
    {
      "id": 101,
      "orderNum": 1
    }
  ]
}
```

#### 15.10.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复。

<a id="experiences-visible"></a>
### 15.11 显示或隐藏经历

#### 15.11.1 基本信息

> 请求路径：/api/admin/experiences/visibility
>
> 请求方式：PUT
>
> 接口描述：批量显示或隐藏经历，保留原排序。ID 去重，任一经历不存在时整批回滚。
>
> 访问权限：`cv:experience:visible`

#### 15.11.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 经历 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/experiences/visibility
```

```json
{
  "ids": [
    101
  ],
  "isVisible": 0
}
```

#### 15.11.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态。

<a id="experiences-delete"></a>
### 15.12 删除经历

#### 15.12.1 基本信息

> 请求路径：/api/admin/experiences
>
> 请求方式：DELETE
>
> 接口描述：按 ID 批量删除经历，已删除的记录跳过。
>
> 访问权限：`cv:experience:delete`

#### 15.12.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 经历 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/experiences
```

```json
{
  "ids": [
    101
  ]
}
```

#### 15.12.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="skills"></a>
## 16. CV 技能分组与技能

技能分组与经历类型分开维护。分组和组内技能分别按 `orderNum`、ID 升序排列。[简历](./cv.md#skills)不展示隐藏技能和没有可见技能的分组。

- `iconType=1` 时，`icon` 填前端支持的图标名，如 `java-21`。首字符为英文字母或数字，其余字符可用英文字母、数字、下划线和短横线。
- `iconType=2` 时，`icon` 填[上传技能图标](#skill-image)返回的 `key`。新选图片必须登记为 `SKILL_ICON`，经历 Logo 等其他用途的图片不能混用。预览地址只读，示例省略签名参数。
- 文件删除后，编辑时可保留原对象键。更换图标时按新类型校验。技能删除后，已上传的图片仍可在[文件管理](#files)中查看和删除。

[16.1 查询技能分组](#skill-groups-list) · [16.2 新增技能分组](#skill-groups-add) · [16.3 修改技能分组](#skill-groups-edit) · [16.4 调整技能分组顺序](#skill-groups-order) · [16.5 删除技能分组](#skill-groups-delete) · [16.6 查询与搜索技能](#skills-list) · [16.7 查询技能详情](#skills-detail) · [16.8 新增技能](#skills-add) · [16.9 编辑技能](#skills-edit) · [16.10 调整技能顺序](#skills-order) · [16.11 显示或隐藏技能](#skills-visible) · [16.12 删除技能](#skills-delete)

<a id="skill-groups-list"></a>
### 16.1 查询技能分组

#### 16.1.1 基本信息

> 请求路径：/api/admin/skill-groups
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序列出全部技能分组，包括空组。
>
> 访问权限：`cv:skill:group:list`

#### 16.1.2 请求参数

无

请求参数样例：

```http
GET /api/admin/skill-groups
```

#### 16.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 技能分组列表 |
| \|- id | number | 必须 | 技能分组 ID |
| \|- name | string | 必须 | 技能分组名称，不能重名 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 21,
      "name": "后端开发",
      "orderNum": 1
    }
  ]
}
```

**常见错误**　403 缺少查看权限。

<a id="skill-groups-add"></a>
### 16.2 新增技能分组

#### 16.2.1 基本信息

> 请求路径：/api/admin/skill-groups
>
> 请求方式：POST
>
> 接口描述：新建技能分组，默认排序为 0。
>
> 访问权限：`cv:skill:group:add`

#### 16.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 技能分组名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
POST /api/admin/skill-groups
```

```json
{
  "name": "后端开发"
}
```

#### 16.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 技能分组 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 21
}
```

**常见错误**　409 名称已存在。

<a id="skill-groups-edit"></a>
### 16.3 修改技能分组

#### 16.3.1 基本信息

> 请求路径：/api/admin/skill-groups/{id}
>
> 请求方式：PUT
>
> 接口描述：修改名称，保留排序和关联。
>
> 访问权限：`cv:skill:group:update`

#### 16.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，技能分组 ID |
| name | string | 必须 | 请求体，技能分组名称，不能重名，最多 64 个字符 |

请求参数样例：

```http
PUT /api/admin/skill-groups/21
```

```json
{
  "name": "服务端开发"
}
```

#### 16.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 记录不存在，409 名称已存在。

<a id="skill-groups-order"></a>
### 16.4 调整技能分组顺序

#### 16.4.1 基本信息

> 请求路径：/api/admin/skill-groups/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。
>
> 访问权限：`cv:skill:group:sort`

#### 16.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 技能分组 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/skill-groups/order
```

```json
{
  "items": [
    {
      "id": 21,
      "orderNum": 1
    }
  ]
}
```

#### 16.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复，404 排序目标不存在，整批回滚。

<a id="skill-groups-delete"></a>
### 16.5 删除技能分组

#### 16.5.1 基本信息

> 请求路径：/api/admin/skill-groups
>
> 请求方式：DELETE
>
> 接口描述：批量删除空分组。任一分组仍有技能时整批拒绝删除。
>
> 访问权限：`cv:skill:group:delete`

#### 16.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 技能分组 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/skill-groups
```

```json
{
  "ids": [
    21
  ]
}
```

#### 16.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　409 仍有关联技能，包括隐藏的技能。

<a id="skills-list"></a>
### 16.6 查询与搜索技能

#### 16.6.1 基本信息

> 请求路径：/api/admin/skills
>
> 请求方式：GET
>
> 接口描述：按显示顺序、ID 升序分页查询技能，支持按分组、名称和显隐状态筛选。
>
> 访问权限：`cv:skill:list`

#### 16.6.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| groupId | number | 非必须 | 分组 ID |
| keyword | string | 非必须 | 技能名称，最多 100 个字符 |
| isVisible | number | 非必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
GET /api/admin/skills?pageNum=1&pageSize=10&groupId=21
```

#### 16.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 技能 ID |
| \|- \|- groupId | number | 必须 | 技能分组 ID |
| \|- \|- name | string | 必须 | 技能名称 |
| \|- \|- description | string | 非必须 | 技能说明 |
| \|- \|- proficiency | number | 必须 | 熟练度，0 到 100 的整数 |
| \|- \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- \|- icon | string | 必须 | 内置图标名或图片对象键 |
| \|- \|- iconUrl | string | 非必须 | 自定义图标签名地址，有效期 1 小时，内置图标或文件删除后为空 |
| \|- \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 201,
        "groupId": 21,
        "name": "Java",
        "description": "编写 Web 接口",
        "proficiency": 85,
        "iconType": 2,
        "icon": "cv/java.webp",
        "iconUrl": "https://img.example.com/cv/java.webp",
        "orderNum": 1,
        "isVisible": 1,
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="skills-detail"></a>
### 16.7 查询技能详情

#### 16.7.1 基本信息

> 请求路径：/api/admin/skills/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取技能详情。
>
> 访问权限：`cv:skill:details`

#### 16.7.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 技能 ID |

请求参数样例：

```http
GET /api/admin/skills/201
```

#### 16.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 技能 ID |
| \|- groupId | number | 必须 | 技能分组 ID |
| \|- name | string | 必须 | 技能名称 |
| \|- description | string | 非必须 | 技能说明 |
| \|- proficiency | number | 必须 | 熟练度，0 到 100 的整数 |
| \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- icon | string | 必须 | 内置图标名或图片对象键 |
| \|- iconUrl | string | 非必须 | 自定义图标签名地址，有效期 1 小时，内置图标或文件删除后为空 |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |
| \|- isVisible | number | 必须 | 是否显示，1 是，0 否 |
| \|- createTime | string | 必须 | 创建时间 |
| \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 201,
    "groupId": 21,
    "name": "Java",
    "description": "编写 Web 接口",
    "proficiency": 85,
    "iconType": 2,
    "icon": "cv/java.webp",
    "iconUrl": "https://img.example.com/cv/java.webp",
    "orderNum": 1,
    "isVisible": 1,
    "createTime": "2026-05-16 09:00:00",
    "updateTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 技能不存在。

<a id="skills-add"></a>
### 16.8 新增技能

#### 16.8.1 基本信息

> 请求路径：/api/admin/skills
>
> 请求方式：POST
>
> 接口描述：技能必须属于一个分组。默认显示，排序为 0。
>
> 访问权限：`cv:skill:add`

#### 16.8.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| groupId | number | 必须 | 技能分组 ID |
| name | string | 必须 | 技能名称，最多 64 个字符 |
| description | string | 非必须 | 技能说明，最多 500 个字符 |
| proficiency | number | 必须 | 熟练度，0 到 100 的整数 |
| iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| icon | string | 必须 | 内置图标名或图片对象键，最多 512 个字符 |

请求参数样例：

```http
POST /api/admin/skills
```

```json
{
  "groupId": 21,
  "name": "Java",
  "description": "编写 Web 接口",
  "proficiency": 85,
  "iconType": 2,
  "icon": "cv/java.webp"
}
```

#### 16.8.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 技能 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 201
}
```

**常见错误**　400 熟练度超出 0 到 100、不是整数或图标不匹配，404 分组不存在。

<a id="skills-edit"></a>
### 16.9 编辑技能

#### 16.9.1 基本信息

> 请求路径：/api/admin/skills/{id}
>
> 请求方式：PUT
>
> 接口描述：完整修改技能，可换组或清空说明，保留排序和显隐状态。
>
> 访问权限：`cv:skill:update`

示例将技能移到已有分组 22，清空说明并切换为内置图标。

#### 16.9.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 路径，技能 ID |
| groupId | number | 必须 | 请求体，技能分组 ID |
| name | string | 必须 | 请求体，技能名称，最多 64 个字符 |
| description | string | 非必须 | 请求体，技能说明，最多 500 个字符 |
| proficiency | number | 必须 | 请求体，熟练度，0 到 100 的整数 |
| iconType | number | 必须 | 请求体，1 内置图标，2 自定义图片 |
| icon | string | 必须 | 请求体，内置图标名或图片对象键，最多 512 个字符 |

请求参数样例：

```http
PUT /api/admin/skills/201
```

```json
{
  "groupId": 22,
  "name": "Java",
  "description": null,
  "proficiency": 90,
  "iconType": 1,
  "icon": "java-21"
}
```

#### 16.9.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　404 技能不存在。400 熟练度超出 0 到 100、不是整数或图标不匹配，404 分组不存在。

<a id="skills-order"></a>
### 16.10 调整技能顺序

#### 16.10.1 基本信息

> 请求路径：/api/admin/skills/order
>
> 请求方式：PUT
>
> 接口描述：只更新本次提交的排序项，同序按 ID 升序。只调整组内顺序。
>
> 访问权限：`cv:skill:sort`

#### 16.10.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| items | object[] | 必须 | 排序项，每次 1～100 项 |
| \|- id | number | 必须 | 技能 ID |
| \|- orderNum | number | 必须 | 显示顺序，数值越小越靠前 |

请求参数样例：

```http
PUT /api/admin/skills/order
```

```json
{
  "items": [
    {
      "id": 201,
      "orderNum": 1
    }
  ]
}
```

#### 16.10.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 排序项为空或 ID 重复，404 排序目标不存在，整批回滚。

<a id="skills-visible"></a>
### 16.11 显示或隐藏技能

#### 16.11.1 基本信息

> 请求路径：/api/admin/skills/visibility
>
> 请求方式：PUT
>
> 接口描述：批量切换技能的展示状态，保留原排序。
>
> 访问权限：`cv:skill:visible`

#### 16.11.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 技能 ID 列表，每次 1～100 项 |
| isVisible | number | 必须 | 1 显示，0 隐藏 |

请求参数样例：

```http
PUT /api/admin/skills/visibility
```

```json
{
  "ids": [
    201
  ],
  "isVisible": 0
}
```

#### 16.11.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请选择记录并指定显示状态，404 技能不存在，整批回滚。

<a id="skills-delete"></a>
### 16.12 删除技能

#### 16.12.1 基本信息

> 请求路径：/api/admin/skills
>
> 请求方式：DELETE
>
> 接口描述：按 ID 批量删除技能，已删除的记录跳过。
>
> 访问权限：`cv:skill:delete`

#### 16.12.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 技能 ID 列表，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/skills
```

```json
{
  "ids": [
    201
  ]
}
```

#### 16.12.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 请至少选择一项。

<a id="traffic"></a>
## 17. 分站统计与访问记录

统计按 `BLOG`、`HOME`、`CV` 分开计算。时间区间含开始、不含结束。PV 每次成功打开记一次，UV 在当前站点和区间内按访客去重，跨天 UV 不能直接相加。在线人数通过[访客连接](./home.md#heartbeat)按站点和浏览器 UUID 单独统计。

例如同一浏览器读同一篇文章两次，再访问 Home 一次，Blog 的 PV / UV 为 2 / 1，Home 为 1 / 1，文章累计阅读量增加 2。后台首页按权限加载统计与待审数，只有作者授权时只显示本人文章和回复进度。

[17.1 查询分站概览、趋势与排行](#stats) · [17.2 订阅分站在线人数](#online) · [17.3 查询后台首页待审数](#pending) · [17.4 分页查询页面访问记录](#page-views) · [17.5 清理页面访问记录](#page-views-clear)

<a id="stats"></a>
### 17.1 查询分站概览、趋势与排行

#### 17.1.1 基本信息

> 请求路径：/api/admin/statistics
>
> 请求方式：GET
>
> 接口描述：按站点和时段返回总量、每日趋势、地区和来源。仅博客返回有权查看的文章排行。
>
> 访问权限：`traffic:statistics:view`

区间内没有记录时，`pv` 和 `uv` 均为 0，四个数组均为 `[]`。每日趋势、地区和来源分别在组内按访客去重。地区和来源按 PV 降序，直接访问和未知来源归入 `referrerHost: null` 组。

排行只列出仍存在的文章。私密文章的访问计入站点总量、趋势和分布，只有作者本人或具备 `blog:article:details` 的后台账号能看到该文章的排行和明细关联。

#### 17.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| site | string | 必须 | 站点，BLOG、HOME 或 CV |
| startTime | string | 必须 | 起始时间，包含 |
| endTime | string | 必须 | 结束时间，不包含 |

请求参数样例：

```http
GET /api/admin/statistics?site=BLOG&startTime=2026-05-18%2000:00:00&endTime=2026-05-19%2000:00:00
```

#### 17.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- site | string | 必须 | 站点，BLOG、HOME 或 CV |
| \|- pv | number | 必须 | 页面成功打开次数 |
| \|- uv | number | 必须 | 站点内按访客去重的人数 |
| \|- trend | object[] | 必须 | 只列有访问的日期，按日期升序 |
| \|- \|- date | string | 必须 | 统计日期 |
| \|- \|- pv | number | 必须 | 页面成功打开次数 |
| \|- \|- uv | number | 必须 | 站点内按访客去重的人数 |
| \|- regions | object[] | 必须 | 地区分布 |
| \|- \|- country | string | 非必须 | 国家或地区 |
| \|- \|- province | string | 非必须 | 省份 |
| \|- \|- city | string | 非必须 | 城市 |
| \|- \|- pv | number | 必须 | 页面成功打开次数 |
| \|- \|- uv | number | 必须 | 站点内按访客去重的人数 |
| \|- referrers | object[] | 必须 | 来源分布 |
| \|- \|- referrerHost | string | 非必须 | 来源域名，直接访问或未知时为空 |
| \|- \|- pv | number | 必须 | 页面成功打开次数 |
| \|- \|- uv | number | 必须 | 站点内按访客去重的人数 |
| \|- articles | object[] | 必须 | Blog 文章按打开次数降序，同次数按 ID 升序。其他站点返回 [] |
| \|- \|- articleId | number | 必须 | 文章 ID |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- views | number | 必须 | 时段内实际打开次数，不去重 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "site": "BLOG",
    "pv": 2,
    "uv": 1,
    "trend": [
      {
        "date": "2026-05-18",
        "pv": 2,
        "uv": 1
      }
    ],
    "regions": [
      {
        "country": "中国",
        "province": "浙江",
        "city": "杭州",
        "pv": 2,
        "uv": 1
      }
    ],
    "referrers": [
      {
        "referrerHost": "search.example.com",
        "pv": 2,
        "uv": 1
      }
    ],
    "articles": [
      {
        "articleId": 101,
        "title": "春日散步",
        "views": 2
      }
    ]
  }
}
```

**常见错误**　400 站点无效或结束时间不晚于起始时间。

<a id="online"></a>
### 17.2 订阅分站在线人数

#### 17.2.1 基本信息

> 请求路径：/api/admin/ws/statistics
>
> 请求方式：WS
>
> 接口描述：后台认证成功后立即接收博客、首页、简历的在线人数。任一站点人数变化时推送三站完整快照，后台连接不计入人数。
>
> 访问权限：`traffic:statistics:online`

生产示例为 `wss://admin.example.com/api/admin/ws/statistics`。握手的 `Origin` 须与 `DL_ADMIN_URL` 同源，来源缺失或不符时返回 HTTP 403。跨域握手还须符合 `DL_ORIGINS`。连接成功后用 JSON 文本消息认证。

#### 17.2.2 首条认证消息

连接打开后 10 秒内发送 `AUTH`。`token` 为后台登录返回的原始令牌字符串，不带 `Bearer` 前缀，不放入 URL。服务端检查后台会话、`admin:access` 和 `traffic:statistics:online`。

```json
{
  "type": "AUTH",
  "token": "<后台登录令牌>"
}
```

#### 17.2.3 推送与保活

认证成功后立即收到人数快照。`blog`、`home`、`cv` 分别为三个站点的非负整数人数。每次用完整快照覆盖显示值。同一 UUID 在同站点只计一人，跨站分别计数，不提供全站总人数。

```json
{
  "blog": 12,
  "home": 5,
  "cv": 3
}
```

后台每 30 秒发送纯文本 `ping`，服务端回复纯文本 `pong`。客户端先识别 `pong`，其余文本按 JSON 快照解析。心跳和每次推送前均复核会话及权限。推送不延长心跳时限。断线重连须重新认证，以首次快照为准。

认证消息无法解析时关闭码为 `1007`。认证超时、令牌无效、权限不足、重复认证或 90 秒未发送心跳时为 `1008`。会话或权限失效时停止订阅。服务端仅在当前后端实例内统计，重启后由前台重新登记。

<a id="pending"></a>
### 17.3 查询后台首页待审数

#### 17.3.1 基本信息

> 请求路径：/api/admin/statistics/pending
>
> 请求方式：GET
>
> 接口描述：仅返回当前账号有审核权的项目。已授权项目没有待审记录时返回 0，未授权字段省略。
>
> 访问权限：按项使用 `blog:article:review`、`blog:comment:review`、`blog:leave-word:review`、`blog:link:review`

进入管理页后按待审状态筛选。文章排除回收站，评论包含回复，留言只统计主留言。审核他人私密留言还需 `blog:leave-word:details`。仅有作者默认授权时，首页使用本人文章列表和回复进度接口。

#### 17.3.2 请求参数

无

请求参数样例：

```http
GET /api/admin/statistics/pending
```

#### 17.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- articles | number | 非必须 | 未回收的待审稿件数 |
| \|- comments | number | 非必须 | 待审评论和回复数 |
| \|- messages | number | 非必须 | 当前账号可审核的待审主留言数 |
| \|- links | number | 非必须 | 待审友链申请数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "articles": 1,
    "comments": 2,
    "messages": 1,
    "links": 1
  }
}
```

例如仅有评论审核权限且暂无待审评论时，响应如下。

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "comments": 0
  }
}
```

**常见错误**　403 没有任一审核权限。

<a id="page-views"></a>
### 17.4 分页查询页面访问记录

#### 17.4.1 基本信息

> 请求路径：/api/admin/page-views
>
> 请求方式：GET
>
> 接口描述：按访问时间、ID 倒序查询。地区和设备以访问时为准。无权查看的私密文章隐藏路径和文章 ID。
>
> 访问权限：`traffic:page-view:list`

登录只关联本次访问，不回填匿名记录。明细不保存当次 IP，[访客详情](#visitors-detail)可查最近 IP。按 `articleId` 筛选只匹配有权查看的文章，无权查看时返回空页。

#### 17.4.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| site | string | 必须 | 站点，BLOG、HOME 或 CV |
| startTime | string | 必须 | 起始时间，包含 |
| endTime | string | 必须 | 结束时间，不包含 |
| visitorId | number | 非必须 | 按访客 ID 筛选 |
| articleId | number | 非必须 | 按文章 ID 筛选 |

请求参数样例：

```http
GET /api/admin/page-views?pageNum=1&pageSize=10&site=BLOG&startTime=2026-05-18%2000:00:00&endTime=2026-05-19%2000:00:00&visitorId=601
```

#### 17.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 访问记录 ID |
| \|- \|- site | string | 必须 | 站点，BLOG、HOME 或 CV |
| \|- \|- visitorId | number | 必须 | 访客 ID |
| \|- \|- userId | number | 非必须 | 访问时登录的用户 ID，匿名或账号已删除时为空 |
| \|- \|- articleId | number | 非必须 | 文章 ID，普通页面、文章已永久删除或无权查看时为空 |
| \|- \|- pagePath | string | 非必须 | 页面路径，去掉查询串及片段。无权查看的私密路径为空 |
| \|- \|- referrerHost | string | 非必须 | 来源域名 |
| \|- \|- country | string | 非必须 | 国家或地区 |
| \|- \|- province | string | 非必须 | 省份 |
| \|- \|- city | string | 非必须 | 城市 |
| \|- \|- browser | string | 非必须 | 浏览器 |
| \|- \|- deviceType | string | 非必须 | 设备类型 |
| \|- \|- viewTime | string | 必须 | 访问时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 2,
    "rows": [
      {
        "id": 701,
        "site": "BLOG",
        "visitorId": 601,
        "userId": 18,
        "articleId": 101,
        "pagePath": "/articles/spring-walk",
        "referrerHost": "search.example.com",
        "country": "中国",
        "province": "浙江",
        "city": "杭州",
        "browser": "Edge",
        "deviceType": "电脑",
        "viewTime": "2026-05-18 11:02:00"
      },
      {
        "id": 700,
        "site": "BLOG",
        "visitorId": 601,
        "userId": 18,
        "articleId": 101,
        "pagePath": "/articles/spring-walk",
        "referrerHost": "search.example.com",
        "country": "中国",
        "province": "浙江",
        "city": "杭州",
        "browser": "Edge",
        "deviceType": "电脑",
        "viewTime": "2026-05-18 11:00:00"
      }
    ]
  }
}
```

**常见错误**　400 站点无效或结束时间不晚于起始时间。

<a id="page-views-clear"></a>
### 17.5 清理页面访问记录

#### 17.5.1 基本信息

> 请求路径：/api/admin/page-views
>
> 请求方式：DELETE
>
> 接口描述：一次请求清完指定站点早于截止时间的明细，每批最多 500 条。历史统计会改变，文章累计阅读量保持不变。
>
> 访问权限：`traffic:page-view:clear`

保留截止时刻的明细、其他站点记录和访客档案。一次请求只记一条[操作日志](#operation-logs)，动作为“清理”，对象为“页面访问记录”，目标 ID 为空。

#### 17.5.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| site | string | 必须 | 站点，BLOG、HOME 或 CV |
| cutoff | string | 必须 | 截止时间，不含该时刻 |

请求参数样例：

```http
DELETE /api/admin/page-views?site=BLOG&cutoff=2026-04-01%2000:00:00
```

#### 17.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 站点或截止时间无效。

<a id="visitors"></a>
## 18. 访客与 IP 封禁

浏览器访客用持久化 UUID 识别。封禁针对具体 IP，在 Blog、Home 和 CV 入口计数前生效。服务端从连接或可信代理取得真实地址，统一处理 IPv4、IPv6 和映射地址。访客换网后原 IP 规则保持不变。只接受单个 IP 地址，不接受域名、端口或网段。IPv4 映射地址与对应的 IPv4 共用一条规则，例如 `::ffff:192.0.2.8` 和 `192.0.2.8`。

[18.1 查询与搜索访客](#visitors-list) · [18.2 查询访客详情](#visitors-detail) · [18.3 查询生效中的封禁](#blocks) · [18.4 封禁或更新 IP](#block) · [18.5 解除 IP 封禁](#unblock)

<a id="visitors-list"></a>
### 18.1 查询与搜索访客

#### 18.1.1 基本信息

> 请求路径：/api/admin/visitors
>
> 请求方式：GET
>
> 接口描述：同一 UUID 跨站共用一条访客记录。按最近访问时间倒序，同一秒按 ID 倒序。访客 ID 和 UUID 均精确匹配，同时传入时须同时满足。
>
> 访问权限：`traffic:visitor:list`

#### 18.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| visitorId | number | 非必须 | 访客 ID |
| visitorKey | string | 非必须 | 浏览器访客标识，36 位小写标准格式，包含短横线 |

请求参数样例：

```http
GET /api/admin/visitors?pageNum=1&pageSize=10&visitorId=601
```

#### 18.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 访客 ID |
| \|- \|- firstVisitTime | string | 必须 | 首次访问时间 |
| \|- \|- lastVisitTime | string | 必须 | 最近访问时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 601,
        "firstVisitTime": "2026-05-18 11:00:00",
        "lastVisitTime": "2026-05-18 11:02:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="visitors-detail"></a>
### 18.2 查询访客详情

#### 18.2.1 基本信息

> 请求路径：/api/admin/visitors/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取访客详情，包括浏览器 UUID 和最近一次访问的 IP。心跳不更新访客资料。
>
> 访问权限：`traffic:visitor:details`

查阅该访客分站记录另需 `traffic:page-view:list`。

#### 18.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 访客 ID |

请求参数样例：

```http
GET /api/admin/visitors/601
```

#### 18.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 访客 ID |
| \|- firstVisitTime | string | 必须 | 首次访问时间 |
| \|- lastVisitTime | string | 必须 | 最近访问时间 |
| \|- visitorKey | string | 必须 | 浏览器随机 UUID |
| \|- lastIp | string | 必须 | 最近访问 IP |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 601,
    "firstVisitTime": "2026-05-18 11:00:00",
    "lastVisitTime": "2026-05-18 11:02:00",
    "visitorKey": "4a79c217-462a-43b4-85ef-7eb97e059938",
    "lastIp": "192.0.2.8"
  }
}
```

**常见错误**　404 访客不存在。

<a id="blocks"></a>
### 18.3 查询生效中的封禁

#### 18.3.1 基本信息

> 请求路径：/api/admin/ip-blocks
>
> 请求方式：GET
>
> 接口描述：仅查询生效中的规则，按更新时间倒序分页。同一秒更新的规则按 IP 地址的二进制值升序排列。
>
> 访问权限：`traffic:visitor:block:list`

#### 18.3.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |

请求参数样例：

```http
GET /api/admin/ip-blocks?pageNum=1&pageSize=10
```

#### 18.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- ip | string | 必须 | 具体的 IPv4 或 IPv6 地址 |
| \|- \|- reason | string | 非必须 | 封禁原因 |
| \|- \|- expireTime | string | 非必须 | 未来到期时间，空表示永久 |
| \|- \|- createTime | string | 必须 | 创建时间 |
| \|- \|- updateTime | string | 必须 | 更新时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "ip": "192.0.2.8",
        "reason": "连续异常访问",
        "expireTime": "2026-06-01 00:00:00",
        "createTime": "2026-05-16 09:00:00",
        "updateTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页参数无效。

<a id="block"></a>
### 18.4 封禁或更新 IP

#### 18.4.1 基本信息

> 请求路径：/api/admin/ip-blocks
>
> 请求方式：PUT
>
> 接口描述：按 IP 新增或覆盖规则，覆盖时保留首次创建时间。命中后博客、首页和简历接口返回 403，后台仍可访问。
>
> 访问权限：`traffic:visitor:block`

示例按 2026 年 5 月 18 日操作。到期时自动放行。省略到期时间或传 `null` 表示永久封禁。重复封禁同一地址时保留首次创建时间，未填写的原因会清空。

#### 18.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ip | string | 必须 | 具体的 IPv4 或 IPv6 地址 |
| reason | string | 非必须 | 封禁原因，最多 255 个字符 |
| expireTime | string | 非必须 | 未来到期时间，空表示永久 |

请求参数样例：

```http
PUT /api/admin/ip-blocks
```

```json
{
  "ip": "192.0.2.8",
  "reason": "连续异常访问",
  "expireTime": "2026-06-01 00:00:00"
}
```

#### 18.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 IP 无效或到期时间不在未来。

<a id="unblock"></a>
### 18.5 解除 IP 封禁

#### 18.5.1 基本信息

> 请求路径：/api/admin/ip-blocks
>
> 请求方式：DELETE
>
> 接口描述：按具体 IP 解封，下次请求即可访问。地址没有封禁规则时也返回成功。
>
> 访问权限：`traffic:visitor:unblock`

#### 18.5.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ip | string | 必须 | 具体的 IPv4 或 IPv6 地址 |

请求参数样例：

```http
DELETE /api/admin/ip-blocks?ip=192.0.2.8
```

#### 18.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 IP 格式错误。

<a id="login-logs"></a>
## 19. 登录日志

记录登录成功和失败。失败时记录业务失败原因原文。两类日志分别授权，各自设置[保留天数](#log-retention)。有对应权限的人可查看全部审计字段原值。日志不采集密码、验证码、令牌、原始异常或完整请求和响应。

<a id="login-logs-list"></a>
### 19.1 查询与搜索登录日志

#### 19.1.1 基本信息

> 请求路径：/api/admin/login-logs
>
> 请求方式：GET
>
> 接口描述：按登录时间、ID 倒序分页。起始时间必须早于结束时间，含开始、不含结束。其他条件按值精确匹配。
>
> 访问权限：`log:login:list`

#### 19.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| startTime | string | 必须 | 起始时间，包含 |
| endTime | string | 必须 | 结束时间，不包含 |
| userId | number | 非必须 | 用户 ID |
| success | number | 非必须 | 1 成功，0 失败 |
| loginEntry | string | 非必须 | 登录入口，BLOG 或 ADMIN |
| loginMethod | string | 非必须 | 登录方式，USERNAME、EMAIL、GITHUB 或 GITEE |

请求参数样例：

```http
GET /api/admin/login-logs?pageNum=1&pageSize=10&startTime=2026-05-18%2000:00:00&endTime=2026-05-19%2000:00:00&userId=12&success=1&loginEntry=ADMIN&loginMethod=USERNAME
```

#### 19.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 登录日志 ID |
| \|- \|- userId | number | 非必须 | 用户 ID，无法识别时为空 |
| \|- \|- loginEntry | string | 必须 | 入口，BLOG 或 ADMIN |
| \|- \|- loginMethod | string | 必须 | USERNAME 用户名，EMAIL 邮箱，GITHUB 或 GITEE |
| \|- \|- success | number | 必须 | 1 成功，0 失败 |
| \|- \|- failureReason | string | 非必须 | 业务失败原因原文，成功时为空 |
| \|- \|- ipAddress | string | 必须 | 事件发生时的 IP |
| \|- \|- region | string | 非必须 | 登录地区 |
| \|- \|- browser | string | 非必须 | 浏览器 |
| \|- \|- deviceType | string | 非必须 | 设备类型 |
| \|- \|- loginTime | string | 必须 | 登录时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 801,
        "userId": 12,
        "loginEntry": "ADMIN",
        "loginMethod": "USERNAME",
        "success": 1,
        "failureReason": null,
        "ipAddress": "192.0.2.8",
        "region": "浙江 杭州",
        "browser": "Edge",
        "deviceType": "电脑",
        "loginTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="login-logs-detail"></a>
### 19.2 查询登录日志详情

#### 19.2.1 基本信息

> 请求路径：/api/admin/login-logs/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取登录日志详情。账号删除后仍保留原用户 ID，登录时未识别账号则为空。
>
> 访问权限：`log:login:details`

#### 19.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 登录日志 ID |

请求参数样例：

```http
GET /api/admin/login-logs/801
```

#### 19.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 登录日志 ID |
| \|- userId | number | 非必须 | 用户 ID，无法识别时为空 |
| \|- loginEntry | string | 必须 | 入口，BLOG 或 ADMIN |
| \|- loginMethod | string | 必须 | USERNAME 用户名，EMAIL 邮箱，GITHUB 或 GITEE |
| \|- success | number | 必须 | 1 成功，0 失败 |
| \|- failureReason | string | 非必须 | 业务失败原因原文，成功时为空 |
| \|- ipAddress | string | 必须 | 事件发生时的 IP |
| \|- region | string | 非必须 | 登录地区 |
| \|- browser | string | 非必须 | 浏览器 |
| \|- deviceType | string | 非必须 | 设备类型 |
| \|- loginTime | string | 必须 | 登录时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 801,
    "userId": 12,
    "loginEntry": "ADMIN",
    "loginMethod": "USERNAME",
    "success": 1,
    "failureReason": null,
    "ipAddress": "192.0.2.8",
    "region": "浙江 杭州",
    "browser": "Edge",
    "deviceType": "电脑",
    "loginTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 登录日志不存在。

<a id="operation-logs"></a>
## 20. 操作日志

只记录进入后台写操作方法的请求，包括新增、编辑、删除、审核、授权和封禁等。业务失败时保留失败原因原文，业务回滚不撤销已独立提交的日志。鉴权或参数校验在方法执行前拒绝的请求不产生操作日志。

`action` 使用中文名称。当前后台写操作包括新增、编辑、删除、启停、上传、设置、封禁、解封、设置角色、设置菜单、设置权限、排序、显隐、审核、回复、发布、下架、移入回收站、恢复、永久删除和清理。例如调整角色菜单时，`action` 为“设置菜单”，`targetType` 为“角色”，`targetId` 为角色 ID 的十进制字符串。文章审核通过记为“审核”，直接发布记为“发布”。后台回复文章评论记为“回复”，目标为直接回复的评论 ID。评论批量通过和删除分别记为“审核”和“删除”，目标 ID 留空。定时清理不写后台操作日志。

两类日志分别授权，各自设置[保留天数](#log-retention)。有对应权限的人可查看全部审计字段原值。日志不采集密码、验证码、令牌、原始异常或完整请求和响应。

`targetId` 是字符串。单个业务 ID 按十进制记录。封禁和解封时，`targetId` 记录规范化后的目标 IP，`ipAddress` 记录操作人的 IP。例如封禁 `::ffff:192.0.2.8` 后，可用 `targetId=192.0.2.8` 查询记录。新增或批量操作没有单个目标参数时，以及目标解析失败时，`targetId` 为 `null`。

<a id="operation-logs-list"></a>
### 20.1 查询与搜索操作日志

#### 20.1.1 基本信息

> 请求路径：/api/admin/operation-logs
>
> 请求方式：GET
>
> 接口描述：按操作时间、ID 倒序分页。起始时间必须早于结束时间，含开始、不含结束。其他条件按值精确匹配，目标 IP 先规范化。
>
> 访问权限：`log:operation:list`

#### 20.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| startTime | string | 必须 | 起始时间，包含 |
| endTime | string | 必须 | 结束时间，不包含 |
| userId | number | 非必须 | 操作人 ID |
| success | number | 非必须 | 1 成功，0 失败 |
| action | string | 非必须 | 中文操作名称，如编辑、设置角色或上传，最多 64 个字符 |
| targetType | string | 非必须 | 对象类型，如用户或角色，最多 64 个字符 |
| targetId | string | 非必须 | 正整数业务 ID 的十进制字符串或目标 IP，最多 128 个字符 |

请求参数样例：

```http
GET /api/admin/operation-logs?pageNum=1&pageSize=10&startTime=2026-05-18%2000:00:00&endTime=2026-05-19%2000:00:00&userId=1&success=0&action=%E8%AE%BE%E7%BD%AE%E8%A7%92%E8%89%B2&targetType=%E7%94%A8%E6%88%B7&targetId=101
```

#### 20.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 操作日志 ID |
| \|- \|- userId | number | 必须 | 操作人 ID |
| \|- \|- action | string | 必须 | 操作名称 |
| \|- \|- targetType | string | 必须 | 对象类型 |
| \|- \|- targetId | string | 非必须 | 十进制业务 ID 或规范化的目标 IP，无单个目标或解析失败时为空 |
| \|- \|- success | number | 必须 | 1 成功，0 失败 |
| \|- \|- failureReason | string | 非必须 | 业务失败原因原文，成功时为空 |
| \|- \|- ipAddress | string | 必须 | 操作人 IP |
| \|- \|- operationTime | string | 必须 | 操作时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 901,
        "userId": 1,
        "action": "设置角色",
        "targetType": "用户",
        "targetId": "101",
        "success": 0,
        "failureReason": "角色不存在",
        "ipAddress": "192.0.2.8",
        "operationTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 分页或筛选条件无效。

<a id="operation-logs-detail"></a>
### 20.2 查询操作日志详情

#### 20.2.1 基本信息

> 请求路径：/api/admin/operation-logs/{id}
>
> 请求方式：GET
>
> 接口描述：按 ID 读取操作日志详情，保留操作时的用户 ID、目标标识和业务失败原因原文。
>
> 访问权限：`log:operation:details`

#### 20.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 操作日志 ID |

请求参数样例：

```http
GET /api/admin/operation-logs/901
```

#### 20.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 操作日志 ID |
| \|- userId | number | 必须 | 操作人 ID |
| \|- action | string | 必须 | 操作名称 |
| \|- targetType | string | 必须 | 对象类型 |
| \|- targetId | string | 非必须 | 十进制业务 ID 或规范化的目标 IP，无单个目标或解析失败时为空 |
| \|- success | number | 必须 | 1 成功，0 失败 |
| \|- failureReason | string | 非必须 | 业务失败原因原文，成功时为空 |
| \|- ipAddress | string | 必须 | 操作人 IP |
| \|- operationTime | string | 必须 | 操作时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 901,
    "userId": 1,
    "action": "设置角色",
    "targetType": "用户",
    "targetId": "101",
    "success": 0,
    "failureReason": "角色不存在",
    "ipAddress": "192.0.2.8",
    "operationTime": "2026-05-18 10:30:00"
  }
}
```

**常见错误**　404 操作日志不存在。

<a id="images"></a>
## 21. 业务图片上传

后台上传与[本人头像](./blog.md#avatar)共用图片限制。默认允许 JPG、JPEG、PNG、GIF、WebP，单张最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万，整个表单最多 11 MB。服务端校验实际图片内容和扩展名，无法解码、格式不符或超限返回 400。部署时可调整限制。

上传成功后返回 `key` 和 `url`。编辑表单只提交原字段中的对象键或允许的外部地址。后台列表和详情的预览地址（如 `avatarUrl`、`coverUrl`）只读，私有地址过期后重新获取。没有图片或文件已删除时预览返回 `null`，原字段保留。取消表单后已上传的文件留在文件管理中，按需手动删除。上传登记失败时清理本次新对象。

每次用 `multipart/form-data` 上传一张图片，样例中 `@image.webp` 表示本地文件。后端只处理 `file` 字段中的第一张图片，忽略多余文件。整个表单仍受请求大小限制。多选正文插图时，前端为每张图片创建独立的表单并并发提交。

按业务选择上传接口。只有参数表列出 `kind` 的接口才需要传它，值区分大小写。服务端根据入口和 `kind` 确定[上传用途与目录](#files)，前端无需传 `purpose`、`directory` 或 `uploaderId`，也不要自行拼接对象键。

各上传接口按 IP 独立计数，文章封面与正文插图按 `kind` 分别计数。每个计数窗口从首次请求开始，持续 60 秒，超限返回 429。

公开页面使用后端返回的图片地址，私有图片按访问权限生成短期地址，表单不保存临时签名。登录用户直接更换本人头像见 [Blog 2.3](./blog.md#avatar)。上传成功的图片统一登记到[文件管理](#files)。

[21.1 上传文章封面或正文图片](#article-image) · [21.2 上传用户头像](#user-image) · [21.3 上传友链 Logo](#link-image) · [21.4 上传网站或站长图片](#site-image) · [21.5 上传社交图标或二维码](#social-image) · [21.6 上传经历 Logo](#experience-image) · [21.7 上传技能图标](#skill-image)

<a id="article-image"></a>
### 21.1 上传文章封面或正文图片

#### 21.1.1 基本信息

> 请求路径：/api/admin/articles/images
>
> 请求方式：POST
>
> 接口描述：在文章编辑器中上传。新稿无需文章 ID，已有稿件按编辑权限和归属检查。同一 IP 每 60 秒最多请求封面上传 5 次、正文插图上传 30 次，分别计数。
>
> 访问权限：新稿用 `blog:article:add`，已有稿件用 `blog:article:update` 或 `blog:article:update:own`

封面填 `cover`。正文插图在 Markdown 中引用稳定对象键，例如 `![河岸](articles/content/7f3a9c2e.webp)`，展示时再解析为图片地址。上传时的 `articleId` 记为文件的 `businessId`，新稿留空。回收站稿件不能上传图片。

#### 21.1.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| kind | string | 必须 | COVER 封面，CONTENT 正文插图 |
| articleId | number | 非必须 | 编辑已有稿件时必填，新稿省略 |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/articles/images
Content-Type: multipart/form-data

kind=COVER
file=@image.webp
```

编辑已有文章时上传正文插图：

```http
POST /api/admin/articles/images
Content-Type: multipart/form-data

kind=CONTENT
articleId=101
file=@river.webp
```

#### 21.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 图片预览地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "articles/cover/spring.webp",
    "url": "https://img.example.com/articles/cover/spring.webp"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，404 文章不存在，409 文章已回收，429 请求过于频繁，500 上传失败。

<a id="user-image"></a>
### 21.2 上传用户头像

#### 21.2.1 基本信息

> 请求路径：/api/admin/users/images
>
> 请求方式：POST
>
> 接口描述：只提交 file，按 USER_AVATAR 登记。创建或编辑用户时将返回的对象键填入 avatar。同一 IP 每 60 秒最多请求 5 次。
>
> 访问权限：`system:user:add` 或 `system:user:update`

此接口不修改账号。文件用途为 `USER_AVATAR`，`businessId` 为空，`uploaderId` 取当前后台账号 ID。保存用户时，新选头像须已登记为 `USER_AVATAR`，传入站长头像等其他用途的对象键返回 404。

#### 21.2.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/users/images
Content-Type: multipart/form-data

file=@image.webp
```

#### 21.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 头像签名地址，有效期 1 小时，示例省略签名参数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "avatar/32fa79141bc1400197949b0486ec89da.webp",
    "url": "https://img.example.com/avatar/32fa79141bc1400197949b0486ec89da.webp?signature=example"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="link-image"></a>
### 21.3 上传友链 Logo

#### 21.3.1 基本信息

> 请求路径：/api/admin/links/images
>
> 请求方式：POST
>
> 接口描述：后台添加或编辑友链时上传。同一 IP 每 60 秒最多请求 5 次。
>
> 访问权限：`blog:link:add` 或 `blog:link:update`

友链的 `logo` 也可以使用申请人提供的稳定 HTTP(S) 图片地址。

#### 21.3.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/links/images
Content-Type: multipart/form-data

file=@image.webp
```

#### 21.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 图片预览地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "links/cloud.webp",
    "url": "https://img.example.com/links/cloud.webp"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="site-image"></a>
### 21.4 上传网站或站长图片

#### 21.4.1 基本信息

> 请求路径：/api/admin/site/images
>
> 请求方式：POST
>
> 接口描述：提交 file 和 kind，服务端按 kind 鉴权并确定上传用途和目录。四种用途共用同一 IP 每 60 秒 5 次的限额。
>
> 访问权限：网站图片用 `system:website:update`，站长图片用 `system:website:owner:update`

上传时按[用途对照表](#files)登记文件，`businessId` 为站点 ID `1`，`uploaderId` 为后台登录用户 ID。上传后还需提交对应表单。例如上传站长头像时传 `kind=AVATAR`，将返回的 `key` 填入[站长资料](#owner)的 `avatar`。文件列表按 `purpose=OWNER_AVATAR` 查询。

#### 21.4.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| kind | string | 必须 | LOGO 网站 Logo，FAVICON 浏览器图标，AVATAR 站长头像，BACKGROUND 资料卡背景 |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/site/images
Content-Type: multipart/form-data

kind=LOGO
file=@image.webp
```

#### 21.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 图片预览地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "site/02b43f5fbbd54b9eb735270fb2130ad2.webp",
    "url": "https://img.example.com/site/02b43f5fbbd54b9eb735270fb2130ad2.webp?signature=example"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="social-image"></a>
### 21.5 上传社交图标或二维码

#### 21.5.1 基本信息

> 请求路径：/api/admin/social-links/images
>
> 请求方式：POST
>
> 接口描述：自定义图标填 icon，二维码填 actionValue。两种用途共用同一 IP 每 60 秒 5 次的限额。
>
> 访问权限：`system:social-link:add` 或 `system:social-link:update`

#### 21.5.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| kind | string | 必须 | ICON 自定义图标，QR 二维码 |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/social-links/images
Content-Type: multipart/form-data

kind=QR
file=@image.webp
```

#### 21.5.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 图片签名地址，有效期 1 小时，示例省略签名参数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "social/qr.webp",
    "url": "https://img.example.com/social/qr.webp"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="experience-image"></a>
### 21.6 上传经历 Logo

#### 21.6.1 基本信息

> 请求路径：/api/admin/experiences/images
>
> 请求方式：POST
>
> 接口描述：按 EXPERIENCE_LOGO 登记，返回的对象键填入 logo。同一 IP 每 60 秒最多请求 5 次。
>
> 访问权限：`cv:experience:add` 或 `cv:experience:update`

#### 21.6.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/experiences/images
Content-Type: multipart/form-data

file=@image.webp
```

#### 21.6.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | Logo 签名地址，有效期 1 小时，示例省略签名参数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "cv/field.webp",
    "url": "https://img.example.com/cv/field.webp"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="skill-image"></a>
### 21.7 上传技能图标

#### 21.7.1 基本信息

> 请求路径：/api/admin/skills/images
>
> 请求方式：POST
>
> 接口描述：选择自定义图标时上传，设置 iconType 为 2，并将对象键填入 icon。同一 IP 每 60 秒最多请求 5 次。
>
> 访问权限：`cv:skill:add` 或 `cv:skill:update`

上传用途为 `SKILL_ICON`，对象键以 `cv/` 开头。与经历 Logo 独立限流。预览地址有效期 1 小时，示例省略签名参数。

#### 21.7.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/admin/skills/images
Content-Type: multipart/form-data

file=@image.webp
```

#### 21.7.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- key | string | 必须 | 保存到表单的 OSS 对象键 |
| \|- url | string | 必须 | 图片预览地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "key": "cv/java.webp",
    "url": "https://img.example.com/cv/java.webp"
  }
}
```

**常见错误**　400 图片格式、大小或用途无效，403 无权上传，429 请求过于频繁，500 上传失败。

<a id="files"></a>
## 22. 文件管理

进入 **系统管理 → 文件管理**，可按原文件名或存储文件名搜索图片，也可按上传用途和时间筛选，点击预览或勾选删除。初始仅管理员拥有这些权限。作者和普通用户仍从各自的业务入口上传。

[22.1 查询文件](#files-list) · [22.2 预览文件](#files-preview) · [22.3 删除文件](#files-delete)

**上传时记录什么**

[业务图片上传](#images)和[本人头像上传](./blog.md#avatar)成功后，每个 OSS 对象在 [文件表](../../SQL/drifting_leaves.sql#L499) 中登记一次。外部图片链接不登记。用途由服务端根据上传入口和 `kind` 确定。

| 上传入口 | kind | purpose | 对象键前缀 | 列表显示 |
| --- | --- | --- | --- | --- |
| 文章图片 | COVER | ARTICLE_COVER | `articles/cover/` | 文章封面 |
| 文章图片 | CONTENT | ARTICLE_CONTENT | `articles/content/` | 文章正文插图 |
| 本人或后台用户头像 | — | USER_AVATAR | `avatar/` | 用户头像 |
| 友链图片 | — | LINK_LOGO | `links/` | 友链 Logo |
| 网站或站长图片 | LOGO | SITE_LOGO | `site/` | 网站 Logo |
| 网站或站长图片 | FAVICON | SITE_FAVICON | `site/` | 浏览器图标 |
| 网站或站长图片 | AVATAR | OWNER_AVATAR | `owner/` | 站长头像 |
| 网站或站长图片 | BACKGROUND | OWNER_BACKGROUND | `owner/` | 站长资料卡背景 |
| 社交图片 | ICON | SOCIAL_ICON | `social/` | 社交图标 |
| 社交图片 | QR | SOCIAL_QR | `social/` | 社交二维码 |
| 经历图片 | — | EXPERIENCE_LOGO | `cv/` | 经历 Logo |
| 技能图片 | — | SKILL_ICON | `cv/` | 技能图标 |

`purpose` 说明上传用途，`businessId` 说明文件是给哪条记录上传的。例如用户 12 编辑文章 101 时上传正文插图，`purpose` 为 `ARTICLE_CONTENT`，`businessId` 为 `101`，`uploaderId` 为 `12`。更换本人头像时，`businessId` 为头像所属用户 ID。上传时还没有对应记录或不知道其 ID，就留空，后续无需回填。该字段不参与删除判断。

**文件名如何保存**

上传 `river.webp` 后，若服务端生成的 OSS 对象键为 `articles/content/7f3a9c2e.webp`，则原文件名 `originalName` 为 `river.webp`，存储文件名 `storedName` 为 `7f3a9c2e.webp`。两者都含扩展名。预览和删除仍由后端按文件 ID 查完整对象键。

<a id="files-list"></a>
### 22.1 查询文件

#### 22.1.1 基本信息

> 请求路径：/api/admin/files
>
> 请求方式：GET
>
> 接口描述：分页查询已上传文件，按上传时间、文件 ID 倒序排列。只提交已选择的时间，未选择时省略对应参数。
>
> 访问权限：`system:file:list`

#### 22.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 原文件名或存储文件名，按原文匹配子串，最多 100 个字符 |
| purpose | string | 非必须 | 上传用途，按对照表填写完整名称，如 SITE_LOGO。区分大小写，空白表示不限 |
| startTime | string | 非必须 | 上传起始时间，包含，可单独传入 |
| endTime | string | 非必须 | 上传结束时间，不包含，可单独传入 |

时间格式为 `yyyy-MM-dd HH:mm:ss`，空白值按未选择处理。两项都传时，起始时间须早于结束时间。

请求参数样例：

```http
GET /api/admin/files?pageNum=1&pageSize=10&purpose=USER_AVATAR&keyword=image
```

只筛选指定时间及之后上传的文件：

```http
GET /api/admin/files?startTime=2026-05-18%2010:00:00
```

#### 22.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 文件 ID，用于预览和删除 |
| \|- \|- originalName | string | 必须 | 原文件名 |
| \|- \|- storedName | string | 必须 | 上传后的存储文件名，含扩展名，不含目录 |
| \|- \|- mimeType | string | 必须 | 文件媒体类型 |
| \|- \|- sizeBytes | number | 必须 | 文件大小，单位为字节，非负整数 |
| \|- \|- purpose | string | 必须 | 上传时的用途 |
| \|- \|- businessId | number | 非必须 | 上传时对应的记录 ID，如文章 ID 或头像所属用户 ID |
| \|- \|- uploaderId | number | 必须 | 实际上传人的用户 ID |
| \|- \|- createTime | string | 必须 | 上传时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 801,
        "originalName": "image.webp",
        "storedName": "32fa79141bc1400197949b0486ec89da.webp",
        "mimeType": "image/webp",
        "sizeBytes": 184320,
        "purpose": "USER_AVATAR",
        "businessId": null,
        "uploaderId": 12,
        "createTime": "2026-05-18 10:15:00"
      }
    ]
  }
}
```

**常见错误**　400 分页、用途或时间范围无效。

<a id="files-preview"></a>
### 22.2 预览文件

#### 22.2.1 基本信息

> 请求路径：/api/admin/files/{id}/preview
>
> 请求方式：GET
>
> 接口描述：按文件 ID 获取图片预览地址，在文件管理页打开大图。
>
> 访问权限：`system:file:preview`

后端从文件表取对象键。私有图片返回短期签名地址，过期后重新请求预览即可。

#### 22.2.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| id | number | 必须 | 文件 ID |

请求参数样例：

```http
GET /api/admin/files/801/preview
```

#### 22.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 预览信息 |
| \|- url | string | 必须 | 图片签名地址，有效期 1 小时，示例省略签名参数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "url": "https://img.example.com/avatar/32fa79141bc1400197949b0486ec89da.webp"
  }
}
```

**常见错误**　403 无预览权限，404 文件记录或 OSS 对象不存在。

<a id="files-delete"></a>
### 22.3 永久删除文件

#### 22.3.1 基本信息

> 请求路径：/api/admin/files
>
> 请求方式：DELETE
>
> 接口描述：按 ID 删除一个或多个文件。即使文章、头像等仍在使用该文件，也允许直接删除。
>
> 访问权限：`system:file:delete`

**删除后原页面可能缺图。** 系统保留文章正文、封面、头像等原业务字段，不检查引用，也不自动替换图片。删除文件不经过文章回收站。

后端逐个按文件 ID 读取对象键。OSS 删除成功或对象已不存在时，物理删除文件记录。记录已删除时跳过。OSS 删除失败时保留相应记录，继续处理其余文件，可以用原 ID 列表重试。

#### 22.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| ids | number[] | 必须 | 文件 ID 列表，单个删除时传一项，每次 1～100 项 |

请求参数样例：

```http
DELETE /api/admin/files
```

```json
{
  "ids": [801]
}
```

#### 22.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | null | 非必须 | 操作成功，无返回内容 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

**常见错误**　400 未选择文件，403 无删除权限，500 有文件删除失败，已成功删除的文件不回滚。
