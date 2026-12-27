# 账号与登录 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

规划 16 个 HTTP 操作。A01、A02 已接入获取验证码、发码、登录、退出及读取当前账号，验收见 `controller/auth/AuthApiTest`。

[注册、验证与登录](#authcontroller) · [授权回调与一次性票据](#oauthcontroller) · [本人资料、凭据和平台绑定](#mecontroller)

现行后台入口统一匹配 `/admin/**`，再检查操作权限。`GET /me` 由登录注解保护，三端均可恢复本端身份。`POST /auth/logout` 要求会话有效并核对预期账号。旧的系统管理前缀和嵌套的 `auth` 路径均无业务映射，回归测试要求返回 404。

后台登录和 `GET /me` 由 `AccountServiceImpl` 调用 [IMenuService.grantedTree](system.md#adminmenucontroller)，每次按有效权限和角色菜单关系组树。`SaTokenAuthorization` 通过 `SaTokenGrantCache` 在请求内按账号复用 MySQL 授权，Redis 保留会话。[撤销会话](system.md#adminusercontroller)和[清理操作日志](system.md#adminlogcontroller)在写入前等授权锁并重新核权。博客仍返回空数组。

## 登录和注册的分工

```mermaid
sequenceDiagram
    participant C as AuthController
    participant A as IAuthService
    participant V as ICaptchaService
    participant U as UserMapper
    participant R as IRoleService
    participant M as RoleMapper
    participant S as ISessionService
    participant P as IAccountService
    C->>A: register 或 login
    A->>V: 按用途验证一次性验证码
    alt 博客注册（规划）
        A->>R: 事务内调用 selectRegistrationRoleForUpdate
        opt 已配置 REGISTRATION_ROLE_CODE
            R->>M: 经 AdminGuard 锁定恢复权限，重验指定角色和全部关联
        end
        R-->>A: 返回候选角色 ID 或空值
        alt 未配置或候选无效
            A-->>C: 回滚，409 REGISTRATION_CLOSED
        else 候选有效
            A->>U: 同一事务创建账号和角色关系
            U-->>A: 账号及角色保存成功
            A-->>C: UserVO，201
        end
    else 登录
        A->>U: 查询凭据、账号状态和身份
        A->>S: 核对入口，签发对应会话
        S->>P: 读取资料、复用请求授权并查菜单
        P-->>S: AccountVO
        S-->>A: SessionVO
        A-->>C: Web 写 Cookie，移动端返回令牌
    end
```

```mermaid
flowchart LR
    A["OAuthController.authorize"] --> B["IOAuthService<br/>state 和发起站点"]
    B --> C["integration.oauth.OAuthClient"]
    C --> D["OAuthController.callback"]
    D --> E{"原操作"}
    E -->|LOGIN| F["解析已有账号"]
    E -->|BIND| G["核对原会话并保存绑定"]
    F --> H["一次性 ticket"]
    G --> H
    H --> I["exchange"]
    I --> J["SessionVO 或 BindingVO"]
```

- `SiteOriginResolver` 识别网页来源，`SessionCredentials` 解析凭据并核验终端。`SessionInterceptor` 绑定请求会话，写入前核对 `X-Expected-User-Id`。取图、发码和登录跳过旧会话，邮件码经 `lua/consume-code.lua` 原子消费。`IAuthService` 验证登录条件，`ISessionService` 创建和撤销会话。`IAccountService` 读取资料与权限，不反调登录。账户设置页单独读绑定。
- 登录和后台新增共用 `PasswordHasher` 的码点数及 UTF-8 字节限制。后台发码由 [AdminUserController.emailCode](system.md#adminusercontroller) 调用 `IAccountService.adminEmailCode`，用途固定为 `ADMIN_CHANGE:操作者ID:目标ID`，再按归一化邮箱摘要分键。管理网页和 Android 可互用，与登录、注册及后续本人用途隔离。
- `ICaptchaService` 复用邮箱发送、校验额度及邮件服务。新码仅在邮件受理后保存，5 分钟内由 Lua 原子比对并删除。后台换绑在目标行锁内重验邮箱占用，`AccountServiceImpl.replaceEmail` 同事务更新账号并终止原订阅。本人入口接入时独立核对本人用途，再复用写入逻辑。
- **验证**　注册中断没有孤立账号。两个 Web 站点不能串用会话。换号后写入被拒绝。重复兑换票据失败，解绑或清密后必须保留有效登录方式。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="authcontroller"></a>

### 注册、验证与登录

`com.xuan.controller.auth.AuthController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#login)

服务　`service.auth.ICaptchaService`、`service.auth.IAuthService`、`service.auth.ISessionService`　模型　`vo.auth`、`dto.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/captcha`<br>获取验证码 | `captcha`<br>`type` | `ICaptchaService.captcha`<br>Redis | `CaptchaVO` | 公开，按端隔离 |
| `POST /auth/email-codes`<br>发送邮件码 | `sendCode`<br>`EmailCodeDTO` | `ICaptchaService.sendCode`<br>Redis · MailSender | `Void` | 发码场景与验证码 |
| `POST /auth/register`<br>博客注册 | `register`<br>`RegisterDTO` | `IAuthService.register`<br>User · Role | `UserVO` | 注册规划，默认关闭，按配置重验候选角色 |
| `POST /auth/login`<br>登录 | `login`<br>`LoginDTO` | `IAuthService.login`<br>User · Menu · Redis | `SessionVO` | 后台另查 admin:access |
| `POST /auth/logout`<br>退出当前设备 | `logout`<br>— | `ISessionService.logout`<br>Redis | `Void` | 当前设备会话 |

<a id="oauthcontroller"></a>

### 授权回调与一次性票据

`com.xuan.controller.auth.OAuthController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#oauth)

服务　`service.auth.IOAuthService`　模型　`vo.auth`、`dto.auth`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/oauth/providers`<br>可用平台 | `providers`<br>— | `IOAuthService.providers`<br>配置 | `ProviderVO[]` | 仅已启用平台 |
| `POST /auth/oauth/{source}/authorize`<br>开始登录或绑定 | `authorize`<br>`OAuthAuthorizeDTO` | `IOAuthService.authorize`<br>Redis | `OAuthAuthorizeVO` | 绑定须近期认证 |
| `GET /auth/oauth/{source}/callback`<br>平台回调 | `callback`<br>`OAuthCallbackDTO` | `IOAuthService.callback`<br>OAuth · User · Redis | `303 跳转` | 核对 state、浏览器及发起站点 |
| `POST /auth/oauth/exchange`<br>兑换一次性票据 | `exchange`<br>`TicketDTO` | `IOAuthService.exchange`<br>User · Menu · Redis | `OAuthExchangeVO` | 单次兑换，绑定核对原会话 |

<a id="mecontroller"></a>

### 本人资料、凭据和平台绑定

`com.xuan.controller.me.MeController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#oauth)

服务　`service.auth.IOAuthService`、`service.auth.IAccountService`　模型　`vo.auth`、`dto.auth`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/oauth-bindings`<br>查看本人绑定 | `bindings`<br>— | `IOAuthService.bindings`<br>OAuth | `BindingVO[]` | 当前账号 |
| `DELETE /me/oauth-bindings/{source}`<br>解除本人绑定 | `unbind`<br>`source` | `IOAuthService.unbind`<br>OAuth · User · Redis | `Void` | 近期认证，保留登录方式 |
| `GET /me`<br>恢复当前身份与授权 | `current`<br>— | `IAccountService.current`<br>User · Menu · Redis | `AccountVO` | 当前账号和授权 |
| `PATCH /me`<br>更新资料 | `update`<br>`ProfilePatchDTO` | `IAccountService.update`<br>User · Subscription · FileReference | `UserVO` | 本人，换邮箱须验证码 |
| `POST /me/email-change-code`<br>验证新邮箱 | `emailCode`<br>`EmailDTO` | `IAccountService.emailCode`<br>User · Redis | `Void` | 本人，按操作者和目标隔离 |
| `PUT /me/password`<br>设置或修改密码 | `setPassword`<br>`PasswordSetDTO` | `IAccountService.setPassword`<br>User · Redis | `Void` | 近期认证，更改后撤销会话 |
| `DELETE /me/password`<br>清除密码 | `clearPassword`<br>`PasswordClearDTO` | `IAccountService.clearPassword`<br>User · OAuth · Redis | `Void` | 近期认证，保留登录方式 |
