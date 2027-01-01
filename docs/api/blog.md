# DriftingLeaves Blog 博客接口设计

读者可先[注册](#register)并[登录](#login)，再[订阅通知](#subscribe)、[阅读文章](#read)、[发表评论](#comment-add)或[点赞](#like)，最后可在个人中心[退订](#unsubscribe)。

[1. 注册与登录](#auth)　[2. 个人中心](#account)　[3. GitHub 与 Gitee](#oauth)　[4. 文章、归档与导航](#articles)　[5. 评论、回复与点赞](#discussion)　[6. 留言板](#guestbook)　[7. 友情链接](#links)　[8. 邮件订阅](#subscription)　[共用接口](#shared)

**调用约定**

- 请求路径已含基址 `/api`。使用请求头 `Authorization: Bearer <token>` 携带博客令牌。需登录的接口收到后台令牌时返回 401。可匿名浏览的接口仅用有效博客令牌识别当前用户。
- HTTP 接口统一返回 `code`、`msg`、`data`。HTTP 状态与 `code` 相同。200 成功，400 参数错误，401 未登录或凭据失效，403 无权访问，404 未找到，409 数据冲突，429 请求过于频繁，500 服务异常。
- HTTP 业务接口响应携带 `Cache-Control: no-store`，浏览器和代理不得缓存。
- IP 封禁检查先于鉴权和限流。命中时返回 403 和“当前 IP 已被封禁”，解封或到期后自动放行。
- 业务 ID 为正整数，后端使用 `Long`，前端使用 `number`。JSON 中的 ID 和 ID 数组元素均不加引号，可空 ID 保留 `null`。图形验证码标识 `captchaId` 和浏览器 UUID `visitorKey` 使用字符串。
- 数量、大小和状态使用 JSON 数字。枚举只接受表中列出的值。超过 `9007199254740991` 的整数在 JavaScript 中可能丢失精度。
- 必填文本去除首尾空白后不能为空。密码、验证码和授权票据按原值校验。参数格式错误、超长或超出范围返回 400。
- 跨域请求须来自允许的站点。按需携带 `Authorization`、`Content-Type`、`Accept`。Blog 文章详情另用 `X-Visitor-Key` 和可选的 `X-Referrer-Host`。
- 日期时间统一使用北京时间，精确到秒，格式为 `yyyy-MM-dd HH:mm:ss`。纯日期格式为 `yyyy-MM-dd`。
- 分页传正整数 `pageNum`、`pageSize`，默认 1、10。`pageSize` 最大为 100，超出返回 400。`data.total` 为总条数，`data.rows` 为本页数组，空页返回 `[]`。
- 新增通常返回 ID，修改和删除成功返回 `data: null`。PUT 提交对应表单的完整内容。可空字段传 `null` 清除，允许清空的列表传 `[]`。关键字去除首尾空白，空串按未筛选处理，最多 100 个字符。
- 响应表中的“非必须”允许值为空。嵌套行属于上一级对象或数组元素。

**失败样例**

```json
{
  "code": 401,
  "msg": "请先登录",
  "data": null
}
```

<a id="shared"></a>
**共用接口**

| 用途 | 调用 | 参数与响应 |
| --- | --- | --- |
| 网站和站长资料、开放开关 | `GET /api/site` | [Home 1.1](./home.md#site) |
| 可见社交链接和图标 | `GET /api/social-links` | [Home 1.2](./home.md#social) |
| 页面成功打开后上报一次 | `POST /api/page-views` | [Home 2.1](./home.md#views) |
| 登记在线访客并发送心跳 | `WS /api/ws/visitor` | [Home 2.2](./home.md#heartbeat) |

`GET /api/site` 无需登录，直接使用返回的图片地址。未设置或已删除的图片跳过展示，地址过期后重新获取。三个开放开关分别控制评论、留言和友链申请入口。

社交链接按返回顺序展示，邮箱直接使用站长填写的地址。`iconType` 为 1 时按名称加载内置图标，为 2 时使用返回的图片地址。自定义图标或二维码为空时跳过对应图片，签名过期后重新请求列表。

访问上报和 WebSocket 握手的 `Origin` 须与 `DL_BLOG_URL` 同源，详见[来源校验](./home.md#traffic)。站点传 `BLOG`，普通访问、文章详情和在线登记使用同一浏览器 UUID。[文章阅读页](#read)由详情接口记一次访问，只发心跳。首页、归档等普通页面按下例上报。

`POST /api/page-views` 请求样例

```json
{
  "site": "BLOG",
  "visitorKey": "4a79c217-462a-43b4-85ef-7eb97e059938",
  "pagePath": "/archives",
  "referrerHost": null
}
```

WebSocket 握手示例

```text
wss://blog.example.com/api/ws/visitor?site=BLOG&visitorKey=4a79c217-462a-43b4-85ef-7eb97e059938
```

连接成功即登记，每 30 秒发送纯文本 `ping`，服务端回复 `pong`。同站多标签页只计一人，最后一个连接关闭时立即离线。详见[访客登记与重连](./home.md#heartbeat)。

仅 `POST /api/page-views` 成功时返回以下结果。

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

<a id="auth"></a>
## 1. 注册与登录

博客和[后台](./admin.md#auth)共用账号，分别登录、查询本人信息和退出。密码登录和第三方登录均只签发博客令牌。进入后台须单独[登录后台](./admin.md#login)。

[1.1 获取图形验证码](#captcha) · [1.2 发送邮箱验证码](#email-codes) · [1.3 邮箱注册](#register) · [1.4 密码登录](#login) · [1.5 找回密码](#reset-password) · [1.6 退出登录](#logout)

<a id="captcha"></a>
### 1.1 获取图形验证码

#### 1.1.1 基本信息

> 请求路径：/api/auth/captcha
>
> 请求方式：GET
>
> 接口描述：获取验证码图片和标识，默认有效 2 分钟。刷新时替换两者，每次发送邮箱验证码须使用新的图形验证码。同一 IP 每 60 秒最多获取 10 次。
>
> 访问权限：公开

#### 1.1.2 请求参数

无

请求参数样例：

```http
GET /api/auth/captcha
```

#### 1.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- captchaId | string | 必须 | 图形验证码标识 |
| \|- image | string | 必须 | 图片 Data URL，示例省略图片数据 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "captchaId": "cap-demo",
    "image": "data:image/png;base64,<image>"
  }
}
```

**常见错误**　429 表示刷新过于频繁。

<a id="email-codes"></a>
### 1.2 发送邮箱验证码

#### 1.2.1 基本信息

> 请求路径：/api/auth/email-codes
>
> 请求方式：POST
>
> 接口描述：图形验证码校验一次即失效。HTML 邮件主题包含当前网站名称和验证码用途，6 位数字验证码默认有效 5 分钟。同一 IP 每 60 秒最多请求 1 次，各用途共用限额。
>
> 访问权限：注册和找回密码公开，验证或换绑邮箱需登录

图形码为 4 位字母或数字，字母不区分大小写。邮箱验证码按邮箱和用途区分，保留前导零。服务端去除 `purpose` 的首尾空格后按枚举名匹配。例如 `" REGISTER "` 表示注册。数字 `0`、字符串 `"0"`、小写或未知用途均返回 400，不消耗图形码。发送 `BIND_EMAIL` 时携带博客令牌，验证码仅限该账号使用。同一邮箱、用途和账号重发后覆盖旧码，核验成功或连续输错 5 次后失效。过期后重新获取。

#### 1.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| email | string | 必须 | 邮箱地址，最多 254 个字符 |
| purpose | string | 必须 | REGISTER 注册，RESET_PASSWORD 找回密码，BIND_EMAIL 验证或换绑邮箱，忽略首尾空格，区分大小写，不接受序号 |
| captchaId | string | 必须 | 图形验证码标识 |
| captcha | string | 必须 | 图中字符 |

请求参数样例：

```http
POST /api/auth/email-codes
```

```json
{
  "email": "lin@example.com",
  "purpose": "REGISTER",
  "captchaId": "cap-demo",
  "captcha": "K8MP"
}
```

#### 1.2.3 响应数据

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

**常见错误**　400 图形验证码错误或过期，401 验证邮箱时缺少博客登录，429 发送过于频繁，500 邮件发送失败。

<a id="register"></a>
### 1.3 邮箱注册

#### 1.3.1 基本信息

> 请求路径：/api/auth/register
>
> 请求方式：POST
>
> 接口描述：用 REGISTER 验证码注册。验证成功后记录邮箱验证时间，只分配启用的 USER 角色。
>
> 访问权限：公开

用户名为 1～64 个汉字、英文字母、数字、下划线或短横线，禁止 `@`。注册、后台维护和第三方首次登录共用此规则，用户名与邮箱分别按不区分大小写的方式判重。邮箱须格式有效，最多 254 个字符。

博客注册与后台创建账号共用用户名规则。用户名去除首尾空白后校验。注册、登录、设置和重置密码时均按原值校验 8～20 个字符，密码不能全为空白。注册后调用[密码登录](#login)。角色和权限由服务端分配。

#### 1.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| username | string | 必须 | 唯一用户名，限汉字、英文字母、数字、下划线和短横线，1～64 个字符 |
| nickname | string | 必须 | 显示昵称，最多 64 个字符 |
| email | string | 必须 | 邮箱地址，最多 254 个字符 |
| emailCode | string | 必须 | 对应邮箱和用途的一次性验证码，6 位数字字符串，保留前导零 |
| password | string | 必须 | 本站密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
POST /api/auth/register
```

```json
{
  "username": "lin",
  "nickname": "小林",
  "email": "lin@example.com",
  "emailCode": "046281",
  "password": "<password>"
}
```

#### 1.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 新用户 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 18
}
```

**常见错误**　400 验证码无效，409 用户名或邮箱已被使用。USER 缺失或停用时返回 409 并提示普通用户角色不可用。

<a id="login"></a>
### 1.4 密码登录

#### 1.4.1 基本信息

> 请求路径：/api/auth/login
>
> 请求方式：POST
>
> 接口描述：使用用户名或已验证邮箱及密码登录，取得博客令牌。携带有效博客令牌重新登录同一账号时，新令牌可在 5 分钟内用于确认身份。
>
> 访问权限：公开

普通登录无需携带令牌。确认身份时按[个人中心](#account)的步骤携带原博客令牌。IP 被封禁时返回 403，不进入登录流程。

账号含 `@` 时只匹配已验证邮箱，其他输入只匹配用户名。未设置本站密码时请用已绑定平台登录。服务端记录登录入口 `BLOG` 和认证结果，成功后更新最近登录时间、IP 和所在地。同一 IP 每 60 秒最多请求 10 次，与后台分开计数。

#### 1.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| account | string | 必须 | 用户名或已验证邮箱，去除首尾空白，含 @ 时只按邮箱查询 |
| password | string | 必须 | 本站密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
POST /api/auth/login
```

```json
{
  "account": "lin@example.com",
  "password": "<password>"
}
```

#### 1.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- token | string | 必须 | 博客令牌，不能用于管理端 |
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

**常见错误**　400 参数格式或长度错误，401 账号或密码错误，或确认身份时登录了其他账号，403 账号停用或当前 IP 已被封禁，429 登录过于频繁。

<a id="reset-password"></a>
### 1.5 找回密码

#### 1.5.1 基本信息

> 请求路径：/api/auth/reset-password
>
> 请求方式：POST
>
> 接口描述：通过启用账号当前已验证邮箱的 RESET_PASSWORD 验证码设置新密码。成功后注销博客和后台全部会话。
>
> 访问权限：公开

#### 1.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| email | string | 必须 | 邮箱地址，最多 254 个字符 |
| emailCode | string | 必须 | 对应邮箱和用途的一次性验证码，6 位数字字符串，保留前导零 |
| newPassword | string | 必须 | 新密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
POST /api/auth/reset-password
```

```json
{
  "email": "lin@example.com",
  "emailCode": "072951",
  "newPassword": "<new-password>"
}
```

#### 1.5.3 响应数据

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

**常见错误**　400 验证码无效或邮箱未验证。

<a id="logout"></a>
### 1.6 退出登录

#### 1.6.1 基本信息

> 请求路径：/api/auth/logout
>
> 请求方式：POST
>
> 接口描述：仅注销当前博客令牌，前端清除本地登录信息。后台会话保持有效。
>
> 访问权限：登录用户

#### 1.6.2 请求参数

无

请求参数样例：

```http
POST /api/auth/logout
```

#### 1.6.3 响应数据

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

**常见错误**　401 表示当前会话已失效。

<a id="account"></a>
## 2. 个人中心

所有操作均作用于当前用户。换绑邮箱、设置或清除密码、绑定或解绑平台前，复用[密码登录](#login)或已绑定平台的 [LOGIN](#authorize) 确认身份。无本站密码时使用已绑定平台即可。继续操作前核对重新登录的用户 ID 与原账号一致，切换账号则中止原操作。待绑定的新平台和目标邮箱验证码不能代替原账号身份确认。

使用密码确认身份时，在 `POST /api/auth/login` 请求中携带 `Authorization: Bearer <原博客令牌>`，按原值提交同一账号的登录凭据。账号不一致返回 401。成功后使用响应中的新令牌调用敏感接口，5 分钟内有效，原令牌不会获得确认状态。邮箱验证成功后需再次确认才能修改密码。

```http
POST /api/auth/login
Authorization: Bearer <原博客令牌>
Content-Type: application/json

{"account":"lin","password":"<password>"}
```

使用已绑定平台确认身份时，获取 `LOGIN` 授权地址和提交回调都要携带同一原博客令牌。回调匹配到本人后，仅返回的新博客令牌获得 5 分钟确认状态。未绑定或属于其他用户时返回 401，不创建账号。绑定和解绑成功后，本次确认失效。

第三方账号可以直接登录，无需先设置密码或绑定邮箱。服务端逐次检查清除密码或解绑后是否仍有可用登录方式，停用的平台不计入。同一账号应等上一次操作完成后再提交下一次。项目接受并发请求各自通过校验并同时返回 200 的低概率风险。若同时清除密码和解绑最后一个可用平台，或无密码账号同时解绑仅剩的两个平台，账号可能失去全部登录方式。若检查时已无其他可用登录方式，返回 409。

[2.1 查询本人信息](#me) · [2.2 修改公开资料](#profile) · [2.3 更换本人头像](#avatar) · [2.4 验证、绑定或换绑邮箱](#email) · [2.5 设置或修改密码](#password) · [2.6 清除本站密码](#clear-password)

<a id="me"></a>
### 2.1 查询本人信息

#### 2.1.1 基本信息

> 请求路径：/api/me
>
> 请求方式：GET
>
> 接口描述：使用博客令牌读取账号资料、已绑定平台、启用角色和有效权限。
>
> 访问权限：登录用户

#### 2.1.2 请求参数

无

请求参数样例：

```http
GET /api/me
```

#### 2.1.3 响应数据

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
    "id": 18,
    "username": "lin",
    "nickname": "小林",
    "email": "lin@example.com",
    "emailVerifiedTime": "2026-05-16 09:00:00",
    "avatar": "https://img.example.com/avatar/lin.webp",
    "intro": "周末去徒步。",
    "hasPassword": 1,
    "sources": [],
    "roles": [
      "USER"
    ],
    "permissions": []
  }
}
```

**常见错误**　401 表示登录已失效。

<a id="profile"></a>
### 2.2 修改公开资料

#### 2.2.1 基本信息

> 请求路径：/api/me
>
> 请求方式：PUT
>
> 接口描述：修改昵称和简介。头像单独上传。
>
> 访问权限：登录用户

#### 2.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| nickname | string | 必须 | 显示昵称，最多 64 个字符 |
| intro | string | 非必须 | 个人简介，传 null 清空，最多 500 个字符 |

请求参数样例：

```http
PUT /api/me
```

```json
{
  "nickname": "小林",
  "intro": "周末去徒步。"
}
```

#### 2.2.3 响应数据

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

**常见错误**　400 昵称为空。

<a id="avatar"></a>
### 2.3 更换本人头像

#### 2.3.1 基本信息

> 请求路径：/api/me/avatar
>
> 请求方式：POST
>
> 接口描述：只提交 file，服务端按 USER_AVATAR 登记并直接更新本人头像。同一 IP 每 60 秒最多请求 3 次。
>
> 访问权限：登录用户

本站头像与[站长公开头像](./admin.md#owner)分别维护。与[后台图片上传](./admin.md#images)共用格式、大小和像素限制。每次只处理 `file` 字段中的第一张图片，忽略多余文件。本人头像和后台头像上传分别计数。

服务端将图片保存到 `avatar/` 目录，`businessId` 和 `uploaderId` 均取当前博客账号 ID。前端无需传 `kind`、`purpose`、目录或用户 ID。更换后旧头像文件保留。新头像文件被管理员删除后，本人信息中的 `avatar` 返回 `null`。

#### 2.3.2 请求参数

参数格式：multipart/form-data

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| file | file | 必须 | 单张 JPG、JPEG、PNG、GIF 或 WebP。默认最多 10 MB，宽高各不超过 8192 像素，总像素不超过 1600 万 |

请求参数样例：

```http
POST /api/me/avatar
Content-Type: multipart/form-data

file=@image.webp
```

#### 2.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- avatar | string | 必须 | 新头像签名地址，有效期 1 小时，示例省略签名参数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "avatar": "https://img.example.com/avatar/7d1b614375bf43b6954ab210e50eed2a.webp?signature=example"
  }
}
```

**常见错误**　400 图片无效或超限，401 登录已失效或账号已停用，429 请求过于频繁，500 上传失败时保留原头像。

<a id="email"></a>
### 2.4 验证、绑定或换绑邮箱

#### 2.4.1 基本信息

> 请求路径：/api/me/email
>
> 请求方式：PUT
>
> 接口描述：填写目标邮箱及本人申请的 BIND_EMAIL 验证码。地址和验证时间一起更新，成功后本次身份确认失效。
>
> 访问权限：登录用户，用原账号密码或已绑定平台重新登录确认身份

邮箱变更后订阅偏好不变，后续通知使用当前已验证邮箱。

#### 2.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| email | string | 必须 | 待验证的邮箱，最多 254 个字符 |
| emailCode | string | 必须 | 对应邮箱和用途的一次性验证码，6 位数字字符串，保留前导零 |

请求参数样例：

```http
PUT /api/me/email
Authorization: Bearer <确认身份后的新博客令牌>
```

```json
{
  "email": "lin.new@example.com",
  "emailCode": "835017"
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

**常见错误**　401 需要再次登录确认身份，400 验证码无效，409 邮箱已被其他账号使用。

<a id="password"></a>
### 2.5 设置或修改密码

#### 2.5.1 基本信息

> 请求路径：/api/me/password
>
> 请求方式：PUT
>
> 接口描述：第三方登录用户也可首次设置本站密码。成功后注销博客和后台全部会话，请重新登录。
>
> 访问权限：登录用户，用原账号密码或已绑定平台重新登录确认身份

#### 2.5.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| newPassword | string | 必须 | 新密码，保留首尾空白，8～20 个字符 |

请求参数样例：

```http
PUT /api/me/password
Authorization: Bearer <确认身份后的新博客令牌>
```

```json
{
  "newPassword": "<new-password>"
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

**常见错误**　401 需要再次登录确认身份。

<a id="clear-password"></a>
### 2.6 清除本站密码

#### 2.6.1 基本信息

> 请求路径：/api/me/password
>
> 请求方式：DELETE
>
> 接口描述：须有已启用的绑定平台。请勿与解绑请求并发提交。清除后注销博客和后台全部会话，重新设置密码后才能登录后台。
>
> 访问权限：登录用户，用原账号密码或已绑定平台重新登录确认身份

#### 2.6.2 请求参数

无

请求参数样例：

```http
DELETE /api/me/password
Authorization: Bearer <确认身份后的新博客令牌>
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

**常见错误**　401 需要再次登录确认身份，409 清除后没有可用登录方式。

<a id="oauth"></a>
## 3. GitHub 与 Gitee

同一账号可同时绑定 GitHub 和 Gitee，每个平台最多绑定一个身份。路径中的 `source` 使用 `GITHUB` 或 `GITEE`，获取授权地址时的 `action` 使用 `LOGIN` 或 `BIND`。服务端去除这两个参数的首尾空格后区分大小写匹配，无效值返回 400。已绑定但停用的平台仍显示在本人信息中，可以解绑，不能用于登录或确认身份。

平台须配齐应用 ID、密钥和回跳地址。回跳地址固定为博客基址下的 `/oauth/callback/github` 和 `/oauth/callback/gitee`。授权和回调请求可省略 `Origin`。提供时须与博客基址同源，比较时忽略协议和主机的大小写、基址路径及默认端口。平台回跳地址仍须完整匹配。

[3.1 查询可用平台](#providers) · [3.2 获取授权地址](#authorize) · [3.3 完成授权回调](#callback) · [3.4 解绑平台](#unbind)

<a id="providers"></a>
### 3.1 查询可用平台

#### 3.1.1 基本信息

> 请求路径：/api/auth/oauth/providers
>
> 请求方式：GET
>
> 接口描述：登录页只展示已启用的平台。个人中心与[本人信息](#me)中的 sources 对照显示绑定状态。
>
> 访问权限：公开

#### 3.1.2 请求参数

无

请求参数样例：

```http
GET /api/auth/oauth/providers
```

#### 3.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | string[] | 必须 | 按 GITHUB、GITEE 顺序返回已启用平台，未配置时为 [] |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    "GITHUB",
    "GITEE"
  ]
}
```

**常见错误**　403 当前 IP 已被封禁。

<a id="authorize"></a>
### 3.2 获取授权地址

#### 3.2.1 基本信息

> 请求路径：/api/auth/oauth/{source}/authorize
>
> 请求方式：GET
>
> 接口描述：登录或绑定共用入口。浏览器跳转到返回的授权地址，授权状态默认有效 5 分钟。同一 IP 每 60 秒最多获取 5 次，两个平台和两种用途共用限额。
>
> 访问权限：LOGIN 公开，BIND 需登录并确认身份

普通登录的两次请求均不携带令牌。确认身份时使用已绑定平台的 `LOGIN`，绑定新平台时使用 `BIND`。这两种场景都要在授权和回调时携带同一博客令牌，绑定还要求确认状态在回调时仍有效。

服务端生成一次性 `state`，记录平台、用途、回跳地址和发起会话。前端从返回的授权地址读取 `state`，连同平台标识暂存在当前标签页。回跳时先核对两者并删除暂存值，再从地址栏移除票据并提交回调。核对失败或未发起授权时中止流程。

#### 3.2.2 请求参数

参数格式：路径参数 + 查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| source | string | 必须 | 路径，平台标识，GITHUB 或 GITEE，忽略首尾空格，区分大小写 |
| action | string | 必须 | 查询，LOGIN 登录或确认身份，BIND 绑定本人账号，忽略首尾空格，区分大小写 |

请求参数样例：

```http
GET /api/auth/oauth/GITHUB/authorize?action=LOGIN
```

#### 3.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- authorizeUrl | string | 必须 | 平台授权地址，含一次性 state |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "authorizeUrl": "https://github.com/login/oauth/authorize?client_id=demo&redirect_uri=https%3A%2F%2Fblog.example.com%2Foauth%2Fcallback%2Fgithub&response_type=code&state=abcdef0123456789abcdef0123456789&code_challenge_method=S256&code_challenge=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  }
}
```

绑定时的请求样例

```http
GET /api/auth/oauth/GITEE/authorize?action=BIND
Authorization: Bearer <确认身份后的新博客令牌>
```

**常见错误**　400 平台或用途错误，401 会话失效或绑定前未确认身份，403 来源不符，404 平台未启用，429 获取授权地址过于频繁。

<a id="callback"></a>
### 3.3 完成授权回调

#### 3.3.1 基本信息

> 请求路径：/api/auth/oauth/{source}/callback
>
> 请求方式：POST
>
> 接口描述：Blog 授权完成页将平台返回的 code、state 交给后端。后端核对来源、回跳地址和 state，票据只消费一次。同一 IP 每 60 秒最多提交 5 次，两个平台和两种用途共用限额，独立于获取授权地址的次数。
>
> 访问权限：普通登录公开，确认身份或绑定时使用发起授权的博客会话

登录按平台和稳定用户 ID 匹配。首次登录自动创建普通账号并绑定，沿用[注册](#register)的 USER 规则。绑定到已有账号须从个人中心选择 BIND。第三方账号的本站用户名按注册规则生成，重名时换用唯一名称。仅按平台和稳定 ID 识别身份，不按同名或相同邮箱自动合并。初始密码和邮箱为空，不保存平台令牌。只记录 LOGIN 的认证结果，成功时更新最近登录信息。

#### 3.3.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| source | string | 必须 | 路径，平台标识，GITHUB 或 GITEE，忽略首尾空格，区分大小写 |
| code | string | 必须 | 请求体，平台授权码，1～512 个可见 ASCII 字符，不含空格 |
| state | string | 必须 | 请求体，原样传回的 32 位小写十六进制授权状态 |

请求参数样例：

```http
POST /api/auth/oauth/GITHUB/callback
```

```json
{
  "code": "<oauth-code>",
  "state": "abcdef0123456789abcdef0123456789"
}
```

#### 3.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- action | string | 必须 | 服务端根据 state 确定 LOGIN 或 BIND |
| \|- token | string | 非必须 | 登录时返回博客令牌，绑定时为空 |
| \|- expiresIn | number | 非必须 | 令牌有效秒数，绑定时为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "action": "LOGIN",
    "token": "<token>",
    "expiresIn": 7200
  }
}
```

绑定回调样例

```http
POST /api/auth/oauth/GITEE/callback
Authorization: Bearer <发起绑定时的同一博客令牌>
Content-Type: application/json

{"code":"<oauth-code>","state":"0123456789abcdef0123456789abcdef"}
```

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "action": "BIND",
    "token": null,
    "expiresIn": null
  }
}
```

用途和回跳地址由服务端决定，请求体只提交 `code` 和 `state`。回调被限流时不会消费票据或记录登录日志，等限流窗口结束后重新发起授权。其他回调失败时也需重新获取授权地址。

第三方登录回调已查到绑定，若复核时发现绑定已解除，返回 400，提示“平台绑定已失效”。注册或绑定与后台删除同时进行时，可能留下[失效关联](admin.md#concurrency)。

**常见错误**　400 授权码或状态无效、已使用或平台不匹配，401 会话失效、身份未确认或账号不一致，403 账号停用或来源不符，404 平台未启用，409 重复绑定或普通用户角色不可用，429 提交回调过于频繁，500 平台服务不可用。

<a id="unbind"></a>
### 3.4 解绑平台

#### 3.4.1 基本信息

> 请求路径：/api/me/oauth/{source}
>
> 请求方式：DELETE
>
> 接口描述：解绑本人指定平台，须保留本站密码或另一个可用平台。同一账号的解绑和清除密码请求请依次提交。
>
> 访问权限：登录用户，用原账号密码或已绑定平台重新登录确认身份

#### 3.4.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| source | string | 必须 | 平台标识，GITHUB 或 GITEE，忽略首尾空格，区分大小写 |

请求参数样例：

```http
DELETE /api/me/oauth/GITHUB
Authorization: Bearer <确认身份后的新博客令牌>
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

**常见错误**　401 需要再次登录确认身份，409 解绑后没有可用登录方式。

<a id="articles"></a>
## 4. 文章、归档与导航

仅展示已发布且未回收的文章。公开文章人人可读，登录可见文章需登录，私密文章仅文章作者和同时具备 `admin:access`、`blog:article:details` 的管理员可读。列表、搜索、归档、导航数量、上下篇、相关文章和互动沿用同一范围。分类或标签隐藏后不展示其名称，也不能用其别名筛选。

[4.1 分页查询与搜索文章](#list) · [4.2 阅读文章详情](#read) · [4.3 查询分类导航](#categories) · [4.4 查询标签导航](#tags) · [4.5 按时间归档文章](#archives)

<a id="list"></a>
### 4.1 分页查询与搜索文章

#### 4.1.1 基本信息

> 请求路径：/api/blog/articles
>
> 请求方式：GET
>
> 接口描述：首页和搜索共用列表，支持按标题、分类、标签组合筛选。按置顶、首次发布时间、ID 倒序。
>
> 访问权限：按文章阅读范围

例如搜索“春日”可调用 `GET /api/blog/articles?keyword=%E6%98%A5%E6%97%A5`。标题按关键字原文匹配，百分号、下划线和反斜杠均作为普通字符。列表只含卡片信息，点赞状态按本页批量返回。按单个标签筛选时仍按关联顺序返回全部可见标签。

#### 4.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| keyword | string | 非必须 | 标题关键字，最多 100 个字符 |
| categorySlug | string | 非必须 | 分类别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |
| tagSlug | string | 非必须 | 标签别名，最多 128 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |

请求参数样例：

```http
GET /api/blog/articles?pageNum=1&pageSize=10&categorySlug=notes&tagSlug=walk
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
| \|- \|- id | number | 必须 | 文章 ID |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 唯一网址别名 |
| \|- \|- summary | string | 非必须 | 文章摘要 |
| \|- \|- cover | string | 非必须 | 封面地址 |
| \|- \|- authorId | number | 必须 | 作者 ID |
| \|- \|- authorName | string | 必须 | 作者昵称 |
| \|- \|- authorAvatar | string | 非必须 | 作者头像地址 |
| \|- \|- category | object | 非必须 | 可见分类，未分类或隐藏时为空 |
| \|- \|- \|- id | number | 必须 | 分类 ID |
| \|- \|- \|- name | string | 必须 | 分类名称 |
| \|- \|- \|- slug | string | 必须 | 分类别名 |
| \|- \|- tags | object[] | 必须 | 可见标签，无标签时为 [] |
| \|- \|- \|- id | number | 必须 | 标签 ID |
| \|- \|- \|- name | string | 必须 | 标签名称 |
| \|- \|- \|- slug | string | 必须 | 标签别名 |
| \|- \|- visibility | number | 必须 | 0 公开，1 登录可见，2 仅作者和管理员可见 |
| \|- \|- isTop | number | 必须 | 是否置顶，1 是，0 否 |
| \|- \|- visitCount | number | 必须 | 累计阅读量，非负整数 |
| \|- \|- publishTime | string | 必须 | 首次发布时间 |
| \|- \|- likeCount | number | 必须 | 点赞数 |
| \|- \|- liked | number | 必须 | 1 本人已点赞，0 未点赞或未登录 |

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
        "title": "春日散步",
        "slug": "spring-walk",
        "summary": "周末的河岸。",
        "cover": "https://img.example.com/articles/cover/spring.webp",
        "authorId": 12,
        "authorName": "叶舟",
        "authorAvatar": "https://img.example.com/avatar/ye.webp",
        "category": {
          "id": 5,
          "name": "随笔",
          "slug": "notes"
        },
        "tags": [
          {
            "id": 8,
            "name": "散步",
            "slug": "walk"
          }
        ],
        "visibility": 0,
        "isTop": 0,
        "visitCount": 12,
        "publishTime": "2026-05-18 10:30:00",
        "likeCount": 3,
        "liked": 0
      }
    ]
  }
}
```

**常见错误**　400 分页参数错误。没有匹配项时返回空页。

<a id="read"></a>
### 4.2 阅读文章详情

#### 4.2.1 基本信息

> 请求路径：/api/blog/articles/{slug}
>
> 请求方式：GET
>
> 接口描述：按别名读取过滤后的 HTML、点赞状态、上一篇、下一篇及相关文章。每次成功打开只计一次。
>
> 访问权限：按文章阅读范围

同源详情 GET 可以省略 `Origin`，携带时须与 `DL_BLOG_URL` 同源。正文中已登记的文章插图在读取时生成一小时有效的地址。上下篇按首次发布时间和 ID 定位，置顶不改变顺序。相关文章只通过可见分类或可见标签关联，按首次发布时间、ID 倒序。

服务端在同一事务内更新访客、写入一条 `BLOG` 访问记录并累加阅读量。页面路径为 `/articles/{slug}`。每次打开只请求一次详情，跳过 `POST /api/page-views`，心跳照常发送。刷新或重新打开另计一次。客户端避免预取详情和自动重试，同一页面复用首次响应。服务端按成功请求计数，不按 IP 去重。阅读不改变文章修改时间。

同一 UUID 在查询区间内成功读取同一篇文章两次，[博客统计](./admin.md#stats)增加 2 次 PV，该访客只算 1 个 UV。文章累计阅读量增加 2，[清理访问明细](./admin.md#page-views-clear)后仍保留这两次阅读。

#### 4.2.2 请求参数

参数格式：路径参数 + 请求头

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| slug | string | 必须 | 路径，文章别名，最多 191 个字符，使用小写英文字母和数字，可用单个短横线连接各段 |
| X-Visitor-Key | string | 必须 | 请求头，与在线登记相同的浏览器 UUID，36 位小写标准格式，包含短横线 |
| X-Referrer-Host | string | 非必须 | 请求头，原始来源域名，直接访问省略，仅主机名，最多 253 个字符 |

请求参数样例：

```http
GET /api/blog/articles/spring-walk
Origin: https://blog.example.com
X-Visitor-Key: 4a79c217-462a-43b4-85ef-7eb97e059938
X-Referrer-Host: search.example.com
```

#### 4.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 文章 ID |
| \|- title | string | 必须 | 文章标题 |
| \|- slug | string | 必须 | 唯一网址别名 |
| \|- summary | string | 非必须 | 文章摘要 |
| \|- cover | string | 非必须 | 封面地址 |
| \|- authorId | number | 必须 | 作者 ID |
| \|- authorName | string | 必须 | 作者昵称 |
| \|- authorAvatar | string | 非必须 | 作者头像地址 |
| \|- category | object | 非必须 | 可见分类，未分类或隐藏时为空 |
| \|- \|- id | number | 必须 | 分类 ID |
| \|- \|- name | string | 必须 | 分类名称 |
| \|- \|- slug | string | 必须 | 分类别名 |
| \|- tags | object[] | 必须 | 可见标签，无标签时为 [] |
| \|- \|- id | number | 必须 | 标签 ID |
| \|- \|- name | string | 必须 | 标签名称 |
| \|- \|- slug | string | 必须 | 标签别名 |
| \|- visibility | number | 必须 | 0 公开，1 登录可见，2 仅作者和管理员可见 |
| \|- isTop | number | 必须 | 是否置顶，1 是，0 否 |
| \|- visitCount | number | 必须 | 含本次阅读的累计阅读量，非负整数 |
| \|- publishTime | string | 必须 | 首次发布时间 |
| \|- likeCount | number | 必须 | 点赞数 |
| \|- liked | number | 必须 | 1 本人已点赞，0 未点赞或未登录 |
| \|- articleType | number | 必须 | 1 原创，2 转载，3 翻译 |
| \|- originalAuthor | string | 非必须 | 转载或翻译时填写原作者 |
| \|- sourceUrl | string | 非必须 | 转载或翻译时填写原文链接 |
| \|- allowComment | number | 必须 | 全站和本文均开放时为 1，否则为 0。发言还需登录 |
| \|- contentHtml | string | 必须 | 过滤后的 HTML 正文 |
| \|- previous | object | 非必须 | 上一篇，按发布时间和 ID 取较早一篇，没有时为空 |
| \|- \|- id | number | 必须 | 文章 ID |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 文章别名 |
| \|- next | object | 非必须 | 下一篇，取较晚一篇，没有时为空 |
| \|- \|- id | number | 必须 | 文章 ID |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 文章别名 |
| \|- related | object[] | 必须 | 同分类或同标签的其他可读文章，去重并排除本文 |
| \|- \|- id | number | 必须 | 文章 ID |
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 文章别名 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 101,
    "title": "春日散步",
    "slug": "spring-walk",
    "summary": "周末的河岸。",
    "cover": "https://img.example.com/articles/cover/spring.webp",
    "authorId": 12,
    "authorName": "叶舟",
    "authorAvatar": "https://img.example.com/avatar/ye.webp",
    "category": {
      "id": 5,
      "name": "随笔",
      "slug": "notes"
    },
    "tags": [
      {
        "id": 8,
        "name": "散步",
        "slug": "walk"
      }
    ],
    "visibility": 0,
    "isTop": 0,
    "visitCount": 13,
    "publishTime": "2026-05-18 10:30:00",
    "likeCount": 3,
    "liked": 0,
    "articleType": 1,
    "originalAuthor": null,
    "sourceUrl": null,
    "allowComment": 1,
    "contentHtml": "<h2>河岸</h2><p>沿着小路走到桥下。</p>",
    "previous": {
      "id": 100,
      "title": "桥边的花",
      "slug": "flowers"
    },
    "next": {
      "id": 102,
      "title": "初夏雨后",
      "slug": "summer-rain"
    },
    "related": [
      {
        "id": 100,
        "title": "桥边的花",
        "slug": "flowers"
      }
    ]
  }
}
```

**常见错误**　400 访客标识、来源主机名或别名错误，403 来源不匹配或 IP 已被封禁，404 文章不存在、不可读、已下架或已回收。失败不计数。

<a id="categories"></a>
### 4.3 查询分类导航

#### 4.3.1 基本信息

> 请求路径：/api/blog/categories
>
> 请求方式：GET
>
> 接口描述：仅返回可见的分类，按显示顺序、ID 升序。点击后将 slug 作为 categorySlug 传给文章列表。
>
> 访问权限：按文章阅读范围

#### 4.3.2 请求参数

无

请求参数样例：

```http
GET /api/blog/categories
```

#### 4.3.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 分类列表 |
| \|- id | number | 必须 | 分类 ID |
| \|- name | string | 必须 | 分类名称 |
| \|- slug | string | 必须 | 分类别名 |
| \|- articleCount | number | 必须 | 当前读者可读的关联文章数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 5,
      "name": "随笔",
      "slug": "notes",
      "articleCount": 2
    }
  ]
}
```

**常见错误**　403 当前 IP 已被封禁。

<a id="tags"></a>
### 4.4 查询标签导航

#### 4.4.1 基本信息

> 请求路径：/api/blog/tags
>
> 请求方式：GET
>
> 接口描述：仅返回可见的标签，按显示顺序、ID 升序。点击后将 slug 作为 tagSlug 传给文章列表。
>
> 访问权限：按文章阅读范围

#### 4.4.2 请求参数

无

请求参数样例：

```http
GET /api/blog/tags
```

#### 4.4.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 标签列表 |
| \|- id | number | 必须 | 标签 ID |
| \|- name | string | 必须 | 标签名称 |
| \|- slug | string | 必须 | 标签别名 |
| \|- articleCount | number | 必须 | 当前读者可读的关联文章数 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 8,
      "name": "散步",
      "slug": "walk",
      "articleCount": 1
    }
  ]
}
```

