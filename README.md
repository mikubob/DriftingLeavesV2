# DriftingLeavesBackend

[API 总览](docs/api/API.md) · [架构导航](docs/architecture/README.md) · [离线检索](docs/architecture/index.html)

项目使用 Java 21、Maven 和 Spring Boot 4.1.2。默认启动无需数据库或 Redis。

- `DriftingLeaves-common` 提供注解、常量、枚举、异常、响应封装和公共工具。`com.xuan.utils` 统一放在此模块，包括 ID、邮箱、网址、LIKE 转义、Markdown、音频格式和 IP 归属地处理。
- `DriftingLeaves-domain` 按 `dto`、`entity`、`model`、`vo` 存放请求、表实体、内部模型和响应。授权快照、音频标签、统计区间和事务事件都在 `model.<业务>`。
- `DriftingLeaves-server` 提供应用入口、Controller、Service、Mapper 和框架接入。鉴权在 `security`，上传请求在 `handler`，外部服务和音频标签解析在 `integration`，文件与音乐业务在 `service.media`。

server 依赖 domain 和 common。domain 复用 common 的注解、枚举和工具。表实体与 Mapper 按业务对应，详见[包树与类清单](docs/architecture/packages.md)。

分类、标签的入口在 `controller.admin`，标签分页直接复用 `dto.KeywordPageQueryDTO`，其他表单与响应在 `dto`、`vo.article`。`dto.BatchIdsDTO` 限制批量操作数量，完整排序使用 `dto.IdListDTO`。测试按被测包组织，整体验证保留在根包的 `InfrastructureTest`。

## Service 组织方式

