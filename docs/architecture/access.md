# 账号与登录 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_ACCESS.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

规划 16 个 HTTP 操作，已接入 15 个。A01、A02 提供普通登录及身份恢复，[H01～H04](../admin-progress.md#h-integration) 提供本人设置和网页授权。创建账号仍为规划。测试见 `AuthApiTest`、`PersonalCenterApiTest` 和 `OAuthClientTest`。

[注册、验证与登录](#authcontroller) · [授权回调与一次性票据](#oauthcontroller) · [本人资料、凭据和平台绑定](#mecontroller)

现行后台入口统一匹配 `/admin/**`，再检查操作权限。`GET /me` 由登录注解保护，三端均可恢复本端身份。`POST /auth/logout` 要求会话有效并核对预期账号。旧的系统管理前缀和嵌套的 `auth` 路径均无业务映射，回归测试要求返回 404。

后台登录和 `GET /me` 由 `AccountServiceImpl` 调用 [IMenuService.getGrantedMenuTree](system.md#adminmenucontroller)，每次按有效权限和角色菜单关系组树。`SaTokenAuthorization` 通过 `SaTokenGrantCache` 在请求内按账号复用 MySQL 授权，Redis 保留会话。[撤销会话](system.md#adminusercontroller)和[清理操作日志](system.md#adminlogcontroller)按请求授权检查操作和数据范围。博客仍返回空数组。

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
        A->>R: 事务内调用 selectRegistrationRole
        opt 已配置 REGISTRATION_ROLE_CODE
            R->>M: 按配置核对角色、权限和菜单关联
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
    A["授权发起<br/>核对来源，绑定另验近期会话"] --> B["Redis 保存原操作和会话摘要<br/>state 300 秒"]
    B --> C["浏览器访问平台<br/>独立 Lax Cookie"]
    C --> D["回调按浏览器和平台消费 state<br/>OAuthClient 取稳定身份"]
    D -->|取消、失败或登录未绑定| E["303 原站完成页<br/>错误片段"]
    D -->|成功| F["303 原站完成页<br/>票据片段"]
    F --> G["原站 60 秒内单次兑换<br/>核对浏览器和原会话摘要"]
    G -->|LOGIN| H["复查原绑定<br/>ISessionService 签发 Strict 会话"]
    G -->|BIND| I["再验本人、预期账号和近期身份<br/>OAuthBindingServiceImpl 写入关联"]
```

- [OAuthServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/OAuthServiceImpl.java) 只从已验证的发起记录选取站点基址。跨站回调没有正式会话时也能处理。状态和票据以随机值及浏览器凭据的摘要分键，各用一次 GETDEL。平台令牌在 [OAuthClient](../../DriftingLeaves-server/src/main/java/com/xuan/integration/oauth/OAuthClient.java) 内用完丢弃。回调参数和跳转地址不入审计。
- `SessionInterceptor` 跳过普通登录前接口和四个网页授权入口。本人设置走 `@SaCheckLogin`，写入核对 `X-Expected-User-Id`。网页绑定发起和兑换各自核验来源、令牌、预期账号及后台入口。`LoginMethodGuard` 只按当前 Sa-Token 终端的签发时刻和平台登录标记判断，别处登录不能延长窗口。
- `PasswordHasher` 统一验证登录、创建账号和改密时的字符数和字节数。改密按原哈希写入。解除绑定按本人和平台找到原记录，按主键删除。清密和解绑在写入账号后核对密码和启用平台，检查失败整笔回滚，提交才注销各端。见[存储规则](storage.md#account-credentials)。
- `IAccountService` 共用本人和后台换绑逻辑。换绑用途为 `SELF_CHANGE:操作者ID:目标ID` 或 `ADMIN_CHANGE:操作者ID:目标ID`，再按归一化邮箱摘要分键。邮箱限额共用，交付成功后才替换旧码，`lua/consume-code.lua` 原子核对和删除。账号和旧订阅同事务写入，回滚不恢复已消费的码。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="authcontroller"></a>

### 注册、验证与登录

`com.xuan.controller.auth.AuthController` · [接口字段](../api/API_ACCESS.md#login)

服务　`service.auth.ICaptchaService`、`service.auth.IAuthService`、`service.auth.ISessionService`　模型　`vo.auth`、`dto.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/captcha`<br>获取验证码 | `createCaptcha`<br>`type` | `ICaptchaService.createCaptcha`<br>Redis | `CaptchaVO` | 公开，按端隔离 |
| `POST /auth/email-codes`<br>发送邮件码 | `sendEmailCode`<br>`EmailCodeDTO` | `ICaptchaService.sendEmailCode`<br>Redis · MailSender | `Void` | 发码场景与验证码 |
| `POST /auth/register`<br>博客注册 | `register`<br>`RegisterDTO` | `IAuthService.register`<br>User · Role | `UserVO` | 注册规划，默认关闭，按配置重验候选角色 |
| `POST /auth/login`<br>登录 | `login`<br>`LoginDTO` | `IAuthService.login`<br>User · Menu · Redis | `SessionVO` | 后台另查 admin:access |
| `POST /auth/logout`<br>退出当前设备 | `logout`<br>— | `ISessionService.logout`<br>Redis | `Void` | 当前设备会话 |

<a id="oauthcontroller"></a>

### 授权回调与一次性票据

`com.xuan.controller.auth.OAuthController` · [接口字段](../api/API_ACCESS.md#oauth)

服务　`service.auth.IOAuthService`、`service.auth.IOAuthBindingService`　模型　`vo.auth`、`dto.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /auth/oauth/providers`<br>可用平台 | `listProviders`<br>— | `IOAuthService.listProviders`<br>配置 | `ProviderVO[]` | 仅已启用平台 |
| `POST /auth/oauth/{source}/authorize`<br>开始登录或绑定 | `authorize`<br>`OAuthAuthorizeDTO` | `IOAuthService.authorize`<br>User · Redis | `OAuthAuthorizeVO` | 绑定须近期认证 |
| `GET /auth/oauth/{source}/callback`<br>平台回调 | `callback`<br>`OAuthCallbackDTO` | `IOAuthService.callback`<br>OAuth · Redis | `303 跳转` | 核对 state、浏览器及发起站点 |
| `POST /auth/oauth/exchange`<br>兑换一次性票据 | `exchange`<br>`TicketDTO` | `IOAuthService.exchange`<br>OAuth · User · Menu · Redis | `OAuthExchangeVO` | 单次兑换，绑定核对原会话 |

<a id="mecontroller"></a>

### 本人资料、凭据和平台绑定

`com.xuan.controller.me.MeController` · [接口字段](../api/API_ACCESS.md#oauth)

服务　`service.auth.IOAuthService`、`service.auth.IAccountService`　模型　`vo.auth`、`dto.auth`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/oauth-bindings`<br>查看本人绑定 | `listBindings`<br>— | `IOAuthService.listBindings`<br>OAuth | `BindingVO[]` | 当前账号 |
| `DELETE /me/oauth-bindings/{source}`<br>解除本人绑定 | `unbindPlatform`<br>`source` | `IOAuthService.unbindPlatform`<br>OAuth · User · Redis | `Void` | 近期认证，保留登录方式 |
| `GET /me`<br>恢复当前身份与授权 | `getCurrentAccount`<br>— | `IAccountService.getCurrentAccount`<br>User · Menu · Redis | `AccountVO` | 当前账号和授权 |
| `PATCH /me`<br>更新资料 | `updateProfile`<br>`ProfilePatchDTO` | `IAccountService.updateProfile`<br>User · Subscription · File · Redis | `UserVO` | 本人，换邮箱须验证码 |
| `POST /me/email-change-code`<br>验证新邮箱 | `sendProfileEmailCode`<br>`EmailDTO` | `IAccountService.sendProfileEmailCode`<br>User · Redis | `Void` | 本人，按操作者和目标隔离 |
| `PUT /me/password`<br>设置或修改密码 | `setPassword`<br>`PasswordSetDTO` | `IAccountService.setPassword`<br>User · Redis | `Void` | 近期认证，更改后撤销会话 |
| `DELETE /me/password`<br>清除密码 | `clearPassword`<br>`PasswordClearDTO` | `IAccountService.clearPassword`<br>User · OAuth · Redis | `Void` | 近期认证，保留登录方式 |