**常见错误**　403 当前 IP 已被封禁。

<a id="archives"></a>
### 4.5 按时间归档文章

#### 4.5.1 基本信息

> 请求路径：/api/blog/archives
>
> 请求方式：GET
>
> 接口描述：按首次发布时间、ID 倒序分页。前端按年月分组，无需加载正文。
>
> 访问权限：按文章阅读范围

#### 4.5.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |
| month | string | 非必须 | 月份，格式 yyyy-MM，省略时查全部 |

请求参数样例：

```http
GET /api/blog/archives?pageNum=1&pageSize=10&month=2026-05
```

#### 4.5.3 响应数据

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
| \|- \|- title | string | 必须 | 文章标题 |
| \|- \|- slug | string | 必须 | 文章别名 |
| \|- \|- publishTime | string | 必须 | 首次发布时间 |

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
        "title": "春日散步",
        "slug": "spring-walk",
        "publishTime": "2026-05-18 10:30:00"
      }
    ]
  }
}
```

**常见错误**　400 月份或分页参数无效。

<a id="discussion"></a>
## 5. 评论、回复与点赞

点赞与取消点赞均不增加访问量或阅读量。评论和点赞都要求文章可读。关闭评论仅停止新评论和新回复，已通过的内容仍可读，点赞不受影响。

[5.1 分页查询文章评论](#comments) · [5.2 发表评论或回复](#comment-add) · [5.3 点赞文章](#like) · [5.4 取消点赞](#unlike)

<a id="comments"></a>
### 5.1 分页查询文章评论

#### 5.1.1 基本信息

> 请求路径：/api/blog/articles/{articleId}/comments
>
> 请求方式：GET
>
> 接口描述：主评论按发表时间、ID 倒序分页。各级回复随本页主评论一次返回，平铺在主评论下，按时间、ID 升序。只含已通过的记录。
>
> 访问权限：按文章阅读范围

`total` 只统计主评论。多层回复通过 `replyId` 标出直接回复对象。没有已通过的回复时，`replies` 返回空数组。查询和发言均不增加文章阅读量或页面访问量。

#### 5.1.2 请求参数

参数格式：路径参数 + 查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| articleId | number | 必须 | 路径，文章 ID |
| pageNum | number | 非必须 | 查询，页码，默认 1 |
| pageSize | number | 非必须 | 查询，每页条数，默认 10，最多 100 |

请求参数样例：

```http
GET /api/blog/articles/101/comments?pageNum=1&pageSize=10
```

#### 5.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 分页结果 |
| \|- total | number | 必须 | 符合条件的总条数 |
| \|- rows | object[] | 必须 | 当前页记录 |
| \|- \|- id | number | 必须 | 主评论 ID |
| \|- \|- userId | number | 必须 | 发言人 ID |
| \|- \|- nickname | string | 必须 | 发言人昵称 |
| \|- \|- avatar | string | 非必须 | 头像地址 |
| \|- \|- content | string | 必须 | 正文 |
| \|- \|- createTime | string | 必须 | 发表时间 |
| \|- \|- replies | object[] | 必须 | 本条主评论下的全部可见回复 |
| \|- \|- \|- id | number | 必须 | 回复 ID |
| \|- \|- \|- rootId | number | 必须 | 主评论 ID |
| \|- \|- \|- replyId | number | 必须 | 直接回复目标 ID |
| \|- \|- \|- userId | number | 必须 | 回复人 ID |
| \|- \|- \|- nickname | string | 必须 | 回复人昵称 |
| \|- \|- \|- avatar | string | 非必须 | 头像地址 |
| \|- \|- \|- content | string | 必须 | 回复内容 |
| \|- \|- \|- createTime | string | 必须 | 回复时间 |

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
        "userId": 18,
        "nickname": "小林",
        "avatar": "https://img.example.com/avatar/lin.webp",
        "content": "桥边的小路有多长？",
        "createTime": "2026-05-19 08:30:00",
        "replies": [
          {
            "id": 302,
            "rootId": 301,
            "replyId": 301,
            "userId": 12,
            "nickname": "叶舟",
            "avatar": "https://img.example.com/avatar/ye.webp",
            "content": "从桥头到河湾约两公里。",
            "createTime": "2026-05-19 09:00:00"
          },
          {
            "id": 304,
            "rootId": 301,
            "replyId": 302,
            "userId": 18,
            "nickname": "小林",
            "avatar": "https://img.example.com/avatar/lin.webp",
            "content": "谢谢，我从桥头出发。",
            "createTime": "2026-05-19 09:10:00"
          }
        ]
      }
    ]
  }
}
```

