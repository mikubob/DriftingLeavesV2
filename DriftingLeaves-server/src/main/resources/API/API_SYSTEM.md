# 用户、授权和审计

[总览](API.md) · [用户与设备](#users) · [角色](#roles) · [权限](#permissions) · [菜单](#menus) · [日志](#logs)

本页仅供后台。用户、角色、权限、菜单、日志分别用 `sys:user`、`sys:role`、`sys:permission`、`sys:menu`、`sys:log` 权限组。见[操作约定](API.md#forms)。

<a id="users"></a>

## 用户与设备

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 列表或指定账号 | `GET /admin/users` | 分页，`id?, keyword?, roleId?, status?` | `Page<UserRow>` |
| 新增账号 | `POST /admin/users` | `username, password, nickname, email?, avatar?, intro?, status?, roleIds?` | 201 · `UserRow` |
| 保存资料、状态或角色 | `PATCH /admin/users/{userId}` | `nickname?, email?, emailCode?, avatar?, intro?, status?, roleIds?` | `UserRow` |
| 向新邮箱发码 | `POST /admin/users/{userId}/email-change-code` | `email` | `null` |
| 批量启停 | `PUT /admin/users/status` | `ids, status` | `null` |
| 删除账号 | `DELETE /admin/users` | `ids` | `null` |
| 查看手机会话 | `GET /admin/users/{userId}/mobile-sessions` | — | `{sessionId,authenticatedAt,expiresAt}[]` |
| 撤销一台手机 | `DELETE /admin/users/{userId}/mobile-sessions/{sessionId}` | — | `null` |
| 撤销全部会话 | `DELETE /admin/users/{userId}/sessions` | — | `null` |

`UserRow` 为 [User](API_ACCESS.md#login) 加 `roleIds, roles, lastLoginIp, lastLoginLocation`。角色摘要含 `roleId, roleCode, roleName, status`。关键词匹配用户名、昵称或邮箱。`sessionId` 是不可用于登录的会话摘要，设备管理查 `sys:user:update`，撤销全部同时退出网页和手机。

- 后台新增默认启用、无角色。换绑邮箱遵循[本人换绑规则](API_ACCESS.md#profile)。`roleIds` 最多 100 个不同的启用角色 ID，完整替换，空数组清空。例如 `{"roleIds":["2","3"],"status":1}` 表示同时启用账号并授予当前库中 ID 为 2、3 的角色。改角色查 `assignRole`，同时改资料或状态还查 `update`。创建并分配角色需 `create` 和 `assignRole`。任一项无权则整次失败。
- 删除前检查文章、文件、评论和留言，有归属记录返回 409。删除同时撤销会话，清除授权关系、平台绑定、点赞和订阅，解除友链绑定，保留浏览与审计历史，清空其中的用户关联。

<a id="roles"></a>

## 角色与授权

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 角色列表与用户选项 | `GET /admin/roles` | `keyword?, status?` | `RoleSummary[]` |
| 查看单个角色及授权 | `GET /admin/roles/{roleId}` | — | `Role` |
| 新增角色 | `POST /admin/roles` | `roleCode, roleName, description?, dataScope?, status?` | 201 · `Role` |
| 修改角色或授权 | `PATCH /admin/roles/{roleId}` | `roleName?, description?, dataScope?, status?, permissionIds?, menuIds?` | `Role` |
| 批量启停 | `PUT /admin/roles/status` | `ids, status` | `null` |
| 删除自定义角色 | `DELETE /admin/roles` | `ids` | `null` |

`RoleSummary` 含创建字段、`roleId` 和维护时间。用户选角色只读摘要。打开授权页时按 ID 取 `Role`，另含 `permissionIds, menuIds`。新角色默认启用、`SELF`、无授权。角色码以小写字母开头，只含小写字母、数字和下划线，最多 64 字符，创建后固定。

改资料、范围或状态查 `update`，改授权查 `grant`，一起提交须同时满足。只改资料时省略两组 ID，保留授权。授权时两组一起完整替换，各最多 1000 个不同的启用项。可以只授予接口权限，选页面或按钮须有对应权限，自动补齐启用的祖先菜单。

**示例**　为自定义角色 8 同时设置本人范围和权限，不授予菜单。ID 来自当前数据库。

```http
PATCH /api/admin/roles/8 HTTP/1.1
Content-Type: application/json
X-Expected-User-Id: 1

{"dataScope":"SELF","permissionIds":["1","10","11"],"menuIds":[]}
```

**范围计算**　仅启用的账号、角色和权限生效。先按权限码合并各角色授权，同一权限有 `ALL` 即覆盖 `SELF`。需要多项权限时取各项范围的交集。例如文章更新为 `ALL`、发布为 `SELF` 时，只能发布自己的文章。本人接口始终只操作本人。

**防止越权和失去管理入口**　[内置角色](API_ACCESS.md#roles)和固定权限码不可删除。账号、角色和权限变更按整批最终状态检查。至少一个启用账号须绑定启用且范围为 `ALL` 的 `admin` 角色，否则返回 `409 LAST_ADMIN`。该角色必须保留后台入口、用户查询与创建、用户更新与分配角色、角色授权，以及角色、菜单、权限字典的增删改查。删除自定义角色清除关联，停用仅暂停授权。授权变更后同步失效相关授权缓存和会话，不能沿用旧权限。

<a id="permissions"></a>

## 权限字典

**已接入 B01**　管理网页与 Android 共用以下操作。先校验 `admin:access`，再校验 `sys:permission` 下的 `query`、`create`、`update` 或 `delete`。批量启停使用 `update`。写请求均需 `X-Expected-User-Id`。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 列表或指定权限 | `GET /admin/permissions` | `id?, keyword?, module?, status?` | `Permission[]` |
| 新增 | `POST /admin/permissions` | `permissionCode, permissionName, module, description, status` | 201 · `Permission` |
| 编辑 | `PUT /admin/permissions/{permissionId}` | 创建字段去掉 `permissionCode` | `Permission` |
| 批量启停 | `PUT /admin/permissions/status` | `ids, status` | `null` |
| 删除 | `DELETE /admin/permissions` | `ids` | `null` |

`Permission` 含创建字段、字符串 `permissionId` 及 UTC 毫秒时间 `createTime, updateTime`。按 ID 升序返回数组。`keyword` 去首尾空白后为 1～100 字符，按权限码或名称做字面包含匹配，`module` 和 `status` 精确筛选。条件同时生效，无匹配返回 `[]`。

- `permissionCode` 区分大小写，最多 100 字符，格式为 `admin:access` 或 `模块:资源:操作`。三段均以小写英文字母开头，允许小写字母、数字和下划线，资源和操作中还允许大写字母，如 `sys:user:assignRole`。重复返回 `409 UNIQUE_CONFLICT`。新增不自动授予角色或开放接口，编辑时禁止提交权限码。
- 新增和编辑均需提交 `permissionName, module, description, status`。名称去首尾空白后为 1～64 字符。模块为小写字母开头的 1～32 位小写字母、数字或下划线。说明最多 255 字符，传 `null` 或空白文本可清空。状态为整数 0 或 1。
- 批量启停用 `{"ids":["7","12"],"status":0}`，删除用 `?ids=7` 或 `?ids=7,12`。每次 1～100 个不同的正整数 ID，目标缺失返回 404。按[初始化脚本](../sql/drifting_leaves_v2.sql)预置码保护固定权限，固定权限或仍被任一菜单引用的权限拒删并返回 409。允许删除时清除所有角色关联。
- 整批写入遵守[最后管理员保护](#roles)。启停或删除使有效授权发生变化时，提交后相关账号所有终端须重新登录。仅改资料、重复设置相同状态或事务回滚均保留会话。

<a id="menus"></a>

## 菜单树

**已接入 B02**　管理网页与 Android 共用以下操作。先检查 `admin:access`，再检查 `sys:menu` 下的 `query`、`create`、`update` 或 `delete`。启停和排序使用 `update`，所有写请求均需 `X-Expected-User-Id`。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 整棵树或指定节点 | `GET /admin/menus` | `id?` | `MenuNode[]` |
| 新增节点 | `POST /admin/menus` | `MenuForm` | 201 · `Menu` |
| 编辑节点 | `PUT /admin/menus/{menuId}` | `MenuForm` 去掉 `menuCode` | `Menu` |
| 批量启停 | `PUT /admin/menus/status` | `ids, status` | `null` |
| 同级排序 | `PUT /admin/menus/order` | `parentId, ids` | `null` |
| 删除叶子节点 | `DELETE /admin/menus` | `ids` | `null` |

`MenuForm` 含 `parentId, menuCode, menuName, menuType, routeName, path, component, icon, permissionId, sortOrder, isVisible, keepAlive, status`。`Menu` 增加 `menuId` 和维护时间。只有树节点 `MenuNode` 另含 `permissionCode, children`。根级 `parentId=null`，不适用项填 `null`。

- **查询**　维护树包含隐藏、停用节点和停用权限的编码，同级按 `sortOrder`、ID 升序。指定 `id` 时仅返回该节点，保留原 `parentId`，`children=[]`。无匹配返回 `[]`。后台 `GET /me` 只返回账号获准的树，停用上级隐藏整个分支。菜单修改后重新读取即可，独立接口授权和会话不变。
- **表单**　新增、编辑均须提交完整资料，编辑禁止提交 `menuCode`。编码为 1～64 位英文字母、数字、冒号、下划线或连字符。名称去首尾空白后为 1～64 字符。`sortOrder` 为 32 位有符号整数，三个开关均为整数 0 或 1。编码、路由名和路径各自唯一，冲突返回 `409 UNIQUE_CONFLICT`。
- **节点**　目录 D 和页面 M 可放根级或目录下，均需路由名、路径和组件。目录不绑权限，组件为 `Layout`。页面和按钮 B 须引用已有权限，只有页面可缓存。按钮只能挂在页面下，`isVisible=0`，`routeName, path, component` 均传 `null`。禁止成环或改变类型后留下不合法的子节点。
- **路由**　路由名以英文字母开头，仅含英文字母、数字和下划线，最长 64 字符。路径以单个 `/` 开头，后续只允许英文字母、数字、斜杠、下划线和连字符，最长 255 字符。页面组件和非空图标使用 [MenuServiceImpl](../../java/com/xuan/service/system/impl/MenuServiceImpl.java) 中的注册键。
- **排序**　从未筛选的维护树取得完整同级 ID，包含隐藏和停用节点。根级示例 `{"parentId":null,"ids":["200","100","300","400","500"]}`。子级用字符串父节点 ID。重排从 0 开始，无 100 项上限。漏项、重复或混入其他层级返回 400，整组不变。
- **启停与删除**　每批 1～100 个不同 ID，缺失目标返回 404。删除前整批必须都是叶子，父子一起提交也会返回 409。成功后清理全部角色对所删菜单的关联，保留权限字典及角色权限关系。

<a id="logs"></a>

## 操作日志

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 筛选项 | `GET /admin/logs/types` | — | `{code,label}[]` |
| 查询日志 | `GET /admin/logs` | 分页，`userId?, targetId?, operationType?, operationTarget?, result?, begin?, end?` | `Page<Log>` |
| 查看参数 | `GET /admin/logs/{logId}` | — | `Log` 去掉 `selectedCount`，增加 `operationData` |
| 清理指定记录 | `DELETE /admin/logs` | `ids` | `null` |

需对应 `ALL` 权限。`Log` 含 `logId, userId, operationType, operationTarget, targetId, permissionCode, selectedCount, result, errorMessage, ipAddress, operationTime`。结果 1 成功、0 失败。批量详情保留目标 ID 和数量，清理也留痕。日志异步写入，失败不改变业务结果。只记允许展示的参数，排除密码、凭据、验证码、密钥和文件内容。