业务接口放在 `com.xuan.service.<业务包>`，实现放在对应的 `impl` 子包。Controller、切面、WebSocket 和其他服务均注入接口。例如 `AuthController` 依赖 `IAuthService`，登录逻辑在 `auth.impl.AuthServiceImpl`。可通过[服务接口与实现类对照表](docs/architecture/packages.md#services)直接打开源码。

## 构建和启动

在项目根目录执行以下命令。第一条命令会运行回归测试，通过后生成可执行 JAR。

```powershell
mvn verify
java -jar DriftingLeaves-server/target/DriftingLeaves-server-0.0.1-SNAPSHOT.jar
```

也可以在 IDE 中导入根目录的 `pom.xml`，运行 `com.xuan.DriftingLeavesApplication`。

默认端口为 5922。如需修改，可在启动前设置环境变量 `$env:SERVER_PORT = "8080"`。

[API 契约](docs/api/API.md)和[空库初始化脚本](db/init/drifting_leaves_v2.sql)独立维护。Maven 只在测试时将脚本复制到测试类路径的 `sql/` 下。运行包包含 Mapper XML、Lua 脚本和离线 IP 库。

## 接口地址

HTTP 和 WebSocket 共用 `/api` 前缀。前端 HTTP 客户端使用 `baseURL: '/api'`，业务方法只传 `/site` 等相对路径。开发代理应把 `/api` 原样转发到 `http://127.0.0.1:5922`，并开启 WebSocket 转发。

`GET /api/health` 检查应用能否响应 HTTP，正常返回 `data.status="UP"`。此检查不访问 MySQL 或 Redis。

### 验证码、登录和本人账号

[登录与会话](docs/api/API_ACCESS.md#login)、[本人资料与密码](docs/api/API_ACCESS.md#profile)和[第三方账号](docs/api/API_ACCESS.md#oauth)需要 MySQL 和 Redis。注册仅可申请验证码，创建账号接口尚未开放。

| 请求 | 用法 |
| --- | --- |
| `GET /api/auth/captcha?type=image` | 返回 `captchaId`、`expiresIn` 和 PNG 的 `imageBase64`。改为 `type=math` 获取前台发言用的 `question` |
| `POST /api/auth/email-codes` | JSON 提交 `email, purpose`。博客注册用 `REGISTER`，登录用 `LOGIN` |
| `POST /api/auth/login` | JSON 提交 `username, password` 或 `email, emailCode`。返回 `expiresIn, account`，仅手机另含 `token` |
| `GET /api/me` | 恢复本人的资料、角色码、权限码、逐项数据范围和菜单树。博客的菜单为空数组 |
| `POST /api/auth/logout` | 携带当前会话和 `X-Expected-User-Id`，仅退出当前会话，网页同时清除对应 Cookie |

发码和登录各自先获取一张新图，提交时在请求头传 `X-Captcha-Id` 和 `X-Captcha-Code`。图形码为六位数字，图形和数学题均有效 120 秒，校验一次失效。邮件码为六位数字，按去首尾空白、忽略大小写的邮箱区分注册、博客登录、后台登录，5 分钟内一次有效。管理网页与 Android 共用后台邮件码。错误登录凭据返回 `401 AUTH_FAILED`。

邮件码由 `lua/consume-code.lua` 原子比对并删除，错误的答案不会删除补发的新码。Redis 令牌桶按 IP 分别限制取图、发码和登录，容量及每分钟补充量依次为 30、6、15。单邮箱每分钟补充 3 次发码、10 次登录邮件码校验额度。超限返回 429 和 `Retry-After`。

#### 个人中心与网页授权

三端共用 [本人资料与密码](docs/api/API_ACCESS.md#profile)和[绑定查询、解绑](docs/api/API_ACCESS.md#oauth)。写操作须携带 `X-Expected-User-Id`。换绑验证新邮箱并终止旧订阅。密码变更和解绑提交后需重新登录。绑定、解绑和密码操作的认证窗口为当前终端签发后的 5 分钟。

GitHub、Gitee、QQ 默认关闭。启用前完成以下配置，密钥只交给服务端。

1. 设置 `OAUTH_CALLBACK_BASE_URL` 为浏览器实际访问的 HTTPS API 基址，末尾不含 `/api`。例如 `https://api.example.test`。在各平台登记该基址加 `/api/auth/oauth/{source}/callback`，平台编码为 `GITHUB`、`GITEE` 或 `QQ`。
2. 按平台设置 `OAUTH_<平台>_CLIENT_ID`、`OAUTH_<平台>_CLIENT_SECRET` 和 `OAUTH_<平台>_ENABLED=true`。每个平台只接一个应用。停用前确认用户仍有其他登录方式。
3. 两站使用同一个 API 主机发起授权、接收回调并兑换。网页与 API 需同站且启用凭据。完成页位于各自站点基址下的 `/oauth/complete`，读取片段后及时清除。反向代理和监控须排除回调查询串、跳转地址、Cookie 与平台传输内容。
4. 回调只使用独立的短期 Lax Cookie 验证浏览器。正式会话保持 Strict。原网页须在 60 秒内兑换，绑定时仍需原会话。未绑定不会自动创建账号。测试使用离线平台替身。

#### SMTP 配置

启动前设置以下环境变量。未配置时仍可启动和使用密码登录，发码时邮件服务未配置或拒绝受理返回 503。不要将 SMTP 凭据写入仓库。

| 变量 | 说明 |
| --- | --- |
| `MAIL_HOST`、`MAIL_PORT` | SMTP 地址和端口，端口默认 587 |
| `MAIL_USERNAME`、`MAIL_PASSWORD` | SMTP 用户名和授权凭据，`MAIL_AUTH` 默认 `true` |
| `MAIL_FROM` | 发件地址，默认与用户名相同 |
| `MAIL_STARTTLS`、`MAIL_SSL` | 默认要求 STARTTLS。使用隐式 TLS 时设置 `MAIL_PORT=465`、`MAIL_STARTTLS=false`、`MAIL_SSL=true` |

<a id="taxonomy"></a>

### 分类与标签管理

分类的根路径为 `/api/admin/categories`，标签为 `/api/admin/tags`。表中后缀接在对应的根路径之后。请求需要后台入口权限及相应操作权限。

| 操作 | 分类 | 标签 |
| --- | --- | --- |
| 分页查询 | GET 根路径 | GET 根路径 |
| 查询详情 | `GET /detail/{categoryId}` | `GET /detail/{tagId}` |
| 新增 | `POST /add` | `POST /add` |
| 修改 | `PUT /update/{categoryId}` | `PUT /update/{tagId}` |
| 批量删除 | `POST /BatchDelete` | `POST /BatchDelete` |
| 批量显隐 | `PUT /BatchUpdateStatus` | — |
| 读取排序 | `GET /sort-order` | — |
| 保存排序 | `PUT /BatchUpdateSortOrder` | — |

分类保存完整顺序时，即使相对位置没变，也会从 0 连续编号。批量删除分类或标签时，若其他请求抢先删除了部分目标，本次删除和文章关联变更一起回滚。详见[分类和标签管理](docs/api/API_ADMIN.md)。

### 权限字典

[权限字典接口](docs/api/API_SYSTEM.md#permissions)共用 `/api/admin/permissions`。管理网页和 Android 均须有 `admin:access` 及对应的 `sys:permission:*` 具体权限。写入需传 `X-Expected-User-Id`。

| 请求 | 用法 |
| --- | --- |
| GET 根路径 | 可按 `id, keyword, module, status` 筛选，始终返回数组 |
| POST 根路径 | 提交 `permissionCode, permissionName, module, description, status`，201 返回新记录，不自动授权 |
| `PUT /{permissionId}` | 完整提交除权限码外的四项，说明传 `null` 清空 |
| `PUT /status` | 批量启停，提交 `{"ids":["7","12"],"status":0}` |
| DELETE 根路径 | 查询串传 `?ids=7` 或 `?ids=7,12`，受保护权限及菜单引用项不可删 |

后端按[权限码清单](docs/architecture/storage.md#authorization-policy)保护 86 个内置权限，其中 18 个用于恢复管理。删除恢复必需项或使最后一个管理账号失去完整授权会返回 `409 LAST_ADMIN`。

### 菜单树与同级排序

[菜单接口](docs/api/API_SYSTEM.md#menus)共用 `/api/admin/menus`。管理网页 Cookie 和 Android Bearer 均需 `admin:access` 及对应的 `sys:menu:*` 权限。写入需传 `X-Expected-User-Id`。

| 请求 | 用法 |
| --- | --- |
| GET 根路径 | 读取含隐藏、停用项的维护树。`?id=7` 返回单个节点组成的数组，无匹配时返回 `[]` |
| POST 根路径 | 完整提交 `MenuForm`，201 返回新增菜单，不自动分配角色 |
| `PUT /{menuId}` | 完整提交除 `menuCode` 外的字段，包含 `status`，不适用的字段传 `null` |
| `PUT /status` | 用 `{"ids":["7","12"],"status":0}` 批量停用 |
| `PUT /order` | 用 `{"parentId":null,"ids":["12","7"]}` 重排根级，子级传父节点 ID。整组从 0 重排，可超过 100 项 |
| DELETE 根路径 | `?ids=7,12` 仅删叶子，同步清除角色菜单关联 |

启停和删除每批 1～100 个不同 ID。菜单变更后用 `GET /api/me` 刷新当前账号的授权树。停用父级会隐藏整条分支，保留独立的操作授权和登录会话。

### 角色与权限分配

[角色接口](docs/api/API_SYSTEM.md#roles)共用 `/api/admin/roles`。管理网页 Cookie 和 Android Bearer 均须具有 `admin:access` 和相应的 `sys:role:*` 权限。写请求传 `X-Expected-User-Id`。

| 请求 | 用法 |
| --- | --- |
| GET 根路径 | 按 `keyword, status` 筛选，返回角色摘要数组 |
| `GET /{roleId}` | 读取单个角色及保存的 `permissionIds, menuIds` |
| POST 根路径 | 提交 `roleCode, roleName`，可选说明、数据范围和状态，201 返回默认无授权的角色 |
| `PATCH /{roleId}` | 只提交要改的字段。资料、范围和状态查 `update`，授权查 `grant`，混合提交两者都查 |
| `PUT /status` | 用 `{"ids":["7","12"],"status":0}` 停用，保留关联 |
| DELETE 根路径 | `?ids=7,12` 删除角色，清理账号、权限和菜单关联 |

授权时一起提交两个完整数组，各最多 1000 个不同的启用项。支持只授接口权限。选择按钮时还要显式授予上级页面所需权限，服务端补齐启用的祖先菜单。启停和删除每批 1～100 个不同 ID。所有角色适用相同规则，最后管理员保护失败返回 `409 LAST_ADMIN`。

### 账号与设备管理

[账号与设备接口](docs/api/API_SYSTEM.md#users)共用 `/api/admin/users`，支持管理网页 Cookie 和 Android Bearer。先检查 `admin:access`，再检查下表的 `sys:user` 操作权限。写请求带 `X-Expected-User-Id`。

| 请求 | 权限和行为 |
| --- | --- |
| GET 根路径 | `query`。按 `id, keyword, roleId, status` 分页筛选，从 `data.records` 取账号和全部角色 |
| POST 根路径 | `create`。默认启用、无角色，传 `roleIds` 另查 `assignRole`，201 返回账号 |
| `PATCH /{userId}` | 资料和单条状态查 `update`，完整角色集合查 `assignRole`。混合提交同时查两项 |
| `POST /{userId}/email-change-code` | `update`。只提交新邮箱 `email`，成功后在 PATCH 中提交 `email, emailCode` |
| `PUT /status` | `update`。例如 `{"ids":["7","12"],"status":0}` 批量停用，`1` 启用 |
| DELETE 根路径 | `delete`。用 `?ids=7` 或 `?ids=7,12` 物理删除 |
| `GET /{userId}/mobile-sessions` | `update`。返回有效手机会话摘要数组，含 `sessionId, authenticatedAt, expiresAt` |
| `DELETE /{userId}/mobile-sessions/{sessionId}` | `update`。只撤销该账号的指定手机会话 |
| `DELETE /{userId}/sessions` | `update`。退出该账号的管理网页、博客网页及全部 Android 会话 |

角色数组省略时保留，传 `[]` 清空。换绑码 5 分钟内一次有效，限操作者、目标账号和新地址使用。邮件发送失败保留未过期旧码。换绑成功同时终止旧地址订阅。

批量操作每次 1～100 个不同 ID，成功返回 200、`data=null`。任一目标缺失返回 404。删除时仍有文章、上传文件、评论或留言（含回复）返回 `409 CONFLICT`。两项操作均保护最后管理员，违反时返回 `409 LAST_ADMIN`。整批失败不改数据、不撤销会话。

[设备管理](docs/api/API_SYSTEM.md#users)按后台入口和账号修改权限的交集限制范围，`SELF` 仅限本人。使用列表中的完整摘要指定会话，不能用摘要登录。两个 DELETE 均在提交后注销，成功返回 200、`data=null`。操作本人后可通过 `GET /api/me` 核对当前登录状态。

### 后台操作日志

[日志接口](docs/api/API_SYSTEM.md#logs)共用 `/api/admin/logs`。管理网页 Cookie 和 Android Bearer 都要求 `admin:access` 及相应操作权限，两者均须为 `ALL`。

| 方法与路径 | 权限 | 用途 |
| --- | --- | --- |
| `GET /api/admin/logs/types` | `sys:log:query` | 返回操作类型码和中文标签 |
| `GET /api/admin/logs` | `sys:log:query` | 按操作人、目标 ID、类型、目标、结果和本地时间范围分页，列表按有效的字符串 ID 数组统计选中数量 |
| `GET /api/admin/logs/{logId}` | `sys:log:query` | 查看允许展示的参数，批量目标和数量在 `operationData` 中 |
| `DELETE /api/admin/logs?ids=7,12` | `sys:log:delete` | 带 `X-Expected-User-Id`，一次清理 1～100 条指定日志，任一缺失整批保留 |

[日志详情](docs/api/API_SYSTEM.md#logs)按操作目标筛选表单和授权码，省略超出业务范围的状态值。清理本身也会异步记录，写审计失败不影响业务结果。

### 后台文件库与上传

[后台文件接口](docs/api/API_MEDIA.md#files)使用管理网页 Cookie 或 Android Bearer。需要 `admin:access`，再按各项权限核验上传者范围。上传、重新解析和删除都带 `X-Expected-User-Id`。

| 请求 | 权限 | 结果 |
| --- | --- | --- |
| `GET /api/admin/files` | `blog:file:query` | 按上传者范围分页，可传 `keyword, uploaderId, mimeType` |
| `GET /api/admin/files/{fileId}` | `blog:file:query` | 文件详情含最近的 `metadata`，未解析为空 |
| `POST /api/admin/files` | `blog:file:upload` | 带 `X-Expected-User-Id`，表单传单个 `file` 和可选 `usage, publicImage`，成功返回 201 |
| `GET /api/admin/files/{fileId}/content` | `blog:file:query` | 原文件预览，每次分段请求都带管理端凭据 |
| `GET /api/blog/display-images/{fileId}` | 匿名 | 仅公开图片，可用 HEAD 探测 |
| `POST /api/admin/files/{fileId}/reparse` | `blog:file:query` 和 `blog:file:upload` | 按权限范围交集重解析，返回最新默认值 |
| `DELETE /api/admin/files?ids=7,12` | `blog:file:delete` | 整批检查权限后逐项提交，按 `data.results` 确认每项状态 |

[文件存储服务](DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileStorageService.java)默认存入 `FILE_LOCAL_ROOT`，未设置时用运行账号主目录下的 `.drifting-leaves/files`。请使用应用独占的持久目录，勿映射为静态资源。配置 [OSS](#阿里云-oss) 后新上传改用云端。设置 `FILE_COMPRESS_IMAGES=true` 可尝试同格式重编码 PNG、JPEG，仅缩小时替换。WebP 解码后保留原图。

请求上限 129 MiB，图片 10 MiB、音频 128 MiB、歌词 1 MiB。公开图片显式传 `publicImage=1`。未配置 CDN 时展示图地址取 `BLOG_BASE_URL` 的来源加 `/api/blog/display-images/{fileId}`，部署时由博客域名转发 `/api`。受限文件 `url=null`。本站读取先核验范围，再处理单段 Range，详见[读取契约](docs/api/API_MEDIA.md#read)。

音频上传后查详情的 `metadata`。服务通过 jaudiotagger 读取临时副本，需预留并发解析所需的临时磁盘空间。标签失败仍可手填，重解析不改已保存曲目。封面和歌词存入受限分区，重解析保留旧附件，详情隐藏已删除的附件。

删除批次返回 200 时逐项看 `httpStatus`。允许删除正在使用的文件，头像、文章或曲目中的原地址可能失效。先删除本地文件或 OSS 对象，再用独立事务清除文件记录和原音频的解析结果。封面、歌词独立保留。

- 记录不存在或已被删除时，该项返回 404。对象已不存在但记录仍在时，继续清除记录。
- 存储删除失败返回 503，保留记录。数据库失败返回 500，实际文件可能已删除。两种情况都可按原 ID 重新发起删除，仍须通过权限检查。

### 站点、简历与友链后台

[站点与简历管理](docs/api/API_SITE.md) 共 30 个后台操作。管理网页用 Cookie，Android 用 Bearer，写入携带当前账号的 `X-Expected-User-Id`。所有操作都检查 `admin:access` 和相应业务权限。

| 入口 | 用途 | 权限组 |
| --- | --- | --- |
| `/api/admin/configs` | 读取或保存 `site`、`comment`、`message`。互动策略固定私有 | `blog:config` |
| `/api/admin/profile` | 维护唯一站长名片，公开邮箱与登录邮箱独立 | `site:ownerProfile`，要求 ALL |
| `/api/admin/socials`、`/api/admin/skills` | 管理显隐，未筛选列表提供完整顺序 | `home:social`、`cv:skill`，要求 ALL |
| `/api/admin/experiences` | 后台保留 Markdown，CV 只返回过滤后的 HTML | `cv:experience`，要求 ALL |
| `/api/admin/links` | 分页、审核、排序及账号绑定。公开友链和本人申请待接入 | `blog:link` |

经历与友链用 `GET …/order` 取完整顺序。四类列表排序都须提交全部 ID，包含隐藏、待审和下架项。图标键由 `app.icon-keys` 指定，部署时与前端注册表核对。展示图使用文件库的 `url` 或合规外链。删除使用中的文件后原地址会失效。

### 内容与订阅后台

[文章与订阅](docs/api/API_ADMIN.md)及[曲库](docs/api/API_MEDIA.md#music)共 19 个操作。管理网页用 Cookie，Android 用 Bearer，每个写请求都带 `X-Expected-User-Id`。先校验后台入口，再分别检查操作和数据范围。

| 入口 | 用法 |
| --- | --- |
| [邮件订阅](docs/api/API_ADMIN.md#subscriptions) `/api/admin/subscriptions` | 按 ID 查询仍返回分页。激活只接受启用账号当前邮箱的已验证记录，不代确认或重发确认信 |
| [文章和回收站](docs/api/API_ADMIN.md#articles) `/api/admin/articles` | 按作者限制范围。正文、标签和状态一起保存。首次发布且当时公开才在提交后投递通知，恢复统一为下架 |
| [后台预览](docs/api/API_MEDIA.md#read) `/api/admin/articles/{articleId}/files/{fileId}/content` | 同时核对作者、上传者、用途和实际引用，支持单段 Range |
| [曲库](docs/api/API_MEDIA.md#music) `/api/admin/music` | 全站权限。保存时合并解析结果和手动覆盖，显隐不刷新曲目资料。读取完整顺序须同时有查询和编辑权 |

后台保存的博客附件地址供后续公开接口使用。公开文章附件、歌单和播放、本人订阅及邮件票据均待接入。文章首发通知只包含标题和博客页面地址（博客基址下的 `/articles/{slug}`），邮件失败不回滚发布，也没有自动重试队列。

## 博客公开阅读

[文章列表、详情与导航](docs/api/API_BLOG.md#articles)已接入。`GET /api/blog/articles` 分页检索，`GET /api/blog/navigation` 返回展示分类和标签及其公开文章数。`GET /api/blog/articles/{slug}` 成功读取详情时原子增加一次阅读量。列表、导航、HEAD 探测和 [PV 采集](docs/api/API_STATS.md#views)不增加阅读量。

三个入口无需登录，跨域 GET 仅允许 `BLOG_BASE_URL` 的来源，沿用公开站点封禁和 `no-store`。归档、作者、排行与点赞仍在规划中。

[Markdown 处理](docs/architecture/blog.md#markdown)按用途区分。文章详情返回 `markdownContent` 原文、字数和阅读分钟数。留言与简历的展示 HTML 支持表格、只读任务状态和自动网页链接，留言禁止图片。文章附件只认封面及正文明确引用，裸写网址和代码示例不授予预览权限。

### 审核与工作台

[评论与留言审核](docs/api/API_ADMIN.md#review)和[工作台](docs/api/API_STATS.md#dashboard)共 11 项。管理网页使用管理站 Cookie 和合法来源，Android 使用 Bearer。写入携带 `X-Expected-User-Id`。撤权或换号后先重新读取账号。

| 入口 | 使用说明 |
| --- | --- |
| [评论与留言](docs/api/API_ADMIN.md#review) `/api/admin/comments`、`/api/admin/messages` | GET 列表按 `id` 筛选详情。首次打开 `/{id}/conversation` 省略页码。PUT `/status` 只改所选项，DELETE `?ids=7,12` 删除整条分支。评论按文章作者限定，留言管理需全站范围 |
| [回复留言](docs/api/API_BLOG.md#subscription) `POST /api/admin/messages/{messageId}/replies` | 后台署名并直接通过，继承私密限制。提交后复查父留言作者的订阅与可见性，邮件只引导登录查看 |
| [工作台](docs/api/API_STATS.md#dashboard) `GET /api/admin/dashboard`、`GET /api/admin/review-queue` | 当日全站 PV 以 UTC 划日。提醒只含可审核发言的 ID 与时间。队列允许只读，私密摘要为空 |

公开讨论和本人发言仍在规划中。工作台不提供独立的手机提醒或审核写入口。

### 访客与统计

[访客与统计](docs/api/API_STATS.md)提供 10 个后台操作和 1 个网页共享操作。管理网页和 Android 复用后台接口，入口与对应操作都要求全站范围，写请求带 `X-Expected-User-Id`。

| 入口 | 使用说明 |
| --- | --- |
| [访客与浏览明细](docs/api/API_STATS.md#visitors) `/api/admin/visitors`、`/api/admin/page-views` | GET 分页，DELETE 通过查询串提交 ID。访客仍在封禁期时须先解封。删访客保留 PV，删明细不影响文章累计阅读量 |
| `PUT /api/admin/visitors/block` | 限制和解除分别授权。永久封禁传 `blockedUntil: null`。只影响公开站点和在线握手，同 IP 仍有其他有效封禁时继续拒绝 |
| [五项报表](docs/api/API_STATS.md#reports) `/api/admin/statistics/` | 在路径后接 `overview`、`trends`、`provinces`、`articles` 或 `referers`。报表含首尾 UTC 日，明细用本地时刻且不含终点 |
| [网页未知路由](docs/api/API_STATS.md#views) `POST /api/security/not-found` | 仅博客和管理网页按来源上报。与服务端未知路径合计，60 秒内第 21 次触发 24 小时自动封禁，影响新业务请求和握手 |

公开博客汇总 `GET /api/blog/statistics` 仍在规划中。

### Home、CV 与三站公共接口

公共接口需要 MySQL 和 Redis，默认前端基址可通过环境变量覆盖。

| 站点 | 环境变量 | 本地默认基址 |
| --- | --- | --- |
| 主页 | `HOME_BASE_URL` | `http://127.0.0.1:5173` |
| 博客 | `BLOG_BASE_URL` | `http://127.0.0.1:5174` |
| 简历 | `CV_BASE_URL` | `http://127.0.0.1:5175` |

三个来源须独立，基址可含部署路径。浏览器的 `Origin` 须与配置的协议、主机和端口一致，GET 未带来源时使用 `Referer`。反向代理须保留来源并支持 WebSocket 升级。应用以容器识别的远端 IP 做封禁和限流，使用代理时请在容器中配置可信代理。

- [公共资料](docs/api/API_SITE.md#public)使用 `GET /api/site`，简历站的 `site` 始终为空。
- [简历经历与技能](docs/api/API_SITE.md#public)仅接受简历站来源。`GET /api/cv/experiences` 可按 `experienceType` 筛选教育（0）、工作或实习（1）、项目（2）。`GET /api/cv/skills` 查询技能。两者都使用 `page` 和 `pageSize` 分页，默认第 1 页、每页 10 条。
- [浏览采集](docs/api/API_STATS.md#views)使用 `POST /api/analytics/page-views`。主页和简历匿名记录。博客采集和在线票据仅在带 `X-Expected-User-Id` 时核验博客 Cookie 并关联账号，未带按匿名处理。博客文章路径为博客基址下的 `/articles/{slug}`。
- [实时在线](docs/api/API_STATS.md#online)使用 `POST /api/analytics/online-tickets` 取得 30 秒票据。连接 `/api/ws/online` 后 5 秒内发送 `{"type":"join","ticket":"..."}`，每 25 秒发送 `{"type":"ping"}`。连接 75 秒没有心跳会被移除。

使用默认端口和已初始化的数据库验证主页资料与简历展示。

```powershell
Invoke-RestMethod http://127.0.0.1:5922/api/site -Headers @{Origin='http://127.0.0.1:5173'}
$cv = @{Origin='http://127.0.0.1:5175'}
Invoke-RestMethod 'http://127.0.0.1:5922/api/cv/experiences?experienceType=2&pageSize=10' -Headers $cv
Invoke-RestMethod http://127.0.0.1:5922/api/cv/skills -Headers $cv
```

运行真实 HTTP 和 WebSocket 测试时，将 `TEST_REDIS_PORT` 设为本机独立无密码测试 Redis 的端口，测试会写入该实例的 0 号库。业务表使用 H2 内存库。

```powershell
mvn test "-Dtest=CvControllerTest,HomeApiTest,OnlineWebSocketHandlerTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## MySQL 和 Redis

使用持久化或会话功能前，请配置以下环境变量。

- MySQL 使用 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，默认连接本机 3306 的 `driftingleaves` 库。
- Sa-Token 使用 Redis 保存会话。通过 `REDIS_HOST`、`REDIS_PORT`、`REDIS_DATABASE`、`REDIS_PASSWORD` 配置，默认连接本机 6379 的 0 号库。

建表脚本位于 `db/init/drifting_leaves_v2.sql`，适用于空库，应用启动时不会自动执行。脚本包含初始管理员数据，部署前请更换初始凭据。

开发阶段只维护这一份初始化总脚本，共 30 张表。首次启动前按[授权检查](docs/architecture/storage.md#authorization-policy)核对字典和有效管理账号。

`sys_user` 的登录名只允许 3～64 位英文字母、数字和下划线，查询和唯一性判断忽略大小写。邮箱在写入和查询前去掉首尾空白并转小写，数据库按完整地址区分重音等字符差异。本站密码使用 BCrypt，未设置密码时存 `NULL`。

单列主键使用 `@TableId`。复合主键表须使用包含全部键列的条件或自定义 SQL，不可直接调用 `selectById`、`updateById` 或 `deleteById`。

## 时间处理

`AppConfig` 按 `app.database-zone` 提供共享的 `Clock`，按 `spring.mvc.format` 的 `date`、`time`、`date-time` 分别创建严格的格式化器。`WebMvcConfig` 与 `JacksonConfig` 共用这组格式化器，避免无效日期被自动调整。例如 `2026-02-29 00:00` 会被拒绝。

[业务写入与并发处理指南](docs/write-concurrency.md)说明了请求鉴权、普通查询、条件更新和唯一约束的适用范围。多步写入需要一起成功时放在同一事务中。访客合并和后台先查后改的相关事务使用读已提交，数据库全局隔离级别保持原设置。

服务接口只公开业务方法，实现类通过构造器注入具体 Mapper。逐条转换分页记录用 `IPage.convert`，需要整页补齐关联信息时先批量加载，避免逐行查询。单表读写用 MyBatis-Plus 和 Lambda 条件，例如 `categoryMapper.selectPage(...)`。站点配置和站长名片按固定主键调用 `insertOrUpdate`，完整表单中的可选字段传 `null` 时清空。批量排序和联表查询见[数据访问说明](docs/architecture/storage.md)。上传由 `handler.FileUploadHandler` 处理，音频格式校验复用 `utils.AudioUtil`。菜单编辑和角色授权共用 `SysMenu.canContain`。简单字段约束写在 DTO 上，权限、数据范围和事务由服务负责。

MyBatis-Plus 插入实体时自动补齐空的 `createTime` 和 `updateTime`。调用 `updateById(entity)` 或 `update(entity, wrapper)` 时，数据库中的创建时间保持不变，更新时间自动刷新。时间精确到毫秒。

数据库时区由 `DB_TIME_ZONE` 统一指定，默认 `Asia/Shanghai`。自定义 `DB_URL` 时请保持连接时区与已有数据一致。`LocalDateTime` 默认使用本地时间，格式为 `yyyy-MM-dd HH:mm`（如 `2026-10-29 10:00`）。`LocalDate` 默认使用 `yyyy-MM-dd`，`LocalTime` 默认使用 `HH:mm:ss`。格式集中在 `application.yml` 的 `spring.mvc.format` 中配置。账号、角色、菜单、权限字典、手机会话、操作日志和 WebSocket 的 `serverTime` 均复用此配置。日志查询的 `begin`、`end` 按相同格式传入。会话有效期按实际签发时间计算，展示精度不影响过期判断。

控制台、生产日志文件和按日归档使用同一数据库时区，日志保留毫秒。工作台和报表使用 UTC 自然日，[StatsRange](DriftingLeaves-domain/src/main/java/com/xuan/model/stats/StatsRange.java) 分别换算起点与终点。建站日期按 ISO 日期保存在配置表中，修改展示格式不需要重写原数据。

[DecimalIdBinder](DriftingLeaves-server/src/main/java/com/xuan/handler/DecimalIdBinder.java) 将路径和查询中的主键直接绑定为 `Long`。批量参数 `ids` 与表单通过 `IdUtil` 和 [IdListDTO](DriftingLeaves-domain/src/main/java/com/xuan/dto/IdListDTO.java) 校验十进制写法、范围和重复项。保留字符串的 ID 字段用 [DecimalId](DriftingLeaves-common/src/main/java/com/xuan/annotation/DecimalId.java) 校验。响应 ID、ID 列表、计数和字节数的格式见 [JacksonConfig](DriftingLeaves-server/src/main/java/com/xuan/config/JacksonConfig.java)，页码和音频时长仍为数值。

仅使用 Wrapper 且不传实体时不会触发实体填充。对于直接执行的 SQL，建表脚本中的 MySQL 默认值和 `ON UPDATE` 规则仍然有效。

## 全局异常处理

Spring MVC 通过 [GlobalExceptionHandler](DriftingLeaves-server/src/main/java/com/xuan/handler/GlobalExceptionHandler.java) 将异常映射为 HTTP 状态和 JSON 响应，使用 `Result` 的 `code`、`msg`、`data`、`errors` 字段。错误响应的 `data` 为 null，字段校验失败时 `errors` 列出字段名和提示信息。

| 异常 | HTTP 状态 | 响应码 |
| --- | --- | --- |
| 可向用户展示的 `BaseException` | 200 | `BUSINESS_ERROR` |
| 参数校验失败 | 400 | `VALIDATION_ERROR` |
| 换绑邮箱验证码缺失、错误或已过期 | 400 | `EMAIL_CODE_INVALID` |
| 参数缺失、格式错误、数据库约束冲突 | 400 | `BAD_REQUEST` |
| 上传文件或请求超限 | 413 | `CONTENT_TOO_LARGE` |
| 未登录、权限不足 | 401、403 | `UNAUTHORIZED`、`FORBIDDEN` |
| 用户名、邮箱、角色码或权限码等唯一键重复、最后管理员保护 | 409 | `UNIQUE_CONFLICT`、`LAST_ADMIN` |
| 路径、请求方法、响应类型或请求内容类型不支持 | 404、405、406、415 | 对应的 HTTP 状态名称 |
| 未处理异常 | 500 | `INTERNAL_SERVER_ERROR` |

普通业务异常沿用 HTTP 200 约定，客户端应同时检查 `code` 是否为 `OK`。`BaseException` 的消息会直接返回客户端，请勿传入底层异常原文。

## Sa-Token 会话与权限

各端按下表提供登录凭据。访问后台还须具有 `admin:access` 和对应的操作权限。

| 终端 | 取图、发码和登录 | 会话凭据 | 固定有效期 |
| --- | --- | --- | --- |
| 博客 Web | `BLOG_BASE_URL` 对应来源 | `__Host-dl-blog-session` | 3 天 |
| 管理 Web | `ADMIN_BASE_URL` 对应来源，默认 `http://127.0.0.1:5176` | `__Host-dl-admin-session` | 7 天 |
| Android 管理端 | 请求头 `X-Client: android`，不带网页来源或 Cookie | `Authorization: Bearer <token>` | 7 天 |

- 四个站点来源必须互不相同。Web 写请求须传匹配的 `Origin`，GET 缺少来源时可用 `Referer`。网页会话 Cookie 使用 `Secure, HttpOnly, SameSite=Strict, Path=/`，不设置 Domain。浏览器联调请使用 HTTPS 同站代理，保留来源并开启凭据传递。网页 JSON 无令牌。
- 使用会话的写操作，包括后台写入和退出，传当前 `account.user.userId` 到 `X-Expected-User-Id`。缺失返回 400，换号返回 `409 SESSION_ACCOUNT_CHANGED`，应刷新身份，避免自动重放。登录、取图和公开发码无需此头。本人和后台换绑发码均须传。
- `SiteOriginResolver` 核验网页来源，`SessionCredentials` 解析凭据并校验终端。`SessionInterceptor` 在路径和注解鉴权前绑定本次会话并核对写请求账号。路径常量位于 common 的 `constant.SecurityConst`。博客令牌不能进入后台。退出允许权限已撤销但会话仍有效的用户操作。身份响应设置 `Cache-Control: no-store`。
- 每次登录生成独立的 64 位令牌，不随访问续期。`SA_TOKEN_MAX_LOGIN_COUNT` 默认 -1，表示不限数量。令牌、网页 Cookie 和登录响应的有效期统一取自 [SessionClient](DriftingLeaves-common/src/main/java/com/xuan/enumeration/SessionClient.java)。
- 使用 Redis 7 及以上版本。通过 `TEST_REDIS_PORT` 指向本机独立、无密码的测试实例后运行 `mvn verify`。账号接口测试使用 H2 和模拟的 JavaMailSender，不发送真实邮件。未设置端口时跳过依赖 Redis 的集成测试。

### 授权数据来源

1. Redis 管会话、验证码和限流。登录和后续每个需要鉴权的请求由 `SaTokenAuthorization` 按账号调用 [UserMapper.listGrants](DriftingLeaves-server/src/main/resources/mapper/UserMapper.xml)。入口、操作注解、数据范围和本人资料复用请求内结果。撤销会话和清理日志按本次请求的权限与范围执行。数据库提交后下个请求重新查询，直接改库不触发应用注销或审计，也绕过写入保护。
2. 任意合法角色码都可使用。角色码创建后不可改，名称、主键、终端和菜单均不授予操作权限。初装种子 `admin`、`author`、`member` 与其他角色一样可编辑、启停和删除。角色之间无继承，新增权限需显式授权。
3. [管理能力保护](docs/architecture/system.md)按同一启用账号汇总启用角色的权限。必须有一个账号对每项恢复权限都有有效的 `ALL`。替换管理角色时，先把新授权交给有效账号并验证登录，再撤销旧授权。检查只覆盖本事务可见的整批结果，同时撤销不同管理员的权限可能导致无人可管理。

### 授权变更的接入方式

- 权限、角色和账号变更在事务内登记 `SaTokenAuthorization.revokeAfterCommit`，提交后注销已删除、状态或有效授权变化的账号的全部终端。重复保存、仅改显示资料、菜单维护和回滚保留会话。
- 注册尚未开放。`REGISTRATION_ROLE_CODE` 对应 `app.registration-role-code`，默认留空。显式指定角色码后仅启用[候选校验](docs/api/API_ACCESS.md#roles)，不会开放注册接口。后台新增账号默认无角色。

涉及数据归属时，调用 `saTokenAuthorization.dataScope("blog:article:update")`。只有明确授予该操作的角色具有 `ALL` 范围时，才可操作全部数据。返回 `SELF` 时，业务查询和写入条件还需按当前用户 ID 限制数据。同时需要多项权限时用 `saTokenAuthorization.dataScope("blog:article:update", "blog:article:publish")` 取交集，任一项未授权则拒绝。此配置不会自动改写 SQL。

`SaTokenAuthorizationTest` 使用 H2 和独立 Redis 测试实例，端口通过 `TEST_REDIS_PORT` 指定。

## 阿里云 OSS

未设置 `ALIOSS_ENDPOINT` 时不创建 OSS SDK 客户端和 `AliOssClient`。需要切换到 OSS 时，在运行环境配置以下变量并重启应用。密钥不要写入仓库。

| 环境变量 | 说明 |
| --- | --- |
| `ALIOSS_ENDPOINT` | Bucket 所在地域的服务域名，如 `oss-cn-hangzhou.aliyuncs.com`，不含 Bucket 名 |
| `ALIOSS_ACCESS_KEY_ID` | 有目标分区写入、设置对象 ACL 和清理失败对象权限的 AccessKey ID |
| `ALIOSS_ACCESS_KEY_SECRET` | 对应的 AccessKey Secret |
| `ALIOSS_BUCKET_NAME` | 已创建的 Bucket 名称 |
| `ALIOSS_REGION` | V4 签名地域，如 `cn-hangzhou`。标准地域 Endpoint 可省略 |
| `ALIOSS_CDN_DOMAIN` | 可选的 CDN 访问域名，如 `cdn.example.com` |

文件库经 `AliOssClient.putFile` 流式写入。Bucket 保持私有，仅允许 `public/images/` 下的展示图公开读，`private/` 显式私有。若接入 CDN，只开放展示图分区，禁止对受限前缀回源或缓存。存储故障返回 503，入库失败尝试清理本次对象。清理也失败时按日志中的随机存储名对账。

文件库只对当前桶的展示图返回已配置的 CDN 地址。未配置 CDN 时使用本站展示图接口地址。受限对象不返回 Bucket 直链或签名地址。

## Redis 令牌桶限流

在 Spring MVC 控制器的公开、非 `final` 方法上使用 `com.xuan.annotation.RateLimit`。MVC 完成鉴权和参数解析后，Spring AOP 切面在方法执行前扣减令牌。未标注的方法和类内直接调用不触发切面。以下以后台文章列表演示限流注解的用法。示例允许每个 IP 突发请求 8 次，随后每 12 秒恢复 1 次额度。实际限流配置以控制器注解为准。

```java
@GetMapping
@SaCheckPermission("blog:article:query")
@RateLimit(type = RateLimit.Type.IP, tokens = 5, burstCapacity = 8, timeWindow = 60)
public Result<Page<ArticleRowVO>> pageArticles(@Valid @ModelAttribute AdminArticleQueryDTO adminArticleQueryDTO) {
    log.debug("分页查询后台文章，页码={}，每页条数={}", adminArticleQueryDTO.getPage(), adminArticleQueryDTO.getPageSize());
    return Result.ok(articleService.pageArticles(adminArticleQueryDTO));
}
```

- `IP` 按控制器方法和客户端 IP 分桶，默认使用此模式。代理部署参见下方 IP 配置。
- `USER` 按控制器方法和 Sa-Token 登录账号分桶，同一账号跨设备、跨 IP 共享额度。公开接口未识别到登录账号时按 IP 限流。仅允许登录访问的接口还需配置登录校验，例如同时添加 `@SaCheckLogin` 和 `@RateLimit(type = RateLimit.Type.USER)`。
- `ENDPOINT` 让同一控制器方法的所有客户端共享额度。
- `GLOBAL` 让所有标注该模式的方法共用一个桶，请使用相同的容量与补充速率。

默认容量为 20，每秒均匀补充 10 个令牌。可通过 `tokens`、`timeWindow` 和 `timeUnit` 指定补充速率，时间窗口至少为 1 毫秒。每次放行消耗一个令牌。超限返回 HTTP 429 和以秒为单位的 `Retry-After`，可用 `message` 自定义提示。Redis 不可用时受限接口返回 HTTP 503。

应用复用 `spring.data.redis` 连接。同一 Redis 库中的实例共享 `drifting-leaves:rate-limit:` 前缀的桶，桶回满后自动过期。按接口分桶时，键包含控制器的完整方法签名。控制器改名或 DTO 换包会让相关接口重新计数，滚动部署期间新旧实例各用自己的额度。运行 `RateLimitTest` 时将环境变量 `TEST_REDIS_PORT` 设为本机独立、空白、无密码的测试 Redis 端口，未设置时跳过这些测试。

## 离线 IP 归属地

server 的 `AppConfig` 注册共享地址库，并装配 common 模块的 `com.xuan.utils.IpUtil`。登录、留言和访问采集服务通过构造器注入该工具。调用 `request.getRemoteAddr()` 获取容器识别的客户端 IP。部署在代理后时，需要在可信代理及容器端配置转发头处理。

- `ipUtil.getIpLocation("223.5.5.5")` 返回 `浙江省 杭州市`，缺少省市时回退到国家。
- `ipUtil.getGeoInfo(ip)` 返回包含 `country`、`province`、`city` 的 Map，缺失字段为空字符串。

默认将 server 模块 `src/main/resources/geo/` 中的 IPv4、IPv6 地址库加载到内存。可用环境变量 `IP2REGION_IPV4` 和 `IP2REGION_IPV6` 指定相同格式的外部库，例如 `file:D:/data/ip2region_v4.xdb`，替换后重启服务。归属地是地址库中的近似区域，无法定位到街道或门牌号。

## 运行日志

默认在控制台输出日志，控制器的查询日志为 DEBUG，写操作成功日志为 INFO。业务日志只记录 ID、数量、状态等摘要。操作审计由独立的异步服务保存到 `sys_operation_log`。

启用 `prod` 环境后，控制台和 `application.log` 输出 INFO 及以上级别的日志，`error.log` 单独保存 ERROR 日志。日志目录默认为工作目录下的 `logs`，可通过环境变量 `LOGGING_FILE_PATH` 修改。每天或单个文件达到 10 MB 时滚动压缩，最多保留 30 天。应用和错误归档分别限制为 1 GB 和 500 MB。