**常见错误**　404 文章不存在或不可读。

<a id="comment-add"></a>
### 5.2 发表评论或回复

#### 5.2.1 基本信息

> 请求路径：/api/blog/articles/{articleId}/comments
>
> 请求方式：POST
>
> 接口描述：发主评论省略 replyId。回复时只传直接目标，服务端根据目标确定主评论。
>
> 访问权限：已登录且文章可读

详情的 `allowComment` 已合并全站和本文开关，两者都开启才可发言。博客发言默认待审，关闭评论审核后新内容直接通过。作者和管理员使用博客令牌发言也遵循审核开关，只有[后台管理回复](./admin.md#comments-reply)免审。待审内容对发言人也不可见，不能作为回复目标。

提交时目标已不存在，返回 404。若回复与后台删除同时进行，两个请求可能都返回 200，刷新后仍可能看不到该回复。项目接受这种低概率情况，详见[并发操作约定](admin.md#concurrency)。

#### 5.2.2 请求参数

参数格式：路径参数 + application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| articleId | number | 必须 | 路径，文章 ID |
| content | string | 必须 | 请求体，评论或回复正文，最多 2000 个字符 |
| replyId | number | 非必须 | 请求体，同篇文章下已通过的评论或回复 ID |

请求参数样例：

```http
POST /api/blog/articles/101/comments
```

```json
{
  "content": "这条小路适合骑车吗？",
  "replyId": 301
}
```

#### 5.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 新评论或回复 ID |
| \|- status | number | 必须 | 0 待审核，1 已通过 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 303,
    "status": 0
  }
}
```

**常见错误**　403 评论已关闭，404 文章不可读或回复目标无效。

<a id="like"></a>
### 5.3 点赞文章

#### 5.3.1 基本信息

> 请求路径：/api/blog/articles/{articleId}/like
>
> 请求方式：POST
>
> 接口描述：每人每篇只保留一个赞。重复点赞保留原时间，计数不变。
>
> 访问权限：已登录且文章可读

#### 5.3.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| articleId | number | 必须 | 文章 ID |

请求参数样例：

```http
POST /api/blog/articles/101/like
```

#### 5.3.3 响应数据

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

**常见错误**　401 请先登录，404 文章不存在或不可读。

<a id="unlike"></a>
### 5.4 取消点赞

#### 5.4.1 基本信息

> 请求路径：/api/blog/articles/{articleId}/like
>
> 请求方式：DELETE
>
> 接口描述：只移除本人的赞。重复取消仍成功。
>
> 访问权限：已登录且文章可读

#### 5.4.2 请求参数

参数格式：路径参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| articleId | number | 必须 | 文章 ID |

请求参数样例：

```http
DELETE /api/blog/articles/101/like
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

