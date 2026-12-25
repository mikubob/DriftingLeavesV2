# 用户与系统 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

30 个 HTTP 操作。

[账号与设备](#adminusercontroller) · [角色和授权](#adminrolecontroller) · [权限字典](#adminpermissioncontroller) · [菜单节点](#adminmenucontroller) · [审计记录](#adminlogcontroller)

## 数据库授权与会话失效

```mermaid
flowchart TB
    U["AdminUserController"] --> US["UserService<br/>资料、状态、用户角色"]
    R["AdminRoleController"] --> RS["RoleService<br/>角色授权和菜单关系"]
    P["AdminPermissionController"] --> PS["PermissionService"]
    M["AdminMenuController"] --> MS["MenuService"]
    US --> G["AdminGuard<br/>操作权限和最后管理员"]
    RS --> G
    PS --> G
    MS --> G
    G --> A["SaTokenAuthorization"]
    A --> C["SaTokenGrantCache"]
    C --> Q["sql/sa_token_grants.sql"]
    Q --> DB[("启用的账号、角色、权限与关系")]
    MS --> MM["MenuMapper<br/>菜单树和按钮"]
    RS --> RM["RoleMapper"]
    US --> UM["UserMapper"]
    PS --> PM["PermissionMapper"]
```

```mermaid
sequenceDiagram
    participant C as AdminRoleController
    participant S as RoleService
    participant G as AdminGuard
    participant M as RoleMapper
    participant X as SaTokenGrantCache
    participant A as SessionService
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
- `AdminGuard` 复用 `SaTokenAuthorization` 获取操作范围，最后管理员检查用 `RoleMapper` 在写事务内读取最终状态。并发撤权必须串行校验相同的保护对象，不能依赖旧缓存。菜单查询补齐启用祖先，菜单显示不等于拥有权限。
- `UserService` 编排账号清理，检查文章、评论、留言和文件归属后才清角色关系、绑定、点赞、订阅和友链配额，解除友链及历史记录关联。设备操作交给 `SessionService`。`OperationLogService` 继续承接脱敏后的日志写入。
- **验证**　只改资料不清权限。只授接口权限也可生效。最后管理员停用、批量撤权、并发修改均不失去管理入口。多角色撤销后旧会话不能沿用超出范围的权限。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminusercontroller"></a>

### 账号与设备

`com.xuan.controller.admin.AdminUserController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#users)

服务　`service.system.UserService`、`service.auth.AccountService`、`service.auth.SessionService`　模型　`dto.system`、`vo.system`、`dto`、`vo.auth`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/users`<br>列表或指定账号 | `list`<br>`UserQueryDTO` | `UserService.list`<br>User | `Page<UserRowVO>` | sys:user:query |
| `POST /admin/users`<br>新增账号 | `create`<br>`UserCreateDTO` | `UserService.create`<br>User · Role · FileReference | `UserRowVO` | sys:user:create，带角色另查 assignRole |
| `PATCH /admin/users/{userId}`<br>保存资料、状态或角色 | `update`<br>`UserPatchDTO` | `UserService.update`<br>User · Role · Subscription · FileReference | `UserRowVO` | 按字段查 sys:user:update 或 assignRole，混合提交两者都查 |
| `POST /admin/users/{userId}/email-change-code`<br>向新邮箱发码 | `emailCode`<br>`EmailDTO` | `AccountService.adminEmailCode`<br>User · Redis | `Void` | sys:user:update |
| `PUT /admin/users/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `UserService.changeStatus`<br>User · Role | `Void` | sys:user:update，最后管理员保护 |
| `DELETE /admin/users`<br>删除账号 | `delete`<br>`BatchIdsDTO` | `UserService.delete`<br>User · Role · OAuth · ArticleLike · Subscription · FriendLink · PageView · OperationLog · FileReference | `Void` | sys:user:delete，检查归属与最后管理员 |
| `GET /admin/users/{userId}/mobile-sessions`<br>查看手机会话 | `sessions`<br>— | `SessionService.mobileSessions`<br>Redis | `MobileSessionVO[]` | sys:user:update |
| `DELETE /admin/users/{userId}/mobile-sessions/{sessionId}`<br>撤销一台手机 | `revokeMobile`<br>— | `SessionService.revokeMobile`<br>Redis | `Void` | sys:user:update |
| `DELETE /admin/users/{userId}/sessions`<br>撤销全部会话 | `revokeAll`<br>— | `SessionService.revokeAll`<br>Redis | `Void` | sys:user:update |

<a id="adminrolecontroller"></a>

### 角色和授权

`com.xuan.controller.admin.AdminRoleController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#roles)

服务　`service.system.RoleService`　模型　`dto.system`、`vo.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/roles`<br>角色列表与用户选项 | `list`<br>`RoleQueryDTO` | `RoleService.list`<br>Role | `RoleSummaryVO[]` | sys:role:query |
| `GET /admin/roles/{roleId}`<br>查看单个角色及授权 | `detail`<br>— | `RoleService.detail`<br>Role | `RoleVO` | sys:role:query |
| `POST /admin/roles`<br>新增角色 | `create`<br>`RoleCreateDTO` | `RoleService.create`<br>Role | `RoleVO` | sys:role:create |
| `PATCH /admin/roles/{roleId}`<br>修改角色或授权 | `update`<br>`RolePatchDTO` | `RoleService.update`<br>Role · Permission · Menu | `RoleVO` | 按字段查 sys:role:update 或 grant，混合提交两者都查 |
| `PUT /admin/roles/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `RoleService.changeStatus`<br>Role | `Void` | sys:role:update |
| `DELETE /admin/roles`<br>删除自定义角色 | `delete`<br>`BatchIdsDTO` | `RoleService.delete`<br>Role · User | `Void` | sys:role:delete，仅自定义角色 |

<a id="adminpermissioncontroller"></a>

### 权限字典

`com.xuan.controller.admin.AdminPermissionController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#permissions)

服务　`service.system.PermissionService`　模型　`dto.system`、`vo.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/permissions`<br>列表或指定权限 | `list`<br>`PermissionQueryDTO` | `PermissionService.list`<br>Permission | `PermissionVO[]` | sys:permission:query |
| `POST /admin/permissions`<br>新增 | `create`<br>`PermissionCreateDTO` | `PermissionService.create`<br>Permission | `PermissionVO` | sys:permission:create |
| `PUT /admin/permissions/{permissionId}`<br>编辑 | `update`<br>`PermissionUpdateDTO` | `PermissionService.update`<br>Permission | `PermissionVO` | sys:permission:update |
| `PUT /admin/permissions/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `PermissionService.changeStatus`<br>Permission · Role | `Void` | sys:permission:update |
| `DELETE /admin/permissions`<br>删除 | `delete`<br>`BatchIdsDTO` | `PermissionService.delete`<br>Permission · Menu · Role | `Void` | sys:permission:delete |

<a id="adminmenucontroller"></a>

### 菜单节点

`com.xuan.controller.admin.AdminMenuController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#menus)

服务　`service.system.MenuService`　模型　`vo.system`、`dto.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/menus`<br>整棵树或指定节点 | `tree`<br>`id` | `MenuService.tree`<br>Menu | `MenuNodeVO[]` | sys:menu:query |
| `POST /admin/menus`<br>新增节点 | `create`<br>`MenuCreateDTO` | `MenuService.create`<br>Menu · Permission | `MenuVO` | sys:menu:create |
| `PUT /admin/menus/{menuId}`<br>编辑节点 | `update`<br>`MenuUpdateDTO` | `MenuService.update`<br>Menu · Permission | `MenuVO` | sys:menu:update |
| `PUT /admin/menus/status`<br>批量启停 | `changeStatus`<br>`BinaryStatusDTO` | `MenuService.changeStatus`<br>Menu | `Void` | sys:menu:update |
| `PUT /admin/menus/order`<br>同级排序 | `reorder`<br>`MenuOrderDTO` | `MenuService.reorder`<br>Menu | `Void` | sys:menu:update，同一父级 |
| `DELETE /admin/menus`<br>删除叶子节点 | `delete`<br>`BatchIdsDTO` | `MenuService.delete`<br>Menu · Role | `Void` | sys:menu:delete，仅叶子 |

<a id="adminlogcontroller"></a>

### 审计记录

`com.xuan.controller.admin.AdminLogController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SYSTEM.md#logs)

服务　`service.system.OperationLogService`　模型　`vo.system`、`dto.system`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/logs/types`<br>筛选项 | `types`<br>— | `OperationLogService.types`<br>枚举 | `LogTypeVO[]` | sys:log:query ALL |
| `GET /admin/logs`<br>查询日志 | `list`<br>`LogQueryDTO` | `OperationLogService.list`<br>OperationLog | `Page<LogVO>` | sys:log:query ALL |
| `GET /admin/logs/{logId}`<br>查看参数 | `detail`<br>— | `OperationLogService.detail`<br>OperationLog | `LogDetailVO` | sys:log:query ALL |
| `DELETE /admin/logs`<br>清理指定记录 | `delete`<br>`BatchIdsDTO` | `OperationLogService.delete`<br>OperationLog | `Void` | sys:log:delete ALL |
