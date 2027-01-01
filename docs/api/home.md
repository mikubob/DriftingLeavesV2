# DriftingLeaves Home 首页接口设计

首页先读取[站点资料](#site)和[社交链接](#social)。页面展示成功后[记录一次访问](#views)，并[登记在线访客](#heartbeat)。

[1. 站点和社交链接](#public)　[2. 页面访问与在线心跳](#traffic)

**调用约定**

- 请求路径已含基址 `/api`。公开访问，无需登录。可选的 `Authorization: Bearer <token>` 只识别博客令牌，后台令牌不关联访问身份。
- HTTP 接口统一返回 `code`、`msg`、`data`。HTTP 状态与 `code` 相同。200 成功，400 参数错误，401 未登录或凭据失效，403 无权访问，404 未找到，409 数据冲突，429 请求过于频繁，500 服务异常。
- HTTP 业务接口响应携带 `Cache-Control: no-store`，浏览器和代理不得缓存。
- IP 被封禁时，HTTP 业务请求返回 403 和“当前 IP 已被封禁”，在线登记和心跳也会被拒绝。解封或到期后自动放行。
- 业务 ID 为正整数，后端使用 `Long`，前端使用 `number`。JSON 中的 ID 和 ID 数组元素均不加引号，可空 ID 保留 `null`。访问上报和在线登记使用浏览器生成的 UUID 字符串 `visitorKey`。
- 数量、大小和状态使用 JSON 数字。枚举只接受表中列出的值。超过 `9007199254740991` 的整数在 JavaScript 中可能丢失精度。
- 访问上报的站点、路径与 UUID 按[访问和心跳约定](#traffic)校验。HTTP 上报格式错误或字段超长返回 400，WebSocket 握手参数错误返回 400，连接建立后使用关闭码。
- 跨域请求须来自允许的站点。按需携带 `Authorization`、`Content-Type`、`Accept`。
- 日期时间统一使用北京时间，精确到秒，格式为 `yyyy-MM-dd HH:mm:ss`。纯日期格式为 `yyyy-MM-dd`。
- 展示列表一次返回全部数据，无需分页。可空项用 `null` 表示，本端没有资料编辑接口。
- 响应表中的“非必须”允许值为空。嵌套行属于上一级对象或数组元素。

**失败样例**

```json
{
  "code": 400,
  "msg": "访客标识格式错误",
  "data": null
}
```

<a id="public"></a>
## 1. 站点和社交链接

Home 和 [Blog](./blog.md#shared) 共用站点资料。[CV](./cv.md#shared) 也使用下方的社交链接。图片字段为可直接使用的地址，值为空时跳过。后台表单中的对象键和预览字段不在公开响应中返回。内置图标按名称加载，自定义图标及二维码使用图片地址。

<a id="site"></a>
### 1.1 查询网站和站长资料

#### 1.1.1 基本信息

> 请求路径：/api/site
>
> 请求方式：GET
>
> 接口描述：首页和博客共用网站资料、站长资料和三个开放开关。图片返回一小时有效的签名地址，未设置或文件已删除时返回 null。
>
> 访问权限：公开

站长资料独立于登录账号。后台保存后，下次请求返回最新资料。图片地址过期时重新请求本接口。响应不含审核开关、保留天数、对象键或后台预览字段。

#### 1.1.2 请求参数

无

请求参数样例：

```http
GET /api/site
```

#### 1.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- siteName | string | 必须 | 网站名称 |
| \|- description | string | 非必须 | 网站简介 |
| \|- logo | string | 非必须 | 网站 Logo 地址 |
| \|- favicon | string | 非必须 | 浏览器图标地址 |
| \|- recordInfo | string | 非必须 | 备案信息 |
| \|- startTime | string | 非必须 | 建站时间 |
| \|- headerNotification | string | 非必须 | 顶部通知 |
| \|- sidebarAnnouncement | string | 非必须 | 侧栏公告 |
| \|- footerCopyright | string | 非必须 | 页脚版权 |
| \|- commentEnabled | number | 必须 | 评论和回复，1 开启，0 关闭 |
| \|- guestbookEnabled | number | 必须 | 留言和回复，1 开启，0 关闭 |
| \|- linkApplyEnabled | number | 必须 | 友链申请，1 开启，0 关闭，申请还需登录并验证邮箱 |
| \|- owner | object | 必须 | 公开资料卡 |
| \|- \|- nickname | string | 非必须 | 站长公开昵称 |
| \|- \|- avatar | string | 非必须 | 站长头像地址 |
| \|- \|- intro | string | 非必须 | 站长简介 |
| \|- \|- cardBackground | string | 非必须 | 资料卡背景图地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "siteName": "DriftingLeaves",
    "description": "记录沿途风景和开发笔记。",
    "logo": "https://img.example.com/site/02b43f5fbbd54b9eb735270fb2130ad2.webp?signature=example",
    "favicon": "https://img.example.com/site/01bbd764568a4aedbd9c5080a13a64d5.png?signature=example",
    "recordInfo": null,
    "startTime": "2025-09-01 00:00:00",
    "headerNotification": "欢迎来访",
    "sidebarAnnouncement": "每周六更新。",
    "footerCopyright": "© 2026 DriftingLeaves",
    "commentEnabled": 1,
    "guestbookEnabled": 1,
    "linkApplyEnabled": 1,
    "owner": {
      "nickname": "青叶",
      "avatar": "https://img.example.com/owner/f5f6d42a2b2f46128ad64b703f7beaea.webp?signature=example",
      "intro": "喜欢散步和写代码。",
      "cardBackground": "https://img.example.com/owner/2bdaeefa49934a438748efa65a36546d.webp?signature=example"
    }
  }
}
```

**常见错误**　403 表示当前 IP 已被封禁。

<a id="social"></a>
### 1.2 查询社交链接

#### 1.2.1 基本信息

> 请求路径：/api/social-links
>
> 请求方式：GET
>
> 接口描述：只列出可见项，按显示顺序、ID 升序排列。邮箱由站长单独填写。图片签名地址有效期为 1 小时，文件已删除时返回 null。
>
> 访问权限：公开

#### 1.2.2 请求参数

无

请求参数样例：

```http
GET /api/social-links
```

#### 1.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 三端共用的链接，全部隐藏时为 [] |
| \|- id | number | 必须 | 链接 ID |
| \|- name | string | 必须 | 链接名称 |
| \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- icon | string | 非必须 | 内置图标名或图片地址，图片已删除时为空 |
| \|- actionType | number | 必须 | 1 打开网址，2 发送邮件，3 展示二维码，4 复制账号 |
| \|- actionValue | string | 非必须 | 对应网址、公开邮箱、二维码图片地址或账号文本，二维码已删除时为空 |

社交链接和[简历技能](./cv.md#skills)都按 `iconType` 区分内置名称和图片地址。图片地址为空时跳过对应图片，二维码为空时不打开弹窗。地址过期后重新请求列表。示例省略签名参数。

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 41,
      "name": "GitHub",
      "iconType": 1,
      "icon": "github",
      "actionType": 1,
      "actionValue": "https://github.com/example"
    },
    {
      "id": 42,
      "name": "来信",
      "iconType": 1,
      "icon": "mail",
      "actionType": 2,
      "actionValue": "hello@example.com"
    },
    {
      "id": 43,
      "name": "公众号",
      "iconType": 2,
      "icon": "https://img.example.com/social/chat.webp",
      "actionType": 3,
      "actionValue": "https://img.example.com/social/qr.webp"
    },
    {
      "id": 44,
      "name": "复制账号",
      "iconType": 1,
      "icon": "copy",
      "actionType": 4,
      "actionValue": "leaf_notes"
    }
  ]
}
```

**常见错误**　403 表示当前 IP 已被封禁。

<a id="traffic"></a>
## 2. 页面访问与在线心跳

三个站点共用这两个接口。浏览器首次访问时生成随机 UUID，保存在本地，后续请求复用。服务端从连接或可信代理获取实际 IP。普通访问与文章阅读均按成功请求计数，同一页面的多个组件共用一次上报，避免自动重试。仅有效的博客令牌关联本次访问，过去的匿名记录保持不变。

[后台分站统计](./admin.md#stats)按站点和时间区间分别计算 PV 和 UV。同一 UUID 在首页打开两次、在简历打开一次，首页 PV 为 2、UV 为 1，简历 PV 和 UV 均为 1。

访问上报和 WebSocket 握手均核对浏览器自动发送的 `Origin`。协议、主机和有效端口须与 `site` 对应的站点基址一致，忽略基址中的路径。未配置站点、缺少来源或来源不符时拒绝上报或连接。跨域调用还须配置跨域白名单。`referrerHost` 仅用于记录上一页的来源，不能代替 `Origin`。

<a id="views"></a>
### 2.1 记录一次页面访问

#### 2.1.1 基本信息

> 请求路径：/api/page-views
>
> 请求方式：POST
>
> 接口描述：普通页面展示成功后上报一次，刷新或重新打开另计一次。同页多个组件共用一次上报。浏览器 Origin 须与 site 对应的站点基址同源。
>
> 访问权限：公开

[Blog 阅读详情](./blog.md#read) 自行记录访问并累加阅读量，文章页跳过本接口。同源文章详情 GET 可省略 `Origin`，普通页面上报仍须提供。服务端只保留路径和来源域名，IP、地区、设备和登录用户由服务端识别。

#### 2.1.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| site | string | 必须 | 站点，HOME、CV 或 BLOG |
| visitorKey | string | 必须 | 浏览器持久化的随机 UUID，36 位小写标准格式，包含短横线 |
| pagePath | string | 必须 | 站内路径，以单个 / 开头，不能含查询串、片段、反斜杠或空白，最多 1024 个字符 |
| referrerHost | string | 非必须 | 仅填来源主机名，不含协议、端口或路径，最多 253 个字符，直接访问可留空 |

请求参数样例：

```http
POST /api/page-views
Origin: https://home.example.com
```

```json
{
  "site": "HOME",
  "visitorKey": "4a79c217-462a-43b4-85ef-7eb97e059938",
  "pagePath": "/",
  "referrerHost": "search.example.com"
}
```

#### 2.1.3 响应数据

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

**常见错误**　400 表示路径或 UUID 无效。来源不符或 IP 被封禁返回 403，不计入统计。

<a id="heartbeat"></a>
### 2.2 登记在线访客

#### 2.2.1 基本信息

> 请求路径：/api/ws/visitor
>
> 请求方式：WS
>
> 接口描述：页面打开后登记站点和浏览器 UUID。同站多标签页只计一人，最后一个连接关闭时立即离线。每 30 秒发送心跳，90 秒无心跳清理失联连接。
>
> 访问权限：公开

#### 2.2.2 握手查询参数

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| site | string | 是 | `HOME`、`BLOG` 或 `CV`，须与浏览器的 `Origin` 对应 |
| visitorKey | string | 是 | 与页面访问上报共用的 36 位带短横线的小写 UUID |

```text
wss://home.example.com/api/ws/visitor?site=HOME&visitorKey=4a79c217-462a-43b4-85ef-7eb97e059938
```

握手成功即登记，不发送额外的登记消息或确认消息。每个标签页维持一条连接，单页应用切换路由时复用。同站点的标签页共用 UUID，跨站独立计数，无须共享 UUID。前台只接收心跳响应，不接收人数。

#### 2.2.3 心跳与离线

- 连接打开后每 30 秒发送纯文本 `ping`，服务端复查 IP 封禁并回复纯文本 `pong`。每秒清理连续 90 秒未发心跳的连接。
- 正常关闭或检测到传输错误时移除该连接。最后一个标签页离开时该访客离线。刷新时旧连接先关闭可能引起短暂的人数变化。
- 断网恢复或服务重启后沿用原 UUID 重连，不补报页面访问。连接、重连和心跳不写入访客或访问记录，不增加 PV、UV 或文章阅读量。
- 握手参数缺失或格式错误返回 HTTP 400。来源缺失、不匹配或 IP 被封禁返回 HTTP 403。建立连接后发送其他文本、IP 被封禁或心跳超时，关闭码为 `1008`。遇到策略拒绝时避免反复重连。