**常见错误**　401 请先登录，404 文章不存在或不可读。

<a id="guestbook"></a>
## 6. 留言板

游客只看审核通过的公开讨论。私密留言及全部回复只对主留言人和同时具备 `admin:access`、`blog:leave-word:details` 的管理员可见。审核通过不改变私密范围。

<a id="messages"></a>
### 6.1 分页查询留言

#### 6.1.1 基本信息

> 请求路径：/api/blog/messages
>
> 请求方式：GET
>
> 接口描述：主留言按时间、ID 倒序分页。回复按时间、ID 升序平铺，每次都先检查主留言的可见范围。
>
> 访问权限：游客可读公开讨论。私密讨论仅主留言人和管理员可读

待审主留言在博客端对留言人本人也不可见。`total` 只统计当前读者可见且已通过的主留言。关闭留言入口不影响阅读。

#### 6.1.2 请求参数

参数格式：查询参数

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| pageNum | number | 非必须 | 页码，默认 1 |
| pageSize | number | 非必须 | 每页条数，默认 10，最多 100 |

请求参数样例：

```http
GET /api/blog/messages?pageNum=1&pageSize=10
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
| \|- \|- id | number | 必须 | 主留言 ID |
| \|- \|- userId | number | 必须 | 发言人 ID |
| \|- \|- nickname | string | 必须 | 发言人昵称 |
| \|- \|- avatar | string | 非必须 | 头像地址 |
| \|- \|- content | string | 必须 | 留言正文 |
| \|- \|- isPrivate | number | 必须 | 是否私密，1 是，0 否 |
| \|- \|- createTime | string | 必须 | 发表时间 |
| \|- \|- replies | object[] | 必须 | 管理员回复，继承主留言的可见范围 |
| \|- \|- \|- id | number | 必须 | 回复 ID |
| \|- \|- \|- rootId | number | 必须 | 主留言 ID |
| \|- \|- \|- replyId | number | 必须 | 直接回复目标 ID |
| \|- \|- \|- userId | number | 必须 | 管理员 ID |
| \|- \|- \|- nickname | string | 必须 | 管理员昵称 |
| \|- \|- \|- avatar | string | 非必须 | 头像地址 |
| \|- \|- \|- content | string | 必须 | 回复正文 |
| \|- \|- \|- createTime | string | 必须 | 回复时间 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "total": 1,
    "rows": [
      {
        "id": 401,
        "userId": 18,
        "nickname": "小林",
        "avatar": "https://img.example.com/avatar/lin.webp",
        "content": "希望增加一篇夜景拍摄笔记。",
        "isPrivate": 0,
        "createTime": "2026-05-19 08:30:00",
        "replies": [
          {
            "id": 402,
            "rootId": 401,
            "replyId": 401,
            "userId": 1,
            "nickname": "青叶",
            "avatar": "https://img.example.com/avatar/green.webp",
            "content": "下周六更新。",
            "createTime": "2026-05-19 09:00:00"
          }
        ]
      }
    ]
  }
}
```

