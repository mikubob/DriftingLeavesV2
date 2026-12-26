# 账号与登录

[总览](API.md) · [内置角色](#roles) · [登录](#login) · [第三方账号](#oauth) · [个人资料](#profile) · [用户与授权](API_SYSTEM.md)

**已接入**　A01 获取验证码、发送邮件码，A02 登录、恢复当前身份与授权、退出当前设备。注册仅支持申请邮件码，尚未开放创建账号。见 [SMTP 与接入配置](../../../../../README.md#smtp-配置)。

<a id="roles"></a>

## 三个内置角色由数据库配置

以下是[建表脚本](../sql/drifting_leaves_v2.sql)中的初始授权。三种角色作为 `sys_role` 的预置数据管理，可以调整名称、说明、状态、数据范围、权限和菜单。角色码固定，内置记录不可删除。修改 `admin` 受[最后管理员保护](API_SYSTEM.md#roles)限制。支持自定义角色和一人多角色。

| 角色码 | 初始范围 | 初始用途 |
| --- | --- | --- |
| `member` 普通用户 | `SELF` | 点赞、评论、留言、回复、删除本人发言、邮件订阅和退订。无后台菜单 |
| `author` 作者 | `SELF` | 另授后台入口、本人文章的创作与发布、下架、回收和恢复、分类与标签查询、本人文件管理 |
| `admin` 管理员 | `ALL` | 初始化时显式授予已有权限和菜单。后来新增的权限仍须单独授予 |

- 注册按 `role_code=member` 查启用记录并写入 `sys_user_role`。角色已停用时返回 `409 REGISTRATION_CLOSED`，角色记录缺失属于配置错误，返回 500。两种情况均回滚注册。不按固定数字 ID 分配角色。
- 用户经 `sys_user_role` 关联角色，角色经 `sys_role_permission` 关联 `sys_permission`，经 `sys_role_menu` 关联 `sys_menu`。普通用户和作者的相同能力分别授权，角色间无隐式继承。
- 运行时读取启用的关联数据，按[权限及数据范围](API_SYSTEM.md#roles)判定。管理员也没有绕过权限检查的特例。前端使用当前账号的菜单与权限，不维护第二套角色对照表。

**调整示例**　要让作者只能保存草稿，可在角色授权中撤掉 `blog:article:publish`，保留 `create` 和 `update`。这会同时限制编辑已发布文章。若用户还有其他角色授予发布权，按合并结果执行。正常授权变更通过管理接口写库并刷新授权。直接改 SQL 不触发应用通知，旧授权缓存可能在失效前继续生效。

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

网页以 `BLOG_BASE_URL` 和 `ADMIN_BASE_URL` 的来源区分。写请求核对 `Origin`，GET 缺少 `Origin` 时核对 `Referer`。已有分类和标签接口也使用下表凭据，裸 `Authorization` 不再有效。

| 入口 | 凭据 | 有效期 |
| --- | --- | --- |
| 博客 Web | 本站 `__Host-dl-blog-session` Cookie | 3 天 |
| 管理 Web | 管理站 `__Host-dl-admin-session` Cookie | 7 天 |
| Android 管理端 | 管理站 `Authorization: Bearer <token>` | 7 天 |

- Web 按接入站点区分会话。Cookie 设置 `Secure, HttpOnly, SameSite=Strict, Path=/`，写入核对来源，网页令牌不进 JSON。两个后台入口均须有 `admin:access`。博客会话不得访问后台。
- Android 在取图、发码和登录时用 `X-Client: android` 选择移动流程，该标记不授予权限。登录后只传移动令牌，不与网页凭据混用，不能用后台令牌代替博客读者身份。本人操作、后台管理走已授权的共享接口。[移动提醒和待审](API_STATS.md#dashboard)只取必要字段。
- 使用现有会话的写请求带 `X-Expected-User-Id`，缺失返回 400，与有效会话不符返回 `409 SESSION_ACCOUNT_CHANGED`。换号后刷新身份，不自动重放写请求。登录、注册及公开邮件票据不需要此头。读取博客评论、留言或提交博客访问采集与在线票据时，可带此头使用当前身份，未带按匿名处理。退出只撤当前会话。改密、解绑、停用和授权变更使受影响的会话失效。含身份的响应禁止共享缓存。

<a id="oauth"></a>

## 第三方登录与绑定

`source` 使用可用平台返回的 `GITHUB, GITEE, QQ`。Android 可查看和解除绑定，新增绑定走网页。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 可用平台 | `GET /auth/oauth/providers` | — | `{source,displayName}[]` |
| 开始登录或绑定 | `POST /auth/oauth/{source}/authorize` | `operation` 为 `LOGIN` 或 `BIND` | `authorizationUrl, expiresIn` |
| 平台回调 | `GET /auth/oauth/{source}/callback` | `state` 及 `code` 或 `error`，可带 `iss, error_description` | 303 至固定完成页 |
| 兑换一次性票据 | `POST /auth/oauth/exchange` | `ticket` | `operation` 和 `session` 或 `binding` |
| 查看本人绑定 | `GET /me/oauth-bindings` | — | `{source,createTime}[]` |
| 解除本人绑定 | `DELETE /me/oauth-bindings/{source}` | — | `null` |

- 授权状态 `state` 有效 5 分钟，绑定发起站点、浏览器、平台和操作。仅 GitHub 回调可带 `iss`，值为 `https://github.com/login/oauth`。共用回调地址时按已验证的发起站点返回。
- 回调验证后跳转固定的 `/oauth/complete`。成功从地址片段取 `#ticket=…&operation=…`，60 秒内只可兑换一次。失败读 `#error=…`。取消为 `OAUTH_DENIED`，未绑定为 `OAUTH_NOT_BOUND`，不会自动注册。
- 发起绑定和兑换时核对原账号与会话。每个账号同一平台限绑一个身份，重复绑定同一身份返回原记录，冲突为 `OAUTH_BIND_CONFLICT`。绑定成功不切换账号，结果不明时查本人绑定列表。

<a id="profile"></a>

## 本人资料和密码

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 恢复当前身份与授权 | `GET /me` | — | `Account` |
| 更新资料 | `PATCH /me` | `nickname?, avatar?, intro?, email?, emailCode?` | `User` |
| 验证新邮箱 | `POST /me/email-change-code` | `email` | `null` |
| 设置或修改密码 | `PUT /me/password` | `currentPassword?, newPassword` | `null` |
| 清除密码 | `DELETE /me/password` | JSON 请求体 `currentPassword` | `null` |

昵称 1～64 字，简介最多 500 字。头像和简介可清空。已有邮箱不能用 `null` 或空串解绑。只改大小写视为未变。实际换绑须验证新地址，验证码绑定操作者、目标账号和邮箱，缺失或无效返回 `400 EMAIL_CODE_INVALID`。换绑成功同时终止旧地址的[订阅](API_BLOG.md#subscription)。账号资料与[站长名片](API_SITE.md#site)独立。

绑定、解绑及密码操作要求最近 5 分钟内完成认证，超时返回 `403 REAUTH_REQUIRED`。已有密码时改密或清除须验证原密码。未设密码时清除返回 `409 PASSWORD_NOT_SET`。首次设密需近期平台登录，省略 `currentPassword`，传 `null` 也会被拒绝。解绑或清密后须保留密码或可用的平台绑定，否则返回 `409 LAST_LOGIN_METHOD`。
