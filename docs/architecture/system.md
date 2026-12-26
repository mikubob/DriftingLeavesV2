# 用户与系统 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

规划 30 个 HTTP 操作，已接入 11 个。B01 权限字典 5 个，见 [AdminPermissionApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminPermissionApiTest.java)。B02 菜单树与同级排序 6 个，见 [AdminMenuApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminMenuApiTest.java)。

[账号与设备](#adminusercontroller) · [角色和授权](#adminrolecontroller) · [权限字典](#adminpermissioncontroller) · [菜单节点](#adminmenucontroller) · [审计记录](#adminlogcontroller)

## 数据库授权与会话失效

```mermaid
flowchart TB
    U["AdminUserController"] --> US["IUserService<br/>资料、状态、用户角色"]
    R["AdminRoleController"] --> RS["IRoleService<br/>角色授权和菜单关系"]
    P["AdminPermissionController"] --> PS["IPermissionService"]
    M["AdminMenuController"] --> MS["IMenuService"]
    US --> G["AdminGuard<br/>操作权限和最后管理员"]
    RS --> G
    PS --> G
    MS --> G
    G --> A["SaTokenAuthorization"]
    A --> C["SaTokenGrantCache"]
    C --> Q["GrantMapper.listGrants<br/>mapper/GrantMapper.xml"]
    Q --> DB[("启用的账号、角色、权限与关系")]
    MS --> MM["MenuMapper<br/>菜单树和按钮"]
    RS --> RM["RoleMapper"]
    US --> UM["UserMapper"]
    PS --> PM["PermissionMapper"]
    PS --> RM
    PS --> MM
    PS --> C
    MS --> PM
    MS --> RM
    AC["IAccountService"] -->|后台登录与 /me| MS
```

```mermaid
sequenceDiagram
    participant C as AdminRoleController
    participant S as IRoleService
    participant G as AdminGuard
    participant M as RoleMapper
    participant X as SaTokenGrantCache
    participant A as ISessionService
    C->>S: PATCH 角色
    S->>G: 资料或范围查 update，授权查 grant
    S->>M: 确定受影响账号，校验启用项并补齐祖先菜单
    S->>M: 同一事务替换实际提交的字段和关系
    S->>G: 按最终结果检查有效管理员
    alt 无有效管理员
        S-->>C: 回滚，409 LAST_ADMIN
    else 通过
        S->>X: invalidateAfterCommit
        S->>A: 提交成功后撤销受影响会话
        S-->>C: 返回保存结果
    end
```

- `sys_role` 保存 `member, author, admin` 以及自定义角色。按启用关系求权限，同一个权限取范围并集，多项必需权限取交集。注册按角色码分配，保护检查不按固定数字 ID。内置身份的免审条件沿用[互动定义](blog.md)。
- `SaTokenAuthorization` 读取操作权限和范围。`AdminGuard` 在写事务内通过 `RoleMapper` 锁定同一管理员角色，账号、角色和权限变更按数据库最终状态检查最后管理员。菜单只决定入口，不能替代操作权限。
- `IUserService` 编排账号清理，检查文章、评论、留言和文件归属后才清角色关系、绑定、点赞、订阅和友链配额，解除友链及历史记录关联。设备操作交给 `ISessionService`。`IOperationLogService` 继续承接脱敏后的日志写入。
- **验证**　只改资料不清权限。只授接口权限也可生效。最后管理员停用、批量撤权、并发修改均不失去管理入口。多角色撤销后旧会话不能沿用超出范围的权限。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminusercontroller"></a>

### 账号与设备

`com.xuan.controller.admin.AdminUserController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#users)

服务　`service.system.IUserService`、`service.auth.IAccountService`、`service.auth.ISessionService`　模型　`dto.system`、`vo.system`、`dto`、`vo.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/users`<br>列表或指定账号 | `list`<br>`UserQueryDTO` | `IUserService.list`<br>User | `Page<UserRowVO>` | sys:user:query |
| `POST /admin/users`<br>新增账号 | `create`<br>`UserCreateDTO` | `IUserService.create`<br>User · Role · FileReference | `UserRowVO` | sys:user:create，带角色另查 assignRole |
| `PATCH /admin/users/{userId}`<br>保存资料、状态或角色 | `update`<br>`UserPatchDTO` | `IUserService.update`<br>User · Role · Subscription · FileReference | `UserRowVO` | 按字段查 sys:user:update 或 assignRole，混合提交两者都查 |
| `POST /admin/users/{userId}/email-change-code`<br>向新邮箱发码 | `emailCode`<br>`EmailDTO` | `IAccountService.adminEmailCode`<br>User · Redis | `Void` | sys:user:update |
| `PUT /admin/users/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `IUserService.changeStatus`<br>User · Role | `Void` | sys:user:update，最后管理员保护 |
| `DELETE /admin/users`<br>删除账号 | `delete`<br>`BatchIdsDTO` | `IUserService.delete`<br>User · Role · OAuth · ArticleLike · Subscription · FriendLink · PageView · OperationLog · FileReference | `Void` | sys:user:delete，检查归属与最后管理员 |
| `GET /admin/users/{userId}/mobile-sessions`<br>查看手机会话 | `sessions`<br>— | `ISessionService.mobileSessions`<br>Redis | `MobileSessionVO[]` | sys:user:update |
| `DELETE /admin/users/{userId}/mobile-sessions/{sessionId}`<br>撤销一台手机 | `revokeMobile`<br>— | `ISessionService.revokeMobile`<br>Redis | `Void` | sys:user:update |
| `DELETE /admin/users/{userId}/sessions`<br>撤销全部会话 | `revokeAll`<br>— | `ISessionService.revokeAll`<br>Redis | `Void` | sys:user:update |

<a id="adminrolecontroller"></a>

### 角色和授权

`com.xuan.controller.admin.AdminRoleController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#roles)

服务　`service.system.IRoleService`　模型　`dto.system`、`vo.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/roles`<br>角色列表与用户选项 | `list`<br>`RoleQueryDTO` | `IRoleService.list`<br>Role | `RoleSummaryVO[]` | sys:role:query |
| `GET /admin/roles/{roleId}`<br>查看单个角色及授权 | `detail`<br>— | `IRoleService.detail`<br>Role | `RoleVO` | sys:role:query |
| `POST /admin/roles`<br>新增角色 | `create`<br>`RoleCreateDTO` | `IRoleService.create`<br>Role | `RoleVO` | sys:role:create |
| `PATCH /admin/roles/{roleId}`<br>修改角色或授权 | `update`<br>`RolePatchDTO` | `IRoleService.update`<br>Role · Permission · Menu | `RoleVO` | 按字段查 sys:role:update 或 grant，混合提交两者都查 |
| `PUT /admin/roles/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `IRoleService.changeStatus`<br>Role | `Void` | sys:role:update |
| `DELETE /admin/roles`<br>删除自定义角色 | `delete`<br>`BatchIdsDTO` | `IRoleService.delete`<br>Role · User | `Void` | sys:role:delete，仅自定义角色 |

<a id="adminpermissioncontroller"></a>

### 权限字典

[AdminPermissionController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminPermissionController.java) · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#permissions)

服务　`service.system.IPermissionService`　模型　`dto.system`、`vo.system`、`dto`

1. `SaTokenConfig` 和方法注解分别校验入口与操作权限。权限字典无个人归属字段。`OperationLogAspect` 在写入前保留操作者 ID，自己的会话被撤销时也能记录审计。
2. [PermissionServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/PermissionServiceImpl.java) 的写事务先经 `AdminGuard` 锁定 `admin` 角色行，修改和删除再按 ID 锁定整批权限。删除另查固定码和菜单引用。后续账号、角色授权写操作应沿用同一加锁顺序。
3. 在启停或清理关联前，`RoleMapper` 只取有效授权会变化的账号。`SaTokenGrantCache.revokeAfterCommit` 在提交后清除授权版本和所有终端会话。事务结束前以锁定读核对启用账号、`ALL` 管理员角色和 18 项直接授权，缺任一条件则回滚并返回 `409 LAST_ADMIN`。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/permissions`<br>列表或指定权限 | `list`<br>`PermissionQueryDTO` | `IPermissionService.list`<br>Permission | `PermissionVO[]` | sys:permission:query |
| `POST /admin/permissions`<br>新增 | `create`<br>`PermissionCreateDTO` | `IPermissionService.create`<br>Permission · Role | `PermissionVO` | sys:permission:create |
| `PUT /admin/permissions/{permissionId}`<br>编辑 | `update`<br>`PermissionUpdateDTO` | `IPermissionService.update`<br>Permission · Role | `PermissionVO` | sys:permission:update |
| `PUT /admin/permissions/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `IPermissionService.changeStatus`<br>Permission · Role | `Void` | sys:permission:update |
| `DELETE /admin/permissions`<br>删除 | `delete`<br>查询串 `ids` | `IPermissionService.delete`<br>Permission · Menu · Role | `Void` | sys:permission:delete |

<a id="adminmenucontroller"></a>

### 菜单节点

[AdminMenuController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminMenuController.java) · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#menus) · [验收记录](../admin-progress.md#b02-integration)

服务　[IMenuService](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/IMenuService.java) → [MenuServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/system/impl/MenuServiceImpl.java)　模型　`vo.system`、`dto.system`、`dto`

1. [MenuMapper.xml](../../DriftingLeaves-server/src/main/resources/mapper/MenuMapper.xml) 的 `listMenus` 保留隐藏、停用项及权限码。`listGrantedMenus` 只查启用角色授予的启用节点，`grantedTree` 再核对账号的有效权限。两者按同级排序值、ID 升序挂接，未获准或停用的上级不产生可见分支。
2. 写入先经 `AdminGuard.lockAdminRole` 与 B01 串行。保存节点时先锁引用的权限，再按主键顺序读取菜单结构并锁定，检查父链、直接子节点和组件注册键。启停只锁目标，排序核对同级全集后按列表下标一次更新。
3. 删除按操作前的结构校验整批叶子，由 `RoleMapper.deleteMenuRelations` 清理角色菜单关联。菜单独立于角色操作权限，变更无需注销会话。后台登录和 `/me` 每次重新读取授权树。

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/menus`<br>整棵树或指定节点 | `tree`<br>`id` | `IMenuService.tree`<br>Menu | `MenuNodeVO[]` | sys:menu:query |
| `POST /admin/menus`<br>新增节点 | `create`<br>`MenuCreateDTO` | `IMenuService.create`<br>Menu · Permission | `MenuVO` | sys:menu:create |
| `PUT /admin/menus/{menuId}`<br>编辑节点 | `update`<br>`MenuUpdateDTO` | `IMenuService.update`<br>Menu · Permission | `MenuVO` | sys:menu:update |
| `PUT /admin/menus/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `IMenuService.changeStatus`<br>Menu | `Void` | sys:menu:update |
| `PUT /admin/menus/order`<br>同级排序 | `reorder`<br>`MenuOrderDTO` | `IMenuService.reorder`<br>Menu | `Void` | sys:menu:update，同一父级 |
| `DELETE /admin/menus`<br>删除叶子节点 | `delete`<br>查询串 `ids` | `IMenuService.delete`<br>Menu · Role | `Void` | sys:menu:delete，仅叶子 |

<a id="adminlogcontroller"></a>

### 审计记录

`com.xuan.controller.admin.AdminLogController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#logs)

服务　`service.system.IOperationLogService`　模型　`vo.system`、`dto.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/logs/types`<br>筛选项 | `types`<br>— | `IOperationLogService.types`<br>枚举 | `LogTypeVO[]` | sys:log:query ALL |
| `GET /admin/logs`<br>查询日志 | `list`<br>`LogQueryDTO` | `IOperationLogService.list`<br>OperationLog | `Page<LogVO>` | sys:log:query ALL |
| `GET /admin/logs/{logId}`<br>查看参数 | `detail`<br>— | `IOperationLogService.detail`<br>OperationLog | `LogDetailVO` | sys:log:query ALL |
| `DELETE /admin/logs`<br>清理指定记录 | `delete`<br>`BatchIdsDTO` | `IOperationLogService.delete`<br>OperationLog | `Void` | sys:log:delete ALL |