**常见错误**　400 分页参数无效。

<a id="message-add"></a>
### 6.2 发表主留言

#### 6.2.1 基本信息

> 请求路径：/api/blog/messages
>
> 请求方式：POST
>
> 接口描述：留言开放时可发主留言。默认待审，关闭留言审核后新留言直接通过。
>
> 访问权限：登录用户

博客端只接收主留言正文和私密标记，留言人取自博客会话。审核开关只影响新主留言。只有[管理员](./admin.md#messages-reply)能回复，回复免审。关闭留言后，管理员也不能新增回复。

#### 6.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| content | string | 必须 | 留言正文，最多 2000 个字符 |
| isPrivate | number | 必须 | 是否私密，1 是，0 否 |

请求参数样例：

```http
POST /api/blog/messages
```

```json
{
  "content": "请问可以转载这篇文章吗？",
  "isPrivate": 1
}
```

#### 6.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 必须 | 返回数据 |
| \|- id | number | 必须 | 新留言 ID |
| \|- status | number | 必须 | 0 待审核，1 已通过 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "id": 403,
    "status": 0
  }
}
```

**常见错误**　401 请先登录，403 留言已关闭。

<a id="links"></a>
## 7. 友情链接

友链按分组展示。申请时要求当前账号已验证邮箱。后台审核时读取账号当前已验证的邮箱，前台不展示申请人 ID 和联系邮箱。外部 Logo 直接使用原地址，站内图片返回临时访问地址，文件已删除时为 `null`。

<a id="links-list"></a>
### 7.1 按分组查询友链

#### 7.1.1 基本信息

> 请求路径：/api/blog/links
>
> 请求方式：GET
>
> 接口描述：只展示已通过且可见的友链，隐藏空组。分组和组内各按显示顺序、ID 升序，未分组排在最后。
>
> 访问权限：公开

#### 7.1.2 请求参数

无

请求参数样例：

```http
GET /api/blog/links
```

#### 7.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 有可见友链的分组 |
| \|- groupId | number | 非必须 | 分组 ID，未分组为空 |
| \|- groupName | string | 必须 | 分组名称，无分组显示“未分组” |
| \|- links | object[] | 必须 | 本组可见友链 |
| \|- \|- id | number | 必须 | 友链 ID |
| \|- \|- name | string | 必须 | 网站名称 |
| \|- \|- url | string | 必须 | 网站 HTTP(S) 地址 |
| \|- \|- description | string | 非必须 | 网站简介 |
| \|- \|- logo | string | 非必须 | Logo 地址 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "groupId": 9,
      "groupName": "摄影",
      "links": [
        {
          "id": 501,
          "name": "山间小站",
          "url": "https://hill.example.com",
          "description": "徒步与摄影",
          "logo": "https://hill.example.com/logo.png"
        }
      ]
    },
    {
      "groupId": null,
      "groupName": "未分组",
      "links": [
        {
          "id": 504,
          "name": "河畔",
          "url": "https://river.example.com",
          "description": null,
          "logo": null
        }
      ]
    }
  ]
}
```

