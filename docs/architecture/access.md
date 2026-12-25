# 账号与登录 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

16 个 HTTP 操作。

[注册、验证与登录](#authcontroller) · [授权回调与一次性票据](#oauthcontroller) · [本人资料、凭据和平台绑定](#mecontroller)

## 登录和注册的分工

```mermaid
sequenceDiagram
    participant C as AuthController
    participant A as AuthService
    participant V as CaptchaService
    participant U as UserMapper
    participant R as RoleMapper
    participant S as SessionService
    participant P as AccountService
    C->>A: register 或 login
    A->>V: 按用途验证一次性验证码
    alt 博客注册
        A->>R: 按 member 查启用角色
        A->>U: 同一事务创建账号和角色关系
        U-->>A: 账号及角色保存成功
        A-->>C: UserVO，201
    else 登录
        A->>U: 查询凭据、账号状态和身份
        A->>S: 核对入口，签发对应会话
        S->>P: 读取账号、有效权限和菜单
        P-->>S: AccountVO
        S-->>A: SessionVO
        A-->>C: Web 写 Cookie，移动端返回令牌
    end
```

```mermaid
flowchart LR
    A["OAuthController.authorize"] --> B["OAuthService<br/>state 和发起站点"]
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

- `SessionCredentials` 处理凭据传输与 `X-Expected-User-Id`。`AuthService` 验证登录条件，`SessionService` 创建和撤销会话。`AccountService` 读取资料与权限，不反调登录。账户设置页单独读绑定。
- 密码处理放 `PasswordHasher`。邮件验证码由 `CaptchaService` 分用途签发。换绑由 `AccountService` 校验操作者与目标。后台的 `AdminUserController.emailCode` 也调用这个服务。邮箱变更与旧订阅失效同事务处理。
- **验证**　注册中断没有孤立账号。两个 Web 站点不能串用会话。换号后写入被拒绝。重复兑换票据失败，解绑或清密后必须保留有效登录方式。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="authcontroller"></a>

### 注册、验证与登录

`com.xuan.controller.auth.AuthController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#login)

服务　`service.auth.CaptchaService`、`service.auth.AuthService`、`service.auth.SessionService`　模型　`vo.auth`、`dto.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/captcha`<br>获取验证码 | `captcha`<br>`type` | `CaptchaService.captcha`<br>Redis | `CaptchaVO` | 公开，按端隔离 |
| `POST /auth/email-codes`<br>发送邮件码 | `sendCode`<br>`EmailCodeDTO` | `CaptchaService.sendCode`<br>User · Redis | `Void` | 发码场景与验证码 |
| `POST /auth/register`<br>博客注册 | `register`<br>`RegisterDTO` | `AuthService.register`<br>User · Role | `UserVO` | 博客注册，绑定启用的 member |
| `POST /auth/login`<br>登录 | `login`<br>`LoginDTO` | `AuthService.login`<br>User · Menu · Redis | `SessionVO` | 后台另查 admin:access |
| `POST /auth/logout`<br>退出当前设备 | `logout`<br>— | `SessionService.logout`<br>Redis | `Void` | 当前设备会话 |

<a id="oauthcontroller"></a>

### 授权回调与一次性票据

`com.xuan.controller.auth.OAuthController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#oauth)

服务　`service.auth.OAuthService`　模型　`vo.auth`、`dto.auth`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/oauth/providers`<br>可用平台 | `providers`<br>— | `OAuthService.providers`<br>配置 | `ProviderVO[]` | 仅已启用平台 |
| `POST /auth/oauth/{source}/authorize`<br>开始登录或绑定 | `authorize`<br>`OAuthAuthorizeDTO` | `OAuthService.authorize`<br>Redis | `OAuthAuthorizeVO` | 绑定须近期认证 |
| `GET /auth/oauth/{source}/callback`<br>平台回调 | `callback`<br>`OAuthCallbackDTO` | `OAuthService.callback`<br>OAuth · User · Redis | `303 跳转` | 核对 state、浏览器及发起站点 |
| `POST /auth/oauth/exchange`<br>兑换一次性票据 | `exchange`<br>`TicketDTO` | `OAuthService.exchange`<br>User · Menu · Redis | `OAuthExchangeVO` | 单次兑换，绑定核对原会话 |

<a id="mecontroller"></a>

### 本人资料、凭据和平台绑定

`com.xuan.controller.me.MeController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_ACCESS.md#oauth)

服务　`service.auth.OAuthService`、`service.auth.AccountService`　模型　`vo.auth`、`dto.auth`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/oauth-bindings`<br>查看本人绑定 | `bindings`<br>— | `OAuthService.bindings`<br>OAuth | `BindingVO[]` | 当前账号 |
| `DELETE /me/oauth-bindings/{source}`<br>解除本人绑定 | `unbind`<br>`source` | `OAuthService.unbind`<br>OAuth · User · Redis | `Void` | 近期认证，保留登录方式 |
| `GET /me`<br>恢复当前身份与授权 | `current`<br>— | `AccountService.current`<br>User · Menu · Redis | `AccountVO` | 当前账号和授权 |
| `PATCH /me`<br>更新资料 | `update`<br>`ProfilePatchDTO` | `AccountService.update`<br>User · Subscription · FileReference | `UserVO` | 本人，换邮箱须验证码 |
| `POST /me/email-change-code`<br>验证新邮箱 | `emailCode`<br>`EmailDTO` | `AccountService.emailCode`<br>User · Redis | `Void` | 本人，按操作者和目标隔离 |
| `PUT /me/password`<br>设置或修改密码 | `setPassword`<br>`PasswordSetDTO` | `AccountService.setPassword`<br>User · Redis | `Void` | 近期认证，更改后撤销会话 |
| `DELETE /me/password`<br>清除密码 | `clearPassword`<br>`PasswordClearDTO` | `AccountService.clearPassword`<br>User · OAuth · Redis | `Void` | 近期认证，保留登录方式 |
