# 用户与系统 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_SYSTEM.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

30 个 HTTP 操作均已接入。B07 操作日志查询与清理 4 个，见 [AdminLogApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminLogApiTest.java)。B04 账号、换绑与分配角色 4 个，B05 批量启停与删除 2 个，B06 手机设备与强制退出 3 个，见 [AdminUserApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminUserApiTest.java)。B01 权限字典 5 个，见 [AdminPermissionApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminPermissionApiTest.java)。B02 菜单树与同级排序 6 个，见 [AdminMenuApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminMenuApiTest.java)。B03 角色与权限分配 6 个，见 [AdminRoleApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminRoleApiTest.java)。

[账号与设备](#adminusercontroller) · [角色和授权](#adminrolecontroller) · [权限字典](#adminpermissioncontroller) · [菜单节点](#adminmenucontroller) · [审计记录](#adminlogcontroller)

## 数据库授权与会话失效

```mermaid
flowchart TB
    U["AdminUserController"] --> US["IUserService<br/>资料、角色、启停和删除"]
    R["AdminRoleController"] --> RS["IRoleService<br/>角色授权和菜单关系"]
    P["AdminPermissionController"] --> PS["IPermissionService"]
    M["AdminMenuController"] --> MS["IMenuService"]
    US --> G["AdminGuard<br/>检查最后管理员"]
    RS --> G
    PS --> G
    RS --> A["SaTokenAuthorization"]
    G -->|恢复必需码| K["SecurityConst<br/>后端权限码清单"]
    PS -->|内置权限防删| K
    RS -->|注册允许码| K
    G -->|查询启用账号的恢复权限| RM
    A --> C["SaTokenGrantCache<br/>仅当前请求复用"]
    C --> Q["UserMapper.listGrants<br/>mapper/UserMapper.xml"]
    Q --> DB[("启用的账号、角色、权限与关系")]
    MS --> MM["MenuMapper<br/>菜单树和按钮"]
    RS --> RM["RoleMapper"]
    RS --> PM
    RS --> MM
    RS --> C
    US --> UM["UserMapper<br/>账号、授权查询和归属检查"]
    US --> UR["UserRoleMapper"]
    RS --> UR
    RS --> RP["RolePermissionMapper"]
    PS --> RP
    RS --> RMM["RoleMenuMapper"]
    MS --> RMM
    US -->|清除订阅| SM
    US -->|解除用户关联| PV["PageViewMapper"]
    US -->|解除操作者关联| OL["OperationLogMapper"]
    U -.操作留痕.-> LA["OperationLogAspect"]
    LC["AdminLogController"] -->|查询和清理| LOG
    LC -.清理留痕.-> LA
    LA -->|采集快照| AC["OperationLogCollector"]
    LA -->|异步写入| LOG["IOperationLogService"]
    LOG -->|筛选展示字段| AF["OperationLogFormatter"]
    LOG -->|检查入口和操作范围| A
    LOG -->|异步写入前核对操作者| UM
    LOG --> OL
    US --> RM
    US --> A
    US --> C
    U --> SS["ISessionService<br/>手机会话和强制退出"]
    SS -->|核对范围| A
    SS --> UM
    SS -->|按账号读取 Android 终端| ST["Sa-Token / Redis"]
    SS -->|登记注销| C
    C -->|提交后撤销单台或全部| ST
    U --> AC["IAccountService"]
    US --> AC
    AC --> IC["ICaptchaService<br/>Redis、邮件"]
    AC --> SM["SubscriptionMapper"]
    US --> FR["IFileService<br/>校验头像地址"]
    PS --> PM["PermissionMapper"]
    PS --> RM
    PS --> MM
    PS --> C
    MS --> PM
    AC["IAccountService"] -->|后台登录与 /me| MS
```

```mermaid
sequenceDiagram
    participant C as AdminRoleController
    participant S as IRoleService
    participant G as AdminGuard
    participant M as RoleMapper
    participant X as SaTokenGrantCache
    C->>S: PATCH 角色
    S->>S: 按提交字段检查 update、grant 或两者
    S->>M: 查询目标角色的原状态和范围
    S->>S: 核对启用权限、菜单和完整祖先链
    S->>M: 同一事务替换实际提交的字段和关系
    opt 生效的状态、范围或授权发生变化
        S->>M: 查询关联的启用账号
        S->>X: 登记 revokeAfterCommit
    end
    S->>G: 按最终结果检查有效管理员
    G->>M: 查询启用账号通过 ALL 角色取得的恢复权限
    M-->>G: 返回启用账号的有效授权明细
    G->>G: 按账号分别核验全部恢复权限
    alt 无有效管理员
        S-->>C: 回滚，409 LAST_ADMIN
    else 通过
        X->>X: 提交后仅对已登记的账号撤销多端会话
        S-->>C: 返回保存结果
    end
```

- `sys_role` 保存任意合法角色码。按启用关系求权限，同一个权限取范围并集，多项必需权限取交集。注册尚未开放，候选角色须通过[配置和权限检查](storage.md#authorization-policy)。免审看权限和资源归属，见[互动定义](blog.md)。
- `SaTokenAuthorization` 读取操作权限和范围。账号、角色和权限字典变更后，`AdminGuard` 通过 `RoleMapper.listRecoveryGrants` 核对本事务可见的整批授权。菜单只决定入口，不能替代操作权限。
- **账号清理**　`IUserService` 处理整批删除，`IOperationLogService` 独立写入脱敏快照。`ISessionService` 管理手机会话及全部终端退出。
- **验证**　只改资料不清权限。只授接口权限也可生效。单笔或整批撤销最后管理员会回滚。两笔同时撤权时，双方可能都看到另一位管理员仍有权限，详见[并发边界](../write-concurrency.md)。多角色撤销后旧会话不能沿用超出范围的权限。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminusercontroller"></a>

### 账号与设备

[AdminUserController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminUserController.java) · [接口字段](../api/API_SYSTEM.md#users)

**九项均已接入**　两端均先查后台入口，写请求核对预期账号。

1. [UserMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml) 用 `EXISTS` 筛选角色，直接按账号分页映射为 `UserRowVO`，再批量填充角色。密码字段只查询是否已设置。修改时不依赖查询权限，按本次提交字段独立检查资料与角色权限。
2. [UserServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/UserServiceImpl.java) 编辑前查询目标账号，提交角色时核验所有角色是否存在且启用。角色、资料、头像地址、邮箱和旧订阅在同一事务提交。[H01 本人换绑](access.md#mecontroller)共用资料校验和旧地址退订规则，验证码与后台隔离。核对最后管理员后才消费换绑码。
3. 账号状态或有效角色集合改变，提交后注销目标账号全部终端。操作前保留操作者 ID，审计仅取状态、角色 ID 和必要权限。新增同时分配角色仍记 `create`，PATCH 分配角色记 `grant`。发码只记目标与结果。
4. 批量启停和删除先核齐整批账号。缺失返回 404。启停仅写变化项。删除前按归属查所有文章、文件、评论、留言，含回收站、私密内容和回复。任一命中返回 `409 CONFLICT`。两项均按最终授权验证，保护失败返回 `409 LAST_ADMIN`，整批回滚。
5. 物理删除清除账号角色、第三方绑定、点赞、订阅、友链申请次数，解除友链绑定，保留头像文件。仅清空浏览与审计记录的用户关联。异步审计和浏览明细用 `UserMapper.findHistoryUserId` 普通查询检查账号，查询时已删除则写空关联。核对后并发删除仍可能留下旧 ID。自删的操作快照用 `operatorId` 标明操作者，目标、结果和数量均保留。
6. [SessionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/auth/impl/SessionServiceImpl.java) 按入口和修改权限的交集核对目标。只读取该账号的 Android 终端，按签发时间与 `SessionClient.ANDROID` 的固定时长计算到期时间，再确认令牌仍指向该账号。仅向 [MobileSessionVO](../../DriftingLeaves-domain/src/main/java/com/xuan/vo/auth/MobileSessionVO.java) 写入 SHA-256 摘要和按数据库时区换算的登录、到期时间。有效期判断仍比较实际时刻。
7. 两种撤销和列表共用 `sessionUser` 检查操作权限、账号范围与目标状态。单台按摘要匹配有效手机，全部退出沿用账号注销流程。提交后由 `SaTokenGrantCache` 执行，回滚保留会话。审计类型分别为 `revoke-mobile` 和 `revoke-all`，以账号为目标，不写入令牌或摘要。

服务　`service.system.IUserService`、`service.auth.IAccountService`、`service.auth.ISessionService`　模型　`dto.system`、`vo.system`、`dto`、`vo.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/users`<br>列表或指定账号 | `pageUsers`<br>`UserQueryDTO` | `IUserService.pageUsers`<br>User | `Page<UserRowVO>` | sys:user:query |
| `POST /admin/users`<br>新增账号 | `addUser`<br>`UserCreateDTO` | `IUserService.addUser`<br>User · UserRole · Role · File | `UserRowVO` | sys:user:create，带角色另查 assignRole |
| `PATCH /admin/users/{userId}`<br>保存资料、状态或角色 | `updateUser`<br>`UserPatchDTO` | `IUserService.updateUser`<br>User · UserRole · Role · Subscription · File | `UserRowVO` | 按字段查 sys:user:update 或 assignRole，混合提交两者都查 |
| `POST /admin/users/{userId}/email-change-code`<br>向新邮箱发码 | `sendEmailChangeCode`<br>`EmailDTO` | `IAccountService.sendAdminEmailCode`<br>User · Redis | `Void` | sys:user:update |
| `PUT /admin/users/status`<br>批量启停 | `batchUpdateUserStatus`<br>`BinaryStatusDTO` | `IUserService.batchUpdateUserStatus`<br>User · Role | `Void` | sys:user:update，最后管理员保护 |
| `DELETE /admin/users`<br>删除账号 | `batchDeleteUsers`<br>查询串 `ids` | `IUserService.batchDeleteUsers`<br>User · UserRole · Role · OAuth · ArticleLike · Subscription · FriendLinkQuota · FriendLink · PageView · OperationLog | `Void` | sys:user:delete，检查归属与最后管理员 |
| `GET /admin/users/{userId}/mobile-sessions`<br>查看手机会话 | `listMobileSessions`<br>— | `ISessionService.listMobileSessions`<br>User · Redis | `MobileSessionVO[]` | sys:user:update |
| `DELETE /admin/users/{userId}/mobile-sessions/{sessionId}`<br>撤销一台手机 | `revokeMobileSession`<br>— | `ISessionService.revokeMobileSession`<br>User · Redis | `Void` | sys:user:update |
| `DELETE /admin/users/{userId}/sessions`<br>撤销全部会话 | `revokeAllSessions`<br>— | `ISessionService.revokeAllSessions`<br>User · Redis | `Void` | sys:user:update |

<a id="adminrolecontroller"></a>

### 角色和授权

[AdminRoleController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminRoleController.java) · [接口字段](../api/API_SYSTEM.md#roles) · [验收记录](../admin-progress.md#b03-integration)

服务　`service.system.IRoleService`　模型　`dto.system`、`vo.system`、`dto`

1. [RoleServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/RoleServiceImpl.java) 在 PATCH 入口通过任一操作权限后，按实际提交字段调用 `SaTokenAuthorization.dataScope`。混合请求须同时具有两项权限。角色无个人归属，角色自身的范围只影响通过它获得的权限。
2. 编辑前读取角色原状态和范围。授权按权限、菜单的顺序检查启用项。菜单逐层向上核对父子类型和操作权限，补齐祖先并去重。两组 ID 一次提交，按最终集合比较，有变化的组整组替换。
3. 启停、删除启用角色或修改启用角色的授权或范围时，通过 `RoleMapper.listUserIdsByRoleIds` 取得相关启用账号并登记提交后失效。最后管理员检查失败时回滚，保留会话。授权类 PATCH 审计记为 `grant`，混合提交同时记录两项权限，显式清空与省略分开记录。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/roles`<br>角色列表与用户选项 | `listRoles`<br>`RoleQueryDTO` | `IRoleService.listRoles`<br>Role | `RoleSummaryVO[]` | sys:role:query |
| `GET /admin/roles/{roleId}`<br>查看单个角色及授权 | `getRoleById`<br>— | `IRoleService.getRoleById`<br>Role · RolePermission · RoleMenu | `RoleVO` | sys:role:query |
| `POST /admin/roles`<br>新增角色 | `addRole`<br>`RoleCreateDTO` | `IRoleService.addRole`<br>Role | `RoleVO` | sys:role:create |
| `PATCH /admin/roles/{roleId}`<br>修改角色或授权 | `updateRole`<br>`RolePatchDTO` | `IRoleService.updateRole`<br>Role · RolePermission · RoleMenu · Permission · Menu | `RoleVO` | 按字段查 sys:role:update 或 grant，混合提交两者都查 |
| `PUT /admin/roles/status`<br>批量启停 | `batchUpdateRoleStatus`<br>`BinaryStatusDTO` | `IRoleService.batchUpdateRoleStatus`<br>Role | `Void` | sys:role:update |
| `DELETE /admin/roles`<br>删除角色 | `batchDeleteRoles`<br>查询串 `ids` | `IRoleService.batchDeleteRoles`<br>Role · UserRole · RolePermission · RoleMenu | `Void` | sys:role:delete，检查最后管理员 |

<a id="adminpermissioncontroller"></a>

### 权限字典

[AdminPermissionController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminPermissionController.java) · [接口字段](../api/API_SYSTEM.md#permissions)

服务　`service.system.IPermissionService`　模型　`dto.system`、`vo.system`、`dto`

1. `SaTokenConfig` 注册的 `RequestAccessGuard` 和方法注解分别校验入口与操作权限。权限字典无个人归属字段。`OperationLogAspect` 在写入前保留操作者 ID，自己的会话被撤销时也能记录审计。
2. [PermissionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/PermissionServiceImpl.java) 在修改和删除前核对整批权限。删除另查内置权限码清单和菜单引用。
3. 在启停或清理关联前，`RoleMapper` 只取有效授权会变化的账号。`SaTokenGrantCache.revokeAfterCommit` 在提交后注销受影响账号所有终端。核对本事务可见的有效授权，按单个启用账号合并启用且为 `ALL` 的角色，须覆盖所有恢复权限。任一必需项缺失、最终仍停用或无人满足都返回 `409 LAST_ADMIN` 并回滚。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/permissions`<br>列表或指定权限 | `listPermissions`<br>`PermissionQueryDTO` | `IPermissionService.listPermissions`<br>Permission | `PermissionVO[]` | sys:permission:query |
| `POST /admin/permissions`<br>新增 | `addPermission`<br>`PermissionCreateDTO` | `IPermissionService.addPermission`<br>Permission · Role | `PermissionVO` | sys:permission:create |
| `PUT /admin/permissions/{permissionId}`<br>编辑 | `updatePermission`<br>`PermissionUpdateDTO` | `IPermissionService.updatePermission`<br>Permission · Role | `PermissionVO` | sys:permission:update |
| `PUT /admin/permissions/status`<br>批量启停 | `batchUpdatePermissionStatus`<br>`BinaryStatusDTO` | `IPermissionService.batchUpdatePermissionStatus`<br>Permission · Role | `Void` | sys:permission:update |
| `DELETE /admin/permissions`<br>删除 | `batchDeletePermissions`<br>查询串 `ids` | `IPermissionService.batchDeletePermissions`<br>Permission · Menu · Role · RolePermission | `Void` | sys:permission:delete |

<a id="adminmenucontroller"></a>

### 菜单节点

[AdminMenuController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminMenuController.java) · [接口字段](../api/API_SYSTEM.md#menus) · [验收记录](../admin-progress.md#b02-integration)

服务　[IMenuService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IMenuService.java) → [MenuServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/MenuServiceImpl.java)　模型　`vo.system`、`dto.system`、`dto`

1. [MenuMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MenuMapper.xml) 的 `listMenus` 保留隐藏、停用项及权限码。`listGrantedMenus` 只查启用角色授予的启用节点，`grantedTree` 再核对账号的有效权限。两者按同级排序值、ID 升序挂接，未获准或停用的上级不产生可见分支。
2. 新增或编辑时先由 [MenuValidator](../../DriftingLeaves-server/src/main/java/com/xuan/validator/system/MenuValidator.java) 核对路由、组件和权限字段。服务核对引用的权限，读取菜单结构，再交给校验器检查父链与直接子节点。角色授权复用同一套父子类型规则。启停先核齐目标菜单，排序核对同级全集后按列表下标一次更新。
3. 删除按操作前的结构校验整批叶子，由 `RoleMenuMapper` 清理角色菜单关联。菜单独立于角色操作权限，变更无需注销会话。后台登录和 `/me` 每次重新读取授权树。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/menus`<br>整棵树或指定节点 | `getMenuTree`<br>`id` | `IMenuService.getMenuTree`<br>Menu | `MenuNodeVO[]` | sys:menu:query |
| `POST /admin/menus`<br>新增节点 | `addMenu`<br>`MenuCreateDTO` | `IMenuService.addMenu`<br>Menu · Permission | `MenuVO` | sys:menu:create |
| `PUT /admin/menus/{menuId}`<br>编辑节点 | `updateMenu`<br>`MenuUpdateDTO` | `IMenuService.updateMenu`<br>Menu · Permission | `MenuVO` | sys:menu:update |
| `PUT /admin/menus/status`<br>批量启停 | `batchUpdateMenuStatus`<br>`BinaryStatusDTO` | `IMenuService.batchUpdateMenuStatus`<br>Menu | `Void` | sys:menu:update |
| `PUT /admin/menus/order`<br>同级排序 | `updateMenuOrder`<br>`MenuOrderDTO` | `IMenuService.updateMenuOrder`<br>Menu | `Void` | sys:menu:update，同一父级 |
| `DELETE /admin/menus`<br>删除叶子节点 | `batchDeleteMenus`<br>查询串 `ids` | `IMenuService.batchDeleteMenus`<br>Menu · RoleMenu | `Void` | sys:menu:delete，仅叶子 |

<a id="adminlogcontroller"></a>

### 审计记录

[AdminLogController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminLogController.java) · [接口字段](../api/API_SYSTEM.md#logs)

服务　[IOperationLogService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IOperationLogService.java) → [OperationLogServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/OperationLogServiceImpl.java)　模型　`vo.system`、`dto.system`

1. `SaTokenConfig` 注册的 `RequestAccessGuard` 和方法注解分别检查后台入口及本次操作。四项服务均要求两者的范围交集为 `ALL`。类型筛选项取自 [OperationType](../../DriftingLeaves-common/src/main/java/com/xuan/enumeration/OperationType.java)，包括切面写入的批量类型。
2. MVC 按全局格式将查询边界绑定为 `LocalDateTime`，直接以数据库本地时间做 MyBatis-Plus 单表分页，时间含起点、不含终点。操作人、目标 ID 直接匹配审计列，不关联当前账号和权限字典。时间相同时按主键倒序。
3. `OperationLogFormatter` 的 `snapshotIds` 按顺序校验快照中的字符串 ID 列表，列表和详情均按有效数组长度计算数量，`displayData` 按目标、表单、字段类型和状态取值筛选详情，`displayErrorCode` 只返回允许展示的错误码。评论和留言只提取 `reviewStatusDTO.status`，访客只提取 `visitorBlockDTO.isBlocked`，数值 0 也保留。账号和角色分别筛选授权码，个人中心忽略快照。保留批量 ID 顺序和自删操作人，未知错误不展示原文。快照格式错误不影响其余记录。
4. 清理时核对入口和操作的 `ALL` 范围。核齐整批 ID 后调用 `OperationLogMapper.deleteByIds`，删除数不符则回滚。[OperationLogAspect](../../DriftingLeaves-server/src/main/java/com/xuan/aspect/OperationLogAspect.java) 在业务返回或抛错后委托 `OperationLogCollector` 按 `sys:log` 采集清理结果，继续由 `saveLogAsync` 独立保存。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/logs/types`<br>筛选项 | `listLogTypes`<br>— | `IOperationLogService.listLogTypes`<br>枚举 | `LogTypeVO[]` | sys:log:query ALL |
| `GET /admin/logs`<br>查询日志 | `pageLogs`<br>`LogQueryDTO` | `IOperationLogService.pageLogs`<br>OperationLog | `Page<LogVO>` | sys:log:query ALL |
| `GET /admin/logs/{logId}`<br>查看参数 | `getLogById`<br>路径 `logId` | `IOperationLogService.getLogById`<br>OperationLog | `LogDetailVO` | sys:log:query ALL |
| `DELETE /admin/logs`<br>清理指定记录 | `batchDeleteLogs`<br>查询串 `ids` | `IOperationLogService.batchDeleteLogs`<br>OperationLog | `Void` | sys:log:delete ALL |