**常见错误**　403 当前 IP 已被封禁。

<a id="link-apply"></a>
### 7.2 申请友链

#### 7.2.1 基本信息

> 请求路径：/api/blog/links
>
> 请求方式：POST
>
> 接口描述：申请默认待审、未分组、显示，排序为 0。同一 IP 每 60 秒最多请求 10 次。
>
> 访问权限：已登录且邮箱已验证，友链申请已开放

限流从该 IP 首次请求开始计时，按请求次数计数。同一 IP 的账号共用额度，删除申请不重置计数，窗口到期后恢复。申请人由登录会话确定，分组、排序、显隐和审核由后台管理。

#### 7.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| name | string | 必须 | 网站名称，最多 100 个字符 |
| url | string | 必须 | 网站 HTTP(S) 地址，最多 2048 个字符 |
| description | string | 非必须 | 网站简介，最多 500 个字符 |
| logo | string | 非必须 | Logo 地址，仅允许 HTTP(S)，最多 2048 个字符 |

请求参数样例：

```http
POST /api/blog/links
```

```json
{
  "name": "山间小站",
  "url": "https://hill.example.com",
  "description": "徒步与摄影",
  "logo": "https://hill.example.com/logo.png"
}
```

#### 7.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 申请 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 501
}
```

**常见错误**　400 网站资料或 Logo 地址无效，401 请先登录，403 申请已关闭，409 请先验证邮箱，429 请求过于频繁。

<a id="subscription"></a>
## 8. 邮件订阅

每个账号一份订阅，三项偏好独立选择，换绑邮箱不改变偏好。只有账号启用、仍订阅、对应偏好开启且管理员未暂停投递时，才向当前已验证邮箱发信。

新文章、评论回复和留言回复通知均在事务提交后异步投递。每封发信前复核内容可见性和收件资格。评论回复还会检查主评论和直接目标，按收件人的当前权限判断文章是否可读。留言回复按回复 ID 复核主留言、直接目标和回复。私密讨论中，只有主留言人或发信时仍有后台入口和留言详情权限的管理员可以收到通知。

| 通知 | 何时发送 | 收件人 |
| --- | --- | --- |
| 新文章 | 文章首次处于已发布、公开且未回收状态，提交后仍公开 | 最近订阅时间不晚于首次公开时间的用户。编辑、恢复和重发不重复通知 |
| 评论回复 | 回复首次审核通过或免审通过，回复和目标仍可见 | 直接被回复且仍可读文章的人 |
| 留言回复 | 管理员回复成功，讨论仍可见 | 直接被回复且有权查看主留言的人。私密讨论的邮件只提示登录查看，省略原文、回复正文和回复人资料 |

不通知回复者本人。回复待审、在通过前被删除或保存失败时不发送。发送失败不影响已经保存的内容。

[8.1 查询本人订阅](#subscription-view) · [8.2 首次订阅](#subscribe) · [8.3 修改通知偏好](#preferences) · [8.4 退订或恢复订阅](#unsubscribe)

<a id="subscription-view"></a>
### 8.1 查询本人订阅

#### 8.1.1 基本信息

> 请求路径：/api/me/subscription
>
> 请求方式：GET
>
> 接口描述：读取本人偏好、订阅状态和后台暂停状态。尚无记录时 data 为 null。
>
> 访问权限：登录用户

#### 8.1.2 请求参数

无

请求参数样例：

```http
GET /api/me/subscription
```

#### 8.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object | 非必须 | 本人订阅，尚无记录时为 null |
| \|- notifyArticle | number | 必须 | 新文章通知，1 开启，0 关闭 |
| \|- notifyCommentReply | number | 必须 | 评论回复通知，1 开启，0 关闭 |
| \|- notifyGuestbookReply | number | 必须 | 留言回复通知，1 开启，0 关闭 |
| \|- isSubscribed | number | 必须 | 是否已订阅，1 是，0 否 |
| \|- isDisabled | number | 必须 | 管理员是否暂停投递，1 是，0 否 |
| \|- subscribeTime | string | 必须 | 最近订阅时间 |
| \|- unsubscribeTime | string | 非必须 | 最近退订时间，重新订阅后保留 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "notifyArticle": 1,
    "notifyCommentReply": 1,
    "notifyGuestbookReply": 0,
    "isSubscribed": 1,
    "isDisabled": 0,
    "subscribeTime": "2026-05-16 09:00:00",
    "unsubscribeTime": null
  }
}
```

