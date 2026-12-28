# 账号与登录

[总览](API.md) · [数据库角色](#roles) · [登录](#login) · [第三方账号](#oauth) · [个人资料](#profile) · [用户与授权](API_SYSTEM.md)

**已接入**　A01 获取验证码、发送邮件码，A02 登录、恢复当前身份与授权、退出当前设备。H01～H04 已接入资料、换绑、密码和第三方账号，共计 15 / 16 个操作。注册仅支持申请邮件码，尚未开放创建账号。见 [SMTP 与接入配置](../../README.md#smtp-配置)。

<a id="roles"></a>

## 数据库角色与授权

[角色管理](API_SYSTEM.md#roles)对所有合法角色码采用相同规则。账号经 `sys_user_role` 关联角色，角色分别经 `sys_role_permission`、`sys_role_menu` 关联权限和菜单。无继承、名称特权或固定主键。含 `*` 的角色码或权限码不生效。初始角色可以替换或删除，重建同名角色需重新授权。

登录、`GET /me` 和操作鉴权按请求读取 MySQL 启用关系。若撤掉某角色的 `blog:article:publish`，同账号其他角色仍可显式授予发布权。管理接口改变有效授权后相关账号须重新登录。直接改库不会主动注销，下一请求按已提交数据判断。

**注册规划**　尚未开放注册接口。`REGISTRATION_ROLE_CODE` 留空时不选角色。显式配置角色码后，在创建账号的同一事务中按配置查询候选角色及关联。只接受启用、`SELF`、无菜单且所有关联权限均在[七项前台权限清单](../architecture/storage.md#authorization-policy)内的角色。停用的权限也要检查，禁止悬空关联、通配符和后台权限。

候选缺失、停用或不安全时不回退到任何种子角色。计划接入时应回滚并返回 `409 REGISTRATION_CLOSED`。更换配置仅影响后续注册，修改原角色授权仍会影响已有账号。

<a id="login"></a>

## 注册和登录

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 获取验证码 | `GET /auth/captcha` | `type=image` 或 `math` | `captchaId, expiresIn` 和 `imageBase64` 或 `question` |
| 发送邮件码 | `POST /auth/email-codes` | `email, purpose` | `null` |
| 博客注册 | `POST /auth/register` | `username, password, nickname, email, emailCode` | 201 · `User` |
| 登录 | `POST /auth/login` | `username, password` 或 `email, emailCode` | `Session` |
| 退出当前设备 | `POST /auth/logout` | — | `null` |

1. 发邮件、注册、登录各使用新图形码，头部传 `X-Captcha-Id` 和 `X-Captcha-Code`。图形码为六位数字，数学题用于前台发言。两者均有效 120 秒，校验一次失效。
2. 注册发码用 `purpose=REGISTER`，邮箱登录用 `LOGIN`。六位数字邮件码按邮箱区分注册、博客登录和后台登录用途，管理 Web 与手机共用后台邮件码用途，5 分钟内一次有效。邮箱最多 254 字符，去首尾空白后忽略大小写。注册不接受角色和状态，成功后返回用户资料，需另行登录。
3. 用户名 3～64 位英文字母、数字或下划线，忽略大小写。密码 8～64 字符且 UTF-8 最多 72 字节，保留首尾空白。密码或登录邮件码不匹配统一返回 `401 AUTH_FAILED`。图形码、数学题或注册邮件码错误返回 400。邮件服务暂时无法受理发码请求时返回 503。

`Session` 含 `expiresIn`（秒）和 `account`，仅 Android 另含 `token`。登录后直接据此显示入口。`Account` 含 `user, roleCodes, permissionCodes, dataScopes, menus`。`dataScopes` 以权限码为键，值为 `ALL` 或 `SELF`。后台返回已授权的菜单树，博客的 `menus` 为空数组。

`User` 含 `userId, username, nickname, email, avatar, intro, status, hasPassword, lastLoginTime, createTime, updateTime`。邮箱、头像、简介和上次登录时间可空。公开署名 `PublicUser` 只含 `userId, nickname, avatar`。

### 客户端与会话

除第三方跨站回调外，网页以 `BLOG_BASE_URL` 和 `ADMIN_BASE_URL` 的来源区分。写请求核对 `Origin`，GET 缺少 `Origin` 时核对 `Referer`。各端按下表提供凭据，不能直接把令牌填入 `Authorization`。

| 入口 | 凭据 | 有效期 |
| --- | --- | --- |
| 博客 Web | 本站 `__Host-dl-blog-session` Cookie | 3 天 |
| 管理 Web | 管理站 `__Host-dl-admin-session` Cookie | 7 天 |
| Android 管理端 | 管理站 `Authorization: Bearer <token>` | 7 天 |

- Web 按接入站点区分会话。Cookie 设置 `Secure, HttpOnly, SameSite=Strict, Path=/`，写入核对来源，网页令牌不进 JSON。两个后台入口均须有 `admin:access`。博客会话不得访问后台。
- Android 在取图、发码和登录时用 `X-Client: android` 选择移动流程，该标记不授予权限。登录后只传移动令牌，不与网页凭据混用，不能用后台令牌代替博客读者身份。本人操作、后台管理走已授权的共享接口。[移动提醒和待审](API_STATS.md#dashboard)共用后台摘要和队列。移动审核与后台回复留言还要核验对应查询权，详见[审核规则](API_ADMIN.md#review)。
- [网页未知路由上报](API_STATS.md#views)只核对博客或管理网页来源，不使用会话，不接受移动凭据。使用现有会话的写请求带 `X-Expected-User-Id`，缺失返回 400，与有效会话不符返回 `409 SESSION_ACCOUNT_CHANGED`。换号后刷新身份，不自动重放写请求。登录、注册及公开邮件票据不需要此头。读取博客评论、留言或提交博客访问采集与在线票据时，可带此头使用当前身份，未带按匿名处理。`POST /auth/logout` 只撤当前会话。[后台设备管理](API_SYSTEM.md#users)可撤销指定手机会话或同一账号全部终端，失效凭据再次访问 `/me` 返回 401。改密、解绑、停用和授权变更使受影响的会话失效。含身份的响应禁止共享缓存。

<a id="oauth"></a>

## 第三方登录与绑定

`source` 使用可用平台返回的 `GITHUB, GITEE, QQ`。Android 可查看和解除绑定，新增绑定走网页。平台列表、发起授权和兑换只接受博客与管理网页来源，不接收 Bearer 或移动标记。未配置时列表为 `[]`。见[启用配置](../../README.md#个人中心与网页授权)。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 可用平台 | `GET /auth/oauth/providers` | — | `{source,displayName}[]` |
| 开始登录或绑定 | `POST /auth/oauth/{source}/authorize` | `operation` 为 `LOGIN` 或 `BIND` | `authorizationUrl, expiresIn` |
| 平台回调 | `GET /auth/oauth/{source}/callback` | `state` 及 `code` 或 `error`，可带 `iss, error_description` | 303 至固定完成页 |
| 兑换一次性票据 | `POST /auth/oauth/exchange` | `ticket` | `operation` 和 `session` 或 `binding` |
| 查看本人绑定 | `GET /me/oauth-bindings` | — | `{source,createTime}[]` |
| 解除本人绑定 | `DELETE /me/oauth-bindings/{source}` | — | `null` |

- `LOGIN` 发起与兑换无需预期账号头。两次请求须保持本站会话 Cookie 一致，匿名发起后若已换号，返回 `409 SESSION_ACCOUNT_CHANGED`。`BIND` 两次均传 `X-Expected-User-Id`，两次都要在原会话的认证窗口内。回调无需此头，也不依赖 Strict 会话。
- 授权状态 `state` 有效 5 分钟，绑定发起站点、浏览器、平台和操作。仅 GitHub 回调可带 `iss`，值为 `https://github.com/login/oauth`。共用回调地址时按已验证的发起站点返回。独立短期 Cookie `__Host-dl-oauth-browser` 使用 Secure、HttpOnly、SameSite=Lax、Path=/，只能证明浏览器连续性。回调要求唯一的 state 以及 code、error 二选一，error_description 仅随错误传入。非法参数、未启用平台、无效状态或票据返回 400。
- 回调验证后跳转固定的 `/oauth/complete`。成功从地址片段取 `#ticket=…&operation=…`，60 秒内只可兑换一次。失败读 `#error=…`。取消为 `OAUTH_DENIED`，未绑定为 `OAUTH_NOT_BOUND`，不会自动注册。平台请求失败或其他平台错误为 `OAUTH_FAILED`。
- 发起绑定和兑换时核对原账号与会话。每个账号同一平台限绑一个身份，重复绑定同一身份返回原记录，冲突在兑换时返回 `409 OAUTH_BIND_CONFLICT`。登录票据引用的绑定已失效时返回 `409 OAUTH_NOT_BOUND`。绑定成功不切换账号，结果不明时查本人绑定列表。停用平台仍可查、可解绑。解除不存在的绑定返回 404。

<a id="profile"></a>

## 本人资料和密码

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 恢复当前身份与授权 | `GET /me` | — | `Account` |
| 更新资料 | `PATCH /me` | `nickname?, avatar?, intro?, email?, emailCode?` | `User` |
| 验证新邮箱 | `POST /me/email-change-code` | `email` | `null` |
| 设置或修改密码 | `PUT /me/password` | `currentPassword?, newPassword` | `null` |
| 清除密码 | `DELETE /me/password` | JSON 请求体 `currentPassword` | `null` |

仅操作当前账号，管理网页与 Android 还需 `admin:access`。所有本人写操作须带 `X-Expected-User-Id`，换绑发码也一样。只提交本次修改的字段，拒绝用户名、角色、状态及其他额外字段。[后台账号管理](API_SYSTEM.md#users)独立校验目标及权限。后台与本人换绑、注册和各端登录的验证码按用途隔离。

昵称去首尾空白后 1～64 字，简介最多 500 字。头像遵守[展示图与外链规则](API_MEDIA.md#files)。头像和简介传 `null` 或空白清空。已有邮箱不能用 `null` 或空串解绑。只改大小写视为未变。首次补绑及实际换绑均须验证新地址。申请原地址、单独提交验证码返回 400，占用返回 `409 UNIQUE_CONFLICT`。邮箱去首尾空白并转小写。三端共用本人码，六位数字字符串 5 分钟内一次有效，发送失败保留旧码。换绑验证码绑定操作者、目标账号和邮箱，缺失或无效返回 `400 EMAIL_CODE_INVALID`。换绑成功同时终止旧地址的[订阅](API_BLOG.md#subscription)。账号资料与[站长名片](API_SITE.md#site)独立。

绑定、解绑及密码操作要求最近 5 分钟内完成认证，超时返回 `403 REAUTH_REQUIRED`。已有密码时改密或清除须验证原密码。未设密码时清除返回 `409 PASSWORD_NOT_SET`。首次设密需近期平台登录，省略 `currentPassword`，传 `null` 也会被拒绝。密码保留首尾空白，长度与登录一致。原密码不匹配返回 `401 AUTH_FAILED`。近期认证以本次令牌签发时间计算，其他终端登录不续期。首次设密、改密、清密及解绑均在提交后注销本人全部终端。改资料、换绑邮箱和新增绑定保留当前会话。解绑或清密后须保留密码或可用的平台绑定，否则返回 `409 LAST_LOGIN_METHOD`。
