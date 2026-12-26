# 用户、授权和审计

[总览](API.md) · [用户与设备](#users) · [角色](#roles) · [权限](#permissions) · [菜单](#menus) · [日志](#logs)

本页仅供后台。用户、角色、权限、菜单、日志分别用 `sys:user`、`sys:role`、`sys:permission`、`sys:menu`、`sys:log` 权限组。见[操作约定](API.md#forms)。

<a id="users"></a>

## 用户与设备

**已接入 B04 和 B05**　下表前六项已开放，设备管理仍在规划中。管理网页 Cookie 与 Android Bearer 先查 `admin:access`，再查 `sys:user` 操作权限。查询、新增、发码分别要求 `query`、`create`、`update`。写请求带 `X-Expected-User-Id`。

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

- **筛选与回显**　按账号 ID 升序分页，所有条件同时生效。关键词去首尾空白后为 1～100 字符，按字面包含匹配，`%` 和 `_` 无通配含义。按角色筛选仍回显所有已分配角色，含停用项，两个数组按角色 ID 升序。无匹配返回空页。
- **新增**　用户名和密码沿用[登录规则](API_ACCESS.md#login)，密码保留首尾空白。默认启用、无角色，不使用注册默认角色。新增可直接填写邮箱，无需换绑码。用户名或邮箱重复返回 `409 UNIQUE_CONFLICT`。账号资料与站长名片独立。
- **修改**　至少提交一项。拒绝主键、用户名、密码及其他未声明字段。昵称去首尾空白后 1～64 字，简介最多 500 字，头像使用[展示图或 HTTP(S) 外链](API_MEDIA.md#files)。头像、简介传 `null` 或空白清空。状态为整数 0 或 1。省略字段保留原值。
- **角色与权限**　`roleIds` 只接受 0～100 个不同的正整数 ID 字符串，全量替换，`[]` 清空。目标账号或角色不存在返回 404，角色停用返回 400。只要提交数组就查 `assignRole`，包括新增、空数组和原值。PATCH 提交资料、换绑或状态查 `update`，混合提交同时查两项。无权时整次失败。
- **换绑**　首次补绑也需验证。邮箱去首尾空白并转小写，只改大小写无需验证码。已有邮箱不能清空。对原邮箱申请发码或单独提交 `emailCode` 返回 400。新邮箱发码只传 `email`，两端共用后台换绑用途。六位字符串码绑定操作者、目标和新地址，5 分钟内一次有效。缺失或无效返回 `400 EMAIL_CODE_INVALID`。邮件发送失败保留原码。换绑与旧地址的[订阅失效](API_BLOG.md#subscription)同事务提交，已消费的验证码不会随数据库回滚恢复。
- **生效**　遵守[最后管理员保护](#roles)。账号状态变化或启用账号的有效角色集合改变，提交后注销该账号全部终端。只改资料、换绑邮箱、调整角色顺序或移除已停用角色不注销。
- **批量启停与删除**　启停查 `sys:user:update`，提交 `{"ids":["7","12"],"status":0}`，状态只接受整数 0 或 1。删除查 `sys:user:delete`，使用查询串 `?ids=7` 或 `?ids=7,12`。每批 1～100 个不同的正整数十进制字符串 ID。目标缺失返回 404。两项均可包含本人，按整批最终授权检查[最后管理员](#roles)，任一失败整批回滚。成功返回 200、`data=null`，仅实际变更状态或被删除的账号在提交后注销所有终端。启停保留资料、角色、内容和其他关联。
- **物理删除**　任一目标仍有文章（含草稿和回收站）、上传文件、评论、留言或两类回复，均返回 `409 CONFLICT`，不区分审核状态和公开范围。删除账号一并清除其角色关联、第三方绑定、点赞、订阅、友链申请次数和头像引用。友链仅解绑。原图、其他引用和待重试的文件清理任务保留。
- **历史记录**　浏览及审计历史只清空对应 `user_id`，保留访客、目标 ID 和操作快照。在途浏览与异步审计按落库时账号是否存在决定关联。自删时快照中用 `operatorId` 标明操作者，仍保留目标列表和数量。

<a id="roles"></a>

## 角色与授权

**已接入 B03**　管理网页和 Android 先校验 `admin:access`，再校验 `sys:role` 下对应权限。列表和详情用 `query`，创建用 `create`，批量启停用 `update`，删除用 `delete`。PATCH 按提交的字段鉴权。写请求均需 `X-Expected-User-Id`。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 角色列表与用户选项 | `GET /admin/roles` | `keyword?, status?` | `RoleSummary[]` |
| 查看单个角色及授权 | `GET /admin/roles/{roleId}` | — | `Role` |
| 新增角色 | `POST /admin/roles` | `roleCode, roleName, description?, dataScope?, status?` | 201 · `Role` |
| 修改角色或授权 | `PATCH /admin/roles/{roleId}` | `roleName?, description?, dataScope?, status?, permissionIds?, menuIds?` | `Role` |
| 批量启停 | `PUT /admin/roles/status` | `ids, status` | `null` |
| 删除角色 | `DELETE /admin/roles` | `ids` | `null` |

- **列表与详情**　`RoleSummary` 含创建字段、字符串 `roleId` 及 UTC 毫秒时间 `createTime, updateTime`。列表按 ID 升序，无匹配返回 `[]`。`keyword` 去首尾空白后为 1～64 字符，按角色码或名称字面包含匹配，与 `status` 同时生效。单条 `Role` 另含按 ID 升序排列的字符串数组 `permissionIds, menuIds`，回显已保存的关联，包括后来停用的项。
- **新增**　角色码以小写英文字母开头，只含小写英文字母、数字和下划线，最多 64 字符，重复返回 `409 UNIQUE_CONFLICT`。名称去首尾空白后为 1～64 字符，说明最多 255 字符。范围为 `SELF` 或 `ALL`，状态为整数 0 或 1。默认启用、`SELF`、无授权，不接受授权数组。
- **部分更新**　至少提交一项，禁止提交角色码、主键及未声明字段。资料、范围或状态查 `update`，授权查 `grant`，混合提交须同时满足。省略字段保留原值，说明传 `null` 或空白文本清空。只改资料时省略两组 ID，只改授权时仅传两组 ID。
- **全量授权**　两个数组必须同时提交，各最多 1000 个不同的启用项。空数组清空对应关系，允许只授接口权限。选择页面或按钮须在本次 `permissionIds` 中显式包含所需权限，包括上级页面的权限。服务端仅补齐启用的祖先菜单，补齐后仍受数量限制。关联目标缺失返回 404，停用、缺少依赖权限或父子类型错误返回 400，父链成环返回 409。任一项失败整次回滚。
- **启停与删除**　每批 1～100 个不同 ID，任一角色不存在返回 404。停用保留全部关联。删除清理用户角色、角色权限、角色菜单关系，保留用户、权限和菜单。仅改名称或说明、重复保存相同范围、状态或授权集合，以及停用期间单独调整授权和范围均保留会话。重新启用、停用、删除启用角色或改变启用角色的范围和授权时，提交后注销相关账号的全部终端。

**示例**　为角色 8 同时设置本人范围和权限，不授予菜单。ID 来自当前数据库。

```http
PATCH /api/admin/roles/8 HTTP/1.1
Content-Type: application/json
X-Expected-User-Id: 1

{"dataScope":"SELF","permissionIds":["1","10","11"],"menuIds":[]}
```

**范围计算**　仅启用的账号、角色和权限生效。先按权限码合并各角色授权，同一权限有 `ALL` 即覆盖 `SELF`。需要多项权限时取各项范围的交集。例如文章更新为 `ALL`、发布为 `SELF` 时，只能发布自己的文章。本人接口始终只操作本人。

**最后管理员保护**　B01～B05 授权写入先按[后端清单](../../../../../docs/architecture/storage.md#authorization-policy)锁定 18 个恢复必需权限，任一字典行缺失即拒绝。账号、角色、权限变更后按整批最终状态检查。至少一个启用账号须经启用角色对每项必需权限取得 `ALL`，可合并同账号的多个角色。必需项仍停用、跨账号拼接才能凑齐或无人满足时回滚，返回 `409 LAST_ADMIN`。角色名和主键均无特权。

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
- 批量启停用 `{"ids":["7","12"],"status":0}`，删除用 `?ids=7` 或 `?ids=7,12`。每次 1～100 个不同的正整数 ID，目标缺失返回 404。后端按权限码保护 86 个内置项。删除其中 18 个恢复必需项返回 `409 LAST_ADMIN`，删除其余内置项或任何菜单仍引用的权限返回 409。扩展权限不会自动加入保护清单，允许删除时清除所有角色关联。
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