**常见错误**　401 请先登录。

<a id="subscribe"></a>
### 8.2 首次订阅

#### 8.2.1 基本信息

> 请求路径：/api/me/subscription
>
> 请求方式：POST
>
> 接口描述：首次订阅时选择三项偏好，使用当前账号作为订阅标识。
>
> 访问权限：已登录且邮箱已验证

#### 8.2.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| notifyArticle | number | 必须 | 新文章通知，1 开启，0 关闭 |
| notifyCommentReply | number | 必须 | 评论回复通知，1 开启，0 关闭 |
| notifyGuestbookReply | number | 必须 | 留言回复通知，1 开启，0 关闭 |

请求参数样例：

```http
POST /api/me/subscription
```

```json
{
  "notifyArticle": 1,
  "notifyCommentReply": 1,
  "notifyGuestbookReply": 0
}
```

#### 8.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | number | 必须 | 订阅用户 ID |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": 18
}
```

**常见错误**　409 邮箱未验证或已有记录。已退订时使用恢复订阅。

<a id="preferences"></a>
### 8.3 修改通知偏好

#### 8.3.1 基本信息

> 请求路径：/api/me/subscription/preferences
>
> 请求方式：PUT
>
> 接口描述：同时提交三项偏好。全部关闭仍保留订阅，后台暂停期间也可修改。
>
> 访问权限：本人已订阅

#### 8.3.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| notifyArticle | number | 必须 | 新文章通知，1 开启，0 关闭 |
| notifyCommentReply | number | 必须 | 评论回复通知，1 开启，0 关闭 |
| notifyGuestbookReply | number | 必须 | 留言回复通知，1 开启，0 关闭 |

请求参数样例：

```http
PUT /api/me/subscription/preferences
```

```json
{
  "notifyArticle": 1,
  "notifyCommentReply": 1,
  "notifyGuestbookReply": 1
}
```

#### 8.3.3 响应数据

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

**常见错误**　409 当前未订阅。

<a id="unsubscribe"></a>
### 8.4 退订或恢复订阅

#### 8.4.1 基本信息

> 请求路径：/api/me/subscription/status
>
> 请求方式：PUT
>
> 接口描述：退订保留偏好。恢复订阅时更新订阅时间，保留上次退订时间和后台暂停状态。重复提交相同状态不改写时间。
>
> 访问权限：登录用户

从退订状态恢复需要当前已验证邮箱。已退订时仍可查询，恢复后才能修改偏好。

#### 8.4.2 请求参数

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| isSubscribed | number | 必须 | 0 退订，1 恢复订阅 |

请求参数样例：

```http
PUT /api/me/subscription/status
```

```json
{
  "isSubscribed": 0
}
```

#### 8.4.3 响应数据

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

**常见错误**　404 尚未创建订阅，409 恢复时邮箱未验证或订阅状态已被其他请求修改。
