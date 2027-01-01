# DriftingLeaves

后端使用 Java 21、Spring Boot 4.1.2、UTF-8 和 Maven。当前提供健康检查、博客邮箱注册与找回密码、GitHub 和 Gitee 登录与绑定、两端密码登录、退出、本人信息、博客资料编辑、后台路由菜单、用户管理、角色授权、菜单管理、动作权限管理、IP 封禁、站点与站长资料、社交链接、登录与操作日志、邮件订阅、分站统计、待审数、访问记录、访客管理、在线人数、分类与标签管理、写稿与送审、文章审核与发布、回收站、博客阅读与点赞、评论与回复、留言板、友链管理与申请、简历经历与技能、图片上传和文件管理。

四端共开放 183 个业务接口（181 个 HTTP、2 个 WebSocket），健康检查单独计算。按[接口开发分批清单](docs/api/batches.md)查看每批涉及的四端接口和验收要点。

容器部署见 [Docker 部署说明](DockerForDriftingLeaves/README.md)。四端 HTTP 业务接口统一返回 `Cache-Control: no-store`，私有图片的 OSS 签名也指定禁止缓存。静态文件由 Nginx 按文件名区分缓存策略。

## 构建与启动

在项目根目录执行以下命令。已验证的环境为 JDK 21.0.9 和 Maven 3.9.11。首次构建需要下载 Maven 依赖。

```powershell
mvn -f Backend/pom.xml clean package
java -jar Backend/DriftingLeaves-server/target/DriftingLeaves-server-0.1.0-SNAPSHOT.jar
```

另开终端检查服务，预期 HTTP 200，响应为 `{"status":"UP"}`。在启动终端按 Ctrl+C 停止服务。

```powershell
curl.exe -i http://127.0.0.1:8080/api/health
```

**启动无需凭据或外部服务。** 默认端口为 8080，可通过 `SERVER_PORT` 修改。健康检查仅验证应用能响应。业务接口需要配置对应的独立资源。

## 模块

使用 IDE 打开 [Backend/pom.xml](Backend/pom.xml)。[启动类](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/DriftingLeavesApplication.java) 保留在根包 `xyz.xuan`，Spring 默认扫描其子包。

| 模块 | 基础包 | 职责 | 项目内依赖 |
|---|---|---|---|
| `DriftingLeaves-common` | `xyz.xuan.common` | 公共常量、响应、业务异常与通用工具 | 无 |
| `DriftingLeaves-pojo` | `xyz.xuan.pojo` | 实体、DTO、VO 和业务枚举，使用 MyBatis-Plus 映射和 Jakarta 校验注解 | 无 |
| `DriftingLeaves-server` | `xyz.xuan.server` | 唯一可执行模块，负责 MVC、数据访问、限流与日志注解、应用配置和第三方集成 | common、pojo |

[公共常量](Backend/DriftingLeaves-common/src/main/java/xyz/xuan/common/constants) 包含后台注解登录类型及共用权限码、错误提示、Redis 键前缀。`common` 与 `pojo` 互不依赖，由 `server` 组合使用。

[业务枚举](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums) 按字段含义复用。数字字段取显式的 `code`，接口和数据库沿用数字，不按枚举声明顺序编码。

| 用途 | 枚举与取值 |
|---|---|
| 启停、标记、显隐 | `StatusEnum` 0 禁用、1 启用。`YesNoEnum` 0 否、1 是，菜单 `isDisable` 和订阅 `isDisabled` 为 1 时分别表示禁用菜单、暂停投递。`VisibleEnum` 0 隐藏、1 显示。 |
| 审核 | `ReviewStatusEnum` 0 待审核、1 已通过，用于评论、主留言与友链申请。未通过的内容按独立删除权限处理。`ArticleStatusEnum` 单独保留文章的驳回状态和原因。 |
| 内容与展示 | `ArticleTypeEnum` 区分原创、转载和翻译，`ArticleVisibilityEnum` 控制阅读范围。`IconTypeEnum` 供社交链接和技能共用，`SocialActionTypeEnum` 区分四种社交动作。 |
| 日志和统计 | `LoginEntryEnum` 定义两端登录类型，`LoginMethodEnum` 区分用户名、邮箱和第三方平台。`ResultEnum` 0 失败、1 成功。`SiteEnum` 仅包含 BLOG、HOME 和 CV。 |

执行 `mvn -f Backend/pom.xml clean verify` 可重新构建并验证各模块。执行 `mvn -f Backend/pom.xml dependency:tree` 可核对各模块依赖。

## MVC 分层

[Controller](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/controller) 按 `admin`、`blog`、`cv`、`home` 分包，类名省略端名前缀。跨包重名时，通过 `@RestController("adminArticleController")` 等显式指定 Bean 名。统一使用 `@RequiredArgsConstructor` 注入 Service。类级路径沿用[四端接口文档](docs/api/index.html)，公共前缀 `/api` 由应用配置统一添加。

博客和后台各自提供 `AuthController` 和 `UserProfileController`。两端共用账号，分别登录和退出。账号业务使用 MySQL 和 Redis，发送验证码还需配置 SMTP。初始化脚本预置站点、站长资料卡、角色、菜单和权限，不预置账号或密码。

| 功能 | 前台 | 后台 |
| --- | --- | --- |
| 图形验证码 | [GET /api/auth/captcha](docs/api/blog.md#captcha) | — |
| 邮箱验证码 | [POST /api/auth/email-codes](docs/api/blog.md#email-codes) | — |
| 邮箱注册 | [POST /api/auth/register](docs/api/blog.md#register) | — |
| 找回密码 | [POST /api/auth/reset-password](docs/api/blog.md#reset-password) | — |
| 密码登录 | [POST /api/auth/login](docs/api/blog.md#login) | [POST /api/admin/auth/login](docs/api/admin.md#login) |
| 退出当前会话 | [POST /api/auth/logout](docs/api/blog.md#logout) | [POST /api/admin/auth/logout](docs/api/admin.md#logout) |
| 当前用户 | [GET /api/me](docs/api/blog.md#me) | [GET /api/admin/me](docs/api/admin.md#me) |
| 编辑公开资料 | [PUT /api/me](docs/api/blog.md#profile) | — |
| 验证或换绑邮箱 | [PUT /api/me/email](docs/api/blog.md#email) | — |
| 设置或修改密码 | [PUT /api/me/password](docs/api/blog.md#password) | — |
| 清除本站密码 | [DELETE /api/me/password](docs/api/blog.md#clear-password) | — |
| 第三方登录与绑定 | [可用平台、授权地址、回调、解绑](docs/api/blog.md#oauth) | — |
| 本人路由菜单 | — | [GET /api/admin/routes](docs/api/admin.md#routes) |
| 用户管理 | — | [分页与搜索、详情、新增、编辑、启停、批量删除和设置角色](docs/api/admin.md#users) |
| 角色与授权 | — | [分页、详情、新增、编辑、启停、批量删除、设置菜单和权限](docs/api/admin.md#roles) |
| 菜单管理 | — | [菜单树、详情、新增、编辑、启停和删除](docs/api/admin.md#menus) |
| 动作权限管理 | — | [分页、详情、新增、编辑、启停和批量删除](docs/api/admin.md#permissions) |
| 分类与标签 | — | [分类管理](docs/api/admin.md#categories)、[标签管理](docs/api/admin.md#tags)，均可分页搜索、查看详情、新增、编辑、排序、显隐和删除 |
| 写稿与送审 | — | [文章与回收站列表、编辑选项、详情、新建和编辑送审](docs/api/admin.md#articles)、[上传封面和正文插图](docs/api/admin.md#article-image) |
| 审核、发布与回收站 | — | [审核、发布与下架、回收与恢复、保留天数、永久删除](docs/api/admin.md#article-review) |
| 阅读与点赞 | [文章列表、详情、分类与标签导航、归档](docs/api/blog.md#articles)、[点赞和取消点赞](docs/api/blog.md#like) | — |
| 评论与回复 | [分页查看、发表评论或回复](docs/api/blog.md#discussion) | [列表、上下文、回复、本人回复进度、批量通过与删除](docs/api/admin.md#comments) |
| 留言板 | [分页查看、发表主留言](docs/api/blog.md#guestbook) | [列表、详情、批量通过、回复与删除](docs/api/admin.md#messages) |
| 友链 | [分组浏览和申请](docs/api/blog.md#links) | [列表、详情、增删改、排序、显隐和审核](docs/api/admin.md#links-list)、[上传 Logo](docs/api/admin.md#link-image) |
| 友链分组 | — | [查询全部分组、新增、改名、排序和批量删除](docs/api/admin.md#link-groups-list) |
| 简历经历 | [按类型展示可见经历](docs/api/cv.md#experiences) | [类型与经历管理](docs/api/admin.md#experiences)、[上传 Logo](docs/api/admin.md#experience-image) |
| 简历技能 | [按分组展示可见技能](docs/api/cv.md#skills) | [分组与技能管理](docs/api/admin.md#skills)、[上传图标](docs/api/admin.md#skill-image) |
| 访问统计 | [三端共用页面访问上报和在线登记](docs/api/home.md#traffic) | [分站统计与在线人数](docs/api/admin.md#stats)、[待审数](docs/api/admin.md#pending)、[明细查询与清理](docs/api/admin.md#page-views)、[访客分页与详情](docs/api/admin.md#visitors) |
| IP 封禁 | — | [生效规则分页、封禁或更新、解封](docs/api/admin.md#blocks) |
| 用户头像 | [更换本人头像](docs/api/blog.md#avatar) | [上传用户头像](docs/api/admin.md#user-image) |
| 网站与站长 | [与首页共用 GET /api/site](docs/api/home.md#site) | [详情、网站和站长资料、开放与审核开关](docs/api/admin.md#site)、[上传图片](docs/api/admin.md#site-image) |
| 社交链接 | [三端共用 GET /api/social-links](docs/api/home.md#social) | [查询、新增、编辑、排序、显隐和删除](docs/api/admin.md#social-links)、[上传图标或二维码](docs/api/admin.md#social-image) |
| 邮件订阅 | [查询、首次订阅、修改偏好、退订和恢复](docs/api/blog.md#subscription) | [分页筛选、详情、暂停或恢复投递和删除](docs/api/admin.md#subscriptions) |
| 日志管理 | — | [登录日志](docs/api/admin.md#login-logs)、[操作日志](docs/api/admin.md#operation-logs)、[设置保留天数](docs/api/admin.md#log-retention) |
| 文件管理 | — | [分页筛选、预览和永久删除](docs/api/admin.md#files) |

后台用户管理、博客注册、登录和第三方账号创建共用 [User.USERNAME_PATTERN](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/entity/User.java)。长度限制由各 DTO 声明。使用用户名或已验证邮箱登录，密码为 8～20 个字符，保留首尾空白，按原值进行 BCrypt 校验。每个 IP 在每个登录入口 60 秒内最多请求 10 次。本人信息中的头像根据 OSS 对象键即时生成 1 小时有效的签名地址，未设置头像或文件记录已删除时返回 `null`，无需配置 OSS。

`/site`、`/social-links` 和 `/page-views` 归入 `home` 包，其他端直接复用这些路径。

每个实体对应一个 [Mapper](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/mapper)、[Service 接口](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/service)和[实现类](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/service/impl)，分别继承 MyBatis-Plus 的 `BaseMapper`、`IService` 和 `ServiceImpl`。

## 在线人数与访问记录

普通页面通过 `POST /api/page-views` 上报，校验前台来源和 IP 后，在同一事务内按 UUID 更新访客并新增访问记录，仅关联本次请求的博客登录用户。

[文章详情](docs/api/blog.md#read) 每次成功请求在同一事务内累加一次阅读量、更新访客并写入一条 `BLOG` 访问记录。文章页只发送心跳，跳过普通页面上报。详情 GET 使用 `X-Visitor-Key` 传浏览器 UUID，可用 `X-Referrer-Host` 传来源主机名。同源 GET 可以省略 `Origin`，携带时须与 `DL_BLOG_URL` 同源。

- 三个前台共用 [WS /api/ws/visitor](docs/api/home.md#heartbeat)。每个标签页在握手查询参数中携带 `site` 和 `visitorKey`，连接成功即登记。握手和访问上报按站点核对 `Origin`，握手和心跳检查 IP 封禁。
- 后台通过 [WS /api/admin/ws/statistics](docs/api/admin.md#online) 订阅，来源须匹配 `DL_ADMIN_URL`。连接后 10 秒内用 `AUTH` 消息提交后台令牌，令牌不写入 URL。认证成功后立即收到包含 `blog`、`home`、`cv` 的 JSON 快照，推送和心跳时复核会话、`admin:access` 与 `traffic:statistics:online`。
- 两端每 30 秒发送纯文本 `ping`，收到 `pong`。单实例内存按站点和 UUID 去重，首个标签页上线或最后一个连接关闭时立即推送。每秒清理认证超时或 90 秒未发心跳的连接。重连沿用原 UUID，后台重新认证，不补报访问记录。在线状态不写 MySQL 和 Redis。

[分站统计](docs/api/admin.md#stats)和[访问明细](docs/api/admin.md#page-views)按北京时间查询，含起始、不含结束。PV 按成功访问次数累计，UV 在整个区间内按访客去重。每日趋势、地区和来源分别在组内去重。同一访客跨两天各读同一篇文章一次，区间 PV 为 2、UV 为 1，两天的 UV 各为 1。

只有博客返回文章排行。私密文章仅对作者本人或有 `blog:article:details` 的后台账号展示关联。一次[清理请求](docs/api/admin.md#page-views-clear)按站点每批删除最多 500 条早于截止时间的明细，直至清完。历史统计随之变化，访客档案和文章累计阅读量保留。

[后台首页待审数](docs/api/admin.md#pending)按文章、评论、留言和友链审核权限分别查询。未授权的字段省略，已授权且没有待审记录时返回 0。只计入本人可审核的主留言。没有任何审核权限时返回 403。

## 分页与业务 ID

用户、角色、权限、分类、标签、文章、评论、留言、友链、经历、技能、社交链接、订阅和文件列表共用 [KeywordPageQuery](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/dto/KeywordPageQuery.java)。`keyword` 去除首尾空白后最多 100 个字符，空串表示不限。LIKE 查询使用 `getLikeKeyword()` 转义反斜杠、百分号和下划线，按字面匹配。

分页查询 DTO 可继承 [PageQuery](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/dto/PageQuery.java)，接口参数使用 `@Valid` 启用校验。页码从 1 开始，默认每页 10 条，最多 100 条。请求校验和 MyBatis-Plus 分页插件共用 `PageQuery.MAX_PAGE_SIZE`。分页列表和菜单树的关键字最长 100 个字符。用 [PageResult.from](Backend/DriftingLeaves-common/src/main/java/xyz/xuan/common/result/PageResult.java) 从已映射为 VO 的分页对象提取 `total` 和 `rows`，空页返回 `[]`。

[后台批量参数](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/dto/admin) 中，`BatchIdDTO` 接收 1～100 个正数 ID，按提交数量校验后去重。`VisibleDTO` 增加 `isVisible`，`FriendLinkReviewDTO` 增加可选的 `groupId`。`BatchOrderDTO` 接收 1～100 个 `OrderItemDTO`，每项包含 `id` 与 `orderNum`，允许同序，禁止重复 ID。允许清空的全量授权列表独立校验。

业务 ID 使用 MySQL `BIGINT`，Java 各层统一用 `Long`，ID 列表用 `List<Long>`，返回新建记录 ID 用 `ResponseResult<Long>`。路径和查询参数由 Spring MVC 绑定为 `Long`，用 `@Positive` 校验正数。四端 JSON 使用数字，例如 `{"id":101,"tagIds":[8,9]}`，可空 ID 保留 `null`。可参考 [后台文章列表项](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/vo/admin/ArticleListVO.java)。

访客记录的 `visitorId` 是数字，浏览器生成的 `visitorKey` 是 UUID 字符串。图形验证码标识 `captchaId`、第三方账号标识 `UserOauth.uuid` 和可记录 IP 的操作日志目标 `targetId` 也保留字符串。

文章阅读量 `visitCount` 和文件字节数 `sizeBytes` 使用 `Long`，对应 MySQL `BIGINT`，接口返回非负整数。MySQL 8.0.16 起会执行初始化脚本中的非负检查约束。前端用 `number` 接收 ID 和计数，超过 JavaScript 最大安全整数 `9007199254740991` 时可能丢失精度。

## 配置与隔离

环境配置集中在 [application.yml](Backend/DriftingLeaves-server/src/main/resources/application.yml)。MySQL 和 Redis 默认使用 `127.0.0.1:1` 作为占位地址。Druid 启动时不预建连接，应用不会自动执行初始化脚本。通过环境变量指定独立资源，勿提交密钥。

| 用途 | 环境变量 |
|---|---|
| MySQL 与 Druid | `DL_DB_URL`（完整 JDBC 地址）、`DL_DB_USERNAME`、`DL_DB_PASSWORD`、`DL_DB_MAX_ACTIVE`、`DL_DB_WAIT_MS` |
| Redis 与 Sa-Token 会话 | `DL_REDIS_HOST`、`DL_REDIS_PORT`、`DL_REDIS_DATABASE`、`DL_REDIS_USERNAME`、`DL_REDIS_PASSWORD` |
| 阿里云 OSS | `DL_OSS_ENDPOINT`、`DL_OSS_REGION`、`DL_OSS_BUCKET`、`DL_OSS_ACCESS_KEY_ID`、`DL_OSS_ACCESS_KEY_SECRET` |
| JustAuth | 分别以 `DL_GITHUB_` 和 `DL_GITEE_` 为前缀，后接 `CLIENT_ID`、`CLIENT_SECRET`、`REDIRECT_URI` |
| 会话有效期 | `DL_SESSION_SECONDS` 默认 7200 秒 |
| 验证有效期 | 图形验证码 `DL_CAPTCHA_TTL` 默认 `2m`，邮箱验证码 `DL_EMAIL_CODE_TTL` 默认 `5m`，第三方授权状态 `DL_OAUTH_STATE_TTL` 默认 `5m`。均须至少 1 秒 |
| 跨域 | `DL_ORIGINS` 填写完整来源，多个来源用逗号分隔，留空时只允许同源访问 |
| 四端地址 | `DL_ADMIN_URL`、`DL_BLOG_URL`、`DL_HOME_URL`、`DL_CV_URL` 分别填写对应站点的 HTTP(S) 基址，允许留空，独立于跨域白名单 |
| 图片和请求大小 | `DL_IMAGE_MAX_SIZE` 默认 10MB，`DL_MAX_REQUEST_SIZE` 默认 11MB，调整时需为表单字段和边界留出空间 |
| 图片尺寸和格式 | `DL_IMAGE_MAX_DIMENSION` 默认 8192 像素，`DL_IMAGE_MAX_PIXELS` 默认 16000000 像素，`DL_IMAGE_ALLOWED_FORMATS` 默认 `jpeg,png,gif,webp`，其中 `jpeg` 包含 jpg |
| 可信代理 | `DL_TRUSTED_PROXY_PATTERN` 填写匹配代理 IP 的正则表达式，默认不信任任何代理 |
| 邮件 | `DL_MAIL_HOST`、`DL_MAIL_PORT`（默认 587）、`DL_MAIL_USERNAME`、`DL_MAIL_PASSWORD` |
| 日志 | `DL_LOG_FILE`、`DL_LOG_LEVEL` |

## JSON 与时间约定

[JacksonConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/JacksonConfig.java) 统一配置接口 JSON。业务 ID、状态和数量传整数。请求体中的数字、布尔值不能代替文本，字符串和小数不能代替整数。请求体中的枚举按名称匹配，忽略首尾空格，区分大小写，禁止使用数字或数字字符串表示枚举序号。类型错误返回 400。响应保留空值字段，包括 `data: null`。待审数单独省略未授权的项目。

[TimeConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/TimeConfig.java) 统一设置 JVM 和 MySQL 会话的北京时间，提供时钟及查询参数、表单的时间转换。查询参数和表单中的 `LocalDateTime` 空白值按 `null` 处理。Jackson 复用相同时区和格式。日期时间使用 `yyyy-MM-dd HH:mm:ss`，纯日期使用 `yyyy-MM-dd`。JSON 中两者都使用字符串，允许为空时传 `null`。数据库使用秒级 `DATETIME` 和纯日期 `DATE`。业务代码通过注入的 `Clock` 获取精确到秒的北京时间。

## 实体与公共字段

[实体目录](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/entity) 对应[初始化脚本](SQL/drifting_leaves.sql)中的 32 张表。表名沿用 MyBatis-Plus 的驼峰转下划线规则，仅 `User`、`Role` 和 `FileRecord` 显式指定表名。自增主键沿用全局配置，业务主键使用 `IdType.INPUT`。关联表使用自增 `id` 作为主键，并通过联合唯一索引防止重复关联。脚本仅在全新的独立 MySQL 空库执行一次。

同时具有创建时间和通用更新时间的实体可继承 [BaseEntity](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/entity/BaseEntity.java)。[EntityTimestampHandler](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/handler/EntityTimestampHandler.java) 按北京时间填充空的 `createTime` 和 `updateTime`，更新实体时只刷新 `updateTime`。仅有创建时间的实体可单独给该字段标注 `@TableField(fill = FieldFill.INSERT)`。

文章修改时间由保存操作维护，文章实体不继承该基类。阅读计数、发布时间、封禁到期时间和审计时间各自按表结构与业务规则处理。

初始化脚本末尾的 SQL 示例不参与建表。[文章与互动批次](docs/api/batches.md#文章与互动)使用事务和条件写入，默认不显式加锁。编辑送审和留言回复须检查写入结果。回收站清理规则见[文章审核与回收站](#文章审核与回收站)。

项目接受低并发场景下的[并发风险](docs/api/admin.md#concurrency)。删除与关联写入可能同时成功，留下失效关联或孤立回复。同一账号并发移除登录方式还可能导致账号无法登录。每个请求仍须执行各自的校验，发现冲突时返回约定的错误。

## 公共工具

[OriginUtils](Backend/DriftingLeaves-common/src/main/java/xyz/xuan/common/utils/OriginUtils.java) 统一匹配站点基址和浏览器 `Origin`。比较协议、主机和非默认端口时忽略大小写，基址路径和默认端口不参与匹配。访问上报和 WebSocket 握手必须提供来源，第三方授权和回调仅在请求携带来源时校验。

[common 工具包](Backend/DriftingLeaves-common/src/main/java/xyz/xuan/common/utils) 提供离线归属地查询、文件名和对象键处理、Markdown 渲染与 HTML 过滤。正文图片可以使用 `articles/content/7f3a9c2e.webp` 这样的稳定对象键。

[server 工具包](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/utils) 负责客户端 IP 规范化、浏览器和设备识别、上传图片校验。注入 `ImageUtils` 后调用 `imageUtils.validateUploadedImage(file)`，按 [ImageProperties](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/properties/ImageProperties.java) 校验文件大小、图片宽高、总像素和实际格式。单文件大小上限与 Spring 的 multipart 配置共用。

归属地查询使用 [ip2region 3.x 离线库](Backend/DriftingLeaves-common/src/main/resources/ip2region)。IPv4 和 IPv6 数据随 common 模块打包，各自在首次查询时加载。调用 `AddressUtils.getRegion(IpUtils.toBytes(ip))` 读取国家、省份和城市，查不到的字段为空。查询不访问网络，结果仅代表该版数据库记录的网络出口归属地。

当前两份数据来自 [ip2region 上游快照](https://github.com/lionsoul2014/ip2region/tree/e31db9f94e883f7c3e6bfa1da5215a7e002d0704/data)，[许可文件](Backend/DriftingLeaves-common/src/main/resources/ip2region/LICENSE.md) 随库保留。更新时将同一版本的 `ip2region_v4.xdb` 和 `ip2region_v6.xdb` 替换到原目录，执行 `mvn -f Backend/pom.xml clean verify` 后重新部署。

## Redis 键与序列化

[RedisConstants](Backend/DriftingLeaves-common/src/main/java/xyz/xuan/common/constants/RedisConstants.java) 统一定义以 `dl:` 开头的会话、限流、图形码、邮箱验证码、第三方授权状态和授权码去重键前缀。各业务拼接具体键名并设置过期时间。不同环境共用 Redis 实例时，须通过 `DL_REDIS_DATABASE` 选择不同的逻辑库。应用默认使用 DB 1，Docker 生产示例使用 DB 0。

[RedisConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/RedisConfig.java) 为业务缓存提供 `RedisTemplate<String, Object>`。键和 Hash 字段名使用 UTF-8 字符串，值和 Hash 字段值使用 Jackson 3 JSON。限流使用 `StringRedisTemplate`，Sa-Token 会话沿用插件的序列化方式和 `dl:session:` 前缀。

## 博客注册和身份确认

[EmailCodePurpose](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/EmailCodePurpose.java) 定义验证码用途和邮件中的操作名称。服务端按各接口指定的用途核验验证码，换绑时另按博客用户 ID 隔离。

1. 获取图形验证码，前端显示 `image` 并保存对应的 `captchaId`。发送邮箱验证码时同时提交图中字符。图形码默认有效 2 分钟，校验一次即作废。
2. 使用 `DL_MAIL_HOST`、`DL_MAIL_PORT`、`DL_MAIL_USERNAME` 和 `DL_MAIL_PASSWORD` 配置 SMTP，启用 STARTTLS，登录名同时作为发件邮箱。邮件发送成功后，六位数字验证码默认有效 5 分钟，保留前导零。邮箱验证码按用途、邮箱及换绑账号隔离，重发覆盖旧码，验证成功或连续输错 5 次即失效。验证码使用 Redis 6.2 及以上版本。
3. `REGISTER` 用于注册，验证时间和启用的 `USER` 角色随账号一同保存。注册后单独登录。`RESET_PASSWORD` 仅能重置当前已验证邮箱对应的启用账号。
4. 验证或换绑邮箱、设置或清除密码、绑定或解绑平台前，携带原博客令牌使用密码或已绑定平台的 `LOGIN` 重新登录同一账号。后续操作使用返回的新令牌，确认有效期为 5 分钟。`BIND_EMAIL` 验证码仅限申请的博客账号使用。换绑成功后确认失效，订阅偏好保持不变。设置、修改、清除或重置密码后博客和后台的全部会话失效。

## HTML 邮件

[EmailTemplate](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/EmailTemplate.java) 统一定义完整主题和[卡片模板](Backend/DriftingLeaves-server/src/main/resources/templates/monochrome-card.html)中的正文区域。[EmailService](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/service/EmailService.java) 每次发信都读取站点设置，主题和页眉使用当前网站名称，页脚使用版权文字。版权留空时显示 © 和站名。修改网站资料后下一封邮件生效。

| 业务 | 主题示例 |
| --- | --- |
| 注册账号 | 【DriftingLeaves】注册账号验证码 |
| 找回密码 | 【DriftingLeaves】找回密码验证码 |
| 验证或换绑邮箱 | 【DriftingLeaves】绑定邮箱验证码 |
| 新文章 | 【DriftingLeaves】新文章发布：把零散的思绪放进一个容器 |
| 评论回复 | 【DriftingLeaves】你的评论收到新回复 |
| 留言回复 | 【DriftingLeaves】你的留言收到新回复 |

验证码按六格展示，邮件标明有效期和输错次数上限。新文章卡片展示公开分类、首次公开时间、标题、摘要和公开标签，按每分钟 400 字估算阅读时间。评论和公开留言的回复邮件引用直接被回复的内容。私密留言只提示登录查看，邮件中不包含原文、回复正文或回复人资料。

邮件链接使用 `DL_BLOG_URL`，保留基址中的路径。未配置时省略跳转入口。博客前端需提供文章页 `/article/{slug}`、评论区 `#comments`、留言板 `/guestbook` 和订阅管理 `/settings/subscription`。

## 博客第三方登录

[OauthSource](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/OauthSource.java) 定义支持的平台及展示顺序，[OauthAction](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/OauthAction.java) 区分登录与绑定。接口和 Redis 状态使用大写枚举名，回调只使用发起授权时保存的用途。

1. 配置 `DL_BLOG_URL` 和对应平台的应用凭据，将 GitHub、Gitee 的回跳地址分别设置为博客基址下的 `/oauth/callback/github`、`/oauth/callback/gitee`。平台登记地址与 `REDIRECT_URI` 须一致。[JustAuthClient](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/oauth/JustAuthClient.java) 统一检查应用凭据和完整回跳地址。平台列表、授权与回调、解绑和清除密码共用这一判断。配置不完整或地址不匹配时该平台停用。示例见 [Docker 环境变量](DockerForDriftingLeaves/.env.example)。
2. 按[授权接口](docs/api/blog.md#oauth)获取地址并跳转。前端在当前标签页保存并核对平台和 `state`，回跳后清理地址栏中的票据。服务端用 Redis 一次性消费状态，并按平台记录授权码摘要。
3. 普通 `LOGIN` 不带令牌。首次登录只创建带 `USER` 角色的普通账号，密码和邮箱留空。已有账号须先确认身份再用 `BIND` 绑定。身份确认和绑定的授权、回调都须携带各自发起时的同一博客令牌。绑定成功不签发令牌。
4. 解绑和清除密码按请求分别检查本站密码和已启用的绑定平台。同一账号须依次操作，即使使用同一会话，并发请求也可能导致全部登录方式被移除。后台仅支持密码登录，清除密码后须在博客重新设置密码才能再次登录后台。停用平台前请确认相关账号另有可用登录方式。

[第三方授权组件](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/oauth)使用 JustAuth 的 `AuthGithubRequest` 和 `AuthGiteeRequest` 生成授权地址、处理回调并解析平台令牌和用户资料。`JustAuthStateCache` 将授权用途、回跳地址和原会话摘要与状态一同保存，回调时先从 Redis 原子取出，再由 SDK 在本次请求中核对。GitHub 使用 S256 PKCE，仅查询公开资料。Gitee 仅申请 `user_info`。两个平台均通过表单提交密钥和授权码，令牌响应分别使用 GitHub 默认的表单格式和 Gitee 的 JSON 格式。查询本人资料时，GitHub 使用 SDK 原生请求头，Gitee 也通过请求头传递令牌。仅将平台稳定 ID 和用户名交给 `UserOauthService`。

## 权限、IP 封禁与限流

[SaTokenConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/SaTokenConfig.java) 用 Sa-Token 的 `blog`、`admin` 登录类型隔离令牌和会话。两端的 HTTP 接口均使用 `Authorization: Bearer <token>`。登录入口由服务端确定。退出只注销当前端的当前令牌。

- 博客使用 `StpUtil`（默认 `blog`）。第三方登录仅签发博客令牌。
- 后台使用 `SaManager.getStpLogic("admin")`。登录入口公开，签发令牌前须校验 `admin:access`。退出只校验后台登录状态，其余后台请求还须具有 `admin:access`。HTTP 接口的动作权限用 `@SaCheckPermission(type = "admin", value = "blog:article:list")` 声明。

`SaTokenConfig` 在授权回调中直接使用正数 `Long`。Sa-Token 从会话读出文本标识时，只接受能原样转为正数 `Long` 的十进制文本。比如 `"7"` 可用于查询，`"07"`、`"7.5"`、`"7xyz"` 和溢出值均返回空授权列表。该规则仅用于框架回调，接口 JSON 仍要求数字 ID。

后台创建的账号初始启用，邮箱未验证，没有角色。创建作者后，用返回的用户 ID 调用 [设置用户角色](docs/api/admin.md#user-roles)，提交 `{"roleIds":[2]}` 授予初始化脚本中的作者角色。使用用户名和初始密码即可登录后台。编辑用户资料不修改密码、状态或角色。

后台采用普通 RBAC。`ADMIN`、`AUTHOR`、`USER` 都是预置角色。初始化脚本将全部初始菜单和权限授予 `ADMIN`，后续新增项需手动授权。角色名称和标识不授予额外权限。新用户注册仍需启用的 `USER` 角色。注册、第三方登录与绑定、删除用户和删除角色使用普通查询。删除角色或用户时如遇同时注册或绑定，可能残留无效关联。

权限允许时可停用、删除本人或最后一个用户，也可清空自己的角色和授权。停用成功或删除事务提交后注销两端会话。有文章（含回收站）、评论或留言的用户不能删除，批量删除时整批拒绝。失去后台入口或必要管理权限后需通过数据库恢复，系统不会自动补权。

启用账号的菜单和动作权限分别按启用角色合并去重。停用角色或撤销授权后，原令牌从下次请求起按最新授权校验，其他角色授予的相同权限仍然有效。

后台分别提交指定角色的完整菜单和权限 ID 数组，`[]` 表示清空该项授权。选择子菜单时须一并选择父目录。菜单和权限都按差集增删，未变化的关联保持原样。授予或撤销动作权限时按实际变化鉴权，同时增减须具备两项权限。

管理菜单树保留隐藏和停用项，搜索时保留命中节点的上级目录。停用父菜单后，本人路由树移除整条分支，角色授权保持不变。停用动作权限后，原令牌从下一次请求起失去该权限。后台同一列表的浏览和筛选共用列表权限，筛选时仍按授权限制数据范围。

[第三方授权地址](docs/api/blog.md#authorize)和[授权回调](docs/api/blog.md#callback)按 IP 分别限流，每个入口每 60 秒最多请求 5 次。GitHub 和 Gitee、`LOGIN` 和 `BIND` 在同一入口共用限额。超限返回 429，不创建或消费授权状态，不访问平台，不记录登录日志。

[图形验证码](docs/api/blog.md#captcha)和[邮箱验证码](docs/api/blog.md#email-codes)使用 `@AccessLimit` 按 IP 分别计数，每 60 秒最多获取 10 张图片、请求 1 次邮件。三种邮件用途共用发送限额，超限返回 429。限流计数使用 `StringRedisTemplate`。[友链申请](docs/api/blog.md#link-apply)每个 IP 每 60 秒最多请求 10 次，同一 IP 的账号共用额度，删除申请不重置计数。

[IP 封禁拦截器](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/interceptor/IpBlockInterceptor.java) 在博客、首页和简历接口鉴权及限流前检查生效规则。命中时返回 403，不进入业务处理。后台和健康检查不受影响。封禁规则按二进制地址新增或覆盖，保留首次创建时间。IPv4 映射地址与对应的 IPv4 共用规则。到期或解封后下次请求即可放行。

封禁、限流和操作日志均使用 Tomcat 还原的客户端地址。反向代理部署时，边缘代理应覆盖客户端传入的转发头，由 Tomcat 按可信代理配置解析 `X-Forwarded-For`。跨域读取文章时，[WebConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/WebConfig.java) 允许白名单站点携带 `X-Visitor-Key` 和 `X-Referrer-Host`。

## 登录与操作日志

两类日志的列表和详情分别鉴权。分页查询必须指定北京时间范围，包含起始时间，不含结束时间。按事件时间、ID 倒序排列。可按用户 ID 和执行结果筛选，登录日志还可指定入口和方式，操作日志还可指定中文动作、对象类型和目标标识。日志保留事件发生时的用户 ID，删除账号不影响查询。

[自动清理任务](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/task/LogCleanupTask.java)每天按北京时间分别清理登录日志（03:00）和操作日志（03:10）。两类日志默认均保留 90 天，设为 0 只关闭对应任务。每个任务执行时读取最新设置，缺少站点设置时跳过。以执行时间减去保留天数作为截止时间，只删除早于该时刻的记录。每批最多删除 500 条，直到本批删除不足 500 条。

在应用运行日志中搜索 `LogCleanupTask` 可查看各任务的保留天数、截止时间、删除总数和耗时。跳过时记录原因，失败时记录已删除条数和异常类型。任务执行记录不写入后台操作日志表。

[OperationType](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/OperationType.java) 定义后台动作，日志的 `action` 保存中文名称。例如 `SET_MENUS` 对应“设置菜单”。

[日志切面](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/aspect/OperationLogAspect.java) 只处理 `controller.admin` 包及子包中标注 `@LogOperation` 的 POST、PUT、PATCH 和 DELETE 请求。方法正常返回记为成功，抛出异常记为失败。业务失败统一抛出 `BusinessException`，由全局异常处理器生成响应，日志保留业务失败原因原文。

| 目标来源 | 注解配置 |
| --- | --- |
| 方法参数 `Long id` | `@LogOperation(action = OperationType.UPDATE, targetType = "角色")`，默认取 `#id` |
| 方法参数 `Long roleId` | `@LogOperation(action = OperationType.UPDATE, targetType = "角色", targetId = "#roleId")` |
| 请求体字段 | `@LogOperation(action = OperationType.BLOCK, targetType = "IP 封禁规则", targetId = "#ipBlockDTO.ip")` |
| 查询参数 | `@LogOperation(action = OperationType.UNBLOCK, targetType = "IP 封禁规则", targetId = "#ip")` |

`targetId` 使用固定的只读 SpEL 表达式，按 Java 方法参数名提取单个 `Long` 业务 ID 或 IP 字符串。新增、批量操作等没有对应参数时，或表达式解析失败时，目标留空。重命名参数或 DTO 字段时须同步检查注解。

[操作日志服务](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/service/impl/OperationLogServiceImpl.java) 使用 `REQUIRES_NEW` 独立提交日志。业务回滚时保留操作记录，日志写入失败也不会覆盖业务返回值或原异常。日志不采集完整请求、响应或原始异常。

封禁和解封时，`targetId` 记录规范化后的目标 IP，`ipAddress` 记录操作人 IP。两端密码认证和博客第三方登录成功或失败时写入 `login_log`，成功时同步更新账号最近登录时间、IP 和所在地。认证前因 IP 封禁、参数错误或限流被拒绝的请求不产生登录记录。

## 站点和站长资料

`SiteSettingServiceImpl` 使用初始化脚本中的站点 ID `1` 读取和维护网站与站长资料卡。后台分别保存网站资料、站长资料、三个开放开关、两项审核开关和日志保留设置。两类日志的保留天数需同时提交。站长资料独立于登录账号。后台详情同时回显回收站保留天数。

首页和博客匿名读取 [GET /api/site](docs/api/home.md#site)，保存后下次请求即可看到新资料和开放开关。图片字段返回一小时有效的签名地址，未设置或文件已删除时返回 `null`。审核开关、保留天数和后台表单字段仅供后台使用。

## 社交链接

首页、博客和简历共用 [GET /api/social-links](docs/api/home.md#social)，无需登录。只展示可见项，先按显示顺序、再按 ID 升序排列。后台保存后下次请求生效。网址、公开邮箱、二维码和复制账号均由站长填写，不读取登录邮箱或第三方账号资料。

后台保留图标和二维码的对象键，另返回预览地址。公开接口只在对应字段返回图片签名地址。文件删除后地址为 `null`，链接仍按显隐设置展示。删除链接不删除文件。

## 邮件订阅

每个账号一份订阅，首次订阅和从退订状态恢复时需要已验证的邮箱。退订保留三项偏好，后台暂停投递不影响用户修改偏好。恢复订阅和恢复投递各自只改变对应状态。后台删除订阅保留账号，删除账号会同时清理订阅。

[SubscriptionMapper.selectNotificationEmail](Backend/DriftingLeaves-server/src/main/resources/mapper/SubscriptionMapper.xml) 按用户 ID 和通知类型查询当前已验证邮箱。账号停用、邮箱未验证、已退订、投递暂停或对应偏好关闭时返回空。换绑后使用新地址。

新文章通知在首次公开事务提交后异步发送，按用户 ID 升序每批最多 100 人。每封发送前，`selectArticleNotificationEmail` 再次确认文章仍公开可读、用户最近订阅时间不晚于首次公开时间，且当前仍有投递资格。单封发送失败不影响发布及其他收件人。

## 写稿与送审

后台文章列表、详情和编辑分别按各自的全站或本人权限检查。回收站稿件可查看、恢复或永久删除。新建和编辑时用 `submit=0` 保存草稿，`submit=1` 提交本人稿件审核，送审另需 `blog:article:submit`。全站编辑可修改置顶，也可将他人的稿件保存为草稿。

编辑已发布稿件会立即撤下原文。送审时按作者、回收状态和稿件状态更新主表，命中 1 行后才保存 Markdown、过滤后的 HTML 和去重后的标签。任一步失败都回滚。原有隐藏分类和标签可保留或移除，移除后不能重新选用。

## 文章审核与回收站

待审稿审核通过即发布，驳回须填原因。直接发布限草稿和已下架稿，下架限已发布稿。首次发布记录 `publishTime`，首次公开记录 `firstPublicTime`。两项时间在重发和恢复后保留。审核、上下架、回收和恢复均不改变稿件的 `updateTime`。

回收与恢复按操作分别检查全站或本人权限。默认保留 7 天，改为 0 后新回收的文章不自动清理。重复回收保留原期限。恢复后为草稿，清空驳回原因和回收期限。

[回收站清理任务](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/task/ArticleTrashCleanupTask.java) 每天北京时间 03:20 执行，每批最多 100 篇，最终删除时按本批查询时刻复核到期时间。手动永久删除无需等待到期。两种方式都清理正文、评论、点赞、标签关联，并将历史访问记录的文章 ID 置空。实际删除篇数不符时整批回滚，定时任务当次结束，次日重新查询。

## 博客阅读与点赞

[阅读查询](Backend/DriftingLeaves-server/src/main/resources/mapper/ArticleReadMapper.xml) 共用同一阅读范围。游客只读公开文章，博客登录后可读登录可见文章和本人私密文章。阅读他人私密文章须同时具备 `admin:access` 和 `blog:article:details`。后台令牌不能代替博客令牌。

列表按置顶、首次发布时间、ID 倒序，归档和上下篇只按首次发布时间、ID 定位。分类和标签隐藏后不参与筛选、导航和关联推荐。列表按页批量查询标签和点赞信息。阅读详情只返回过滤后的 HTML，正文插图在读取时签名。

点赞和取消均须登录，关闭评论仍可点赞。唯一索引保证每人每篇只有一条记录，重复点赞保留首次点赞时间。取消只删除本人的点赞，重复取消仍成功。两项操作均不记录阅读或页面访问。

## 文章评论与回复

[博客讨论](docs/api/blog.md#discussion)沿用文章阅读权限，不累计访问或阅读。只对已通过的主评论分页，每页批量加载已通过的回复和头像。回复只提交直接目标，服务端推导主评论。全站或本文关闭评论时，已有讨论仍可读，后台也不能新增回复。

[后台评论管理](docs/api/admin.md#comments)按各操作的权限独立检查。作者只能查看和回复本人文章下已通过的内容，另可查看本人回复的待审和通过进度。博客发言和后台作者回复遵循审核开关，仅后台持有 `blog:comment:reply` 的管理回复免审。批量审核只通过待审记录，去重后更新数不符则整批回滚。删除沿直接回复关系清理所选分支，包含待审回复。

回复首次通过或免审写入后，事务提交才异步发信。发送前复核回复、直接目标和主评论仍可见，按直接被回复人的当前权限检查文章可读性和订阅资格。自回复、待审和回滚均不通知。发送失败不影响已保存的回复。

## 留言板

[博客留言板](docs/api/blog.md#guestbook)按已通过的主留言分页，批量加载可见回复和头像。登录后可发公开或私密主留言。审核开关只影响新主留言，关闭留言入口会同时停止新增主留言和管理员回复，已有讨论仍可查看。

[后台留言管理](docs/api/admin.md#messages)按动作权限授权。私密讨论只对主留言人和同时具有 `admin:access`、`blog:leave-word:details` 的管理员可见，回复人也受此限制。批量审核只通过待审主留言。删除权限独立，删除主留言清理整段讨论，删除回复清理该分支。

管理员回复免审，条件插入须命中 1 行。事务提交后按回复 ID 异步复核主留言、直接目标和回复的状态，检查直接被回复人的当前查看权限和留言订阅资格。回复自己不发信，私密邮件只提示登录查看。回复日志以直接目标 ID 为准，批量审核和删除日志的目标 ID 为空。

## 友链分组与审核

[博客友链](docs/api/blog.md#links)只展示已通过且可见的友链，跳过空组，未分组排最后。申请开放时，登录且邮箱已验证的用户可提交网站资料和外部 Logo。新申请须审核，关闭申请不影响已有展示。

[后台友链管理](docs/api/admin.md#links-list)仅在详情返回申请人 ID 和当前已验证的邮箱。直接新增免审，编辑保留审核状态。批量审核只通过待审申请，可同时指定分组。去重后更新数量不符则整批回滚。不通过时按删除权限另行删除。

Logo 可为 HTTP(S) 地址或已登记的友链图片对象键。外链直接展示，站内图片批量签名。文件删除后保留原键，预览和公开地址为空。

[后台友链分组](docs/api/admin.md#link-groups-list)按显示顺序、ID 升序返回全部分组。新增默认顺序为 0，改名保留排序和关联。排序只更新提交的分组，任一分组不存在则整批回滚。

批量删除在同一事务内先将组内友链的 `group_id` 置空，再删除分组。待审、隐藏和可见的友链均保留，审核状态、显隐和组内顺序不变。

## 简历经历

[后台](docs/api/admin.md#experiences)先创建经历类型，再录入经历。新增经历默认显示，顺序为 0。编辑可更换类型，保留顺序和显隐状态。批量删除类型前须移走其中的全部经历，包括隐藏项。

保存时将 Markdown 原文写入 `experience.content_md`，渲染并过滤后的 HTML 写入 `experience.content_html`。后台详情返回原文，[简历](docs/api/cv.md#experiences)只返回过滤后的 HTML。结束日期为空表示至今。类型和组内经历分别按显示顺序、ID 升序排列，隐藏经历及空类型不展示。

## 简历技能

[后台](docs/api/admin.md#skills)先创建技能分组，再录入名称、熟练度和图标。熟练度是 0 到 100 的整数。新增技能默认显示，组内顺序为 0。换组保留排序和显隐状态，删除分组前须移走或删除全部技能，包括隐藏项。

[简历](docs/api/cv.md#skills)仅展示有可见技能的分组，分组和组内技能分别按显示顺序、ID 升序排列。内置图标按名称加载，自定义图标使用签名地址。文件删除后，简历保留技能并将图标置为 `null`，后台保留原对象键。

## 图片与文件管理

[UploadEnum](Backend/DriftingLeaves-pojo/src/main/java/xyz/xuan/pojo/enums/UploadEnum.java) 统一定义[文件用途与目录](docs/api/admin.md#files)。业务入口校验权限并选择枚举值，[FileRecordService.uploadImage](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/service/FileRecordService.java) 统一校验图片、上传、登记和签名。枚举名写入 `file.purpose`，文件列表按相同的名称筛选。例如上传站长头像时传 `kind=AVATAR`，登记为 `OWNER_AVATAR`，对象键以 `owner/` 开头。

[OssProperties](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/properties/OssProperties.java) 绑定 `app.oss` 下的参数。[OssConfig](Backend/DriftingLeaves-server/src/main/java/xyz/xuan/server/config/OssConfig.java) 在首次使用客户端时检查必填配置并创建客户端，应用关闭时释放资源。访问节点与地域需匹配。

上传、预览和删除使用同一个私有桶。两端都以 `multipart/form-data` 提交一张图片，后端只处理 `file` 字段中的第一张图片。每个 IP 每 60 秒最多请求博客头像接口 3 次、后台用户头像接口 5 次、站点图片接口 5 次、社交图片接口 5 次、友链 Logo 接口 5 次、经历 Logo 接口 5 次、技能图标接口 5 次。各入口独立计数，站点图片的四种用途共用一个限额，社交图标和二维码共用另一个限额，超限返回 429。

文章图片按 `kind` 分组限流，每个 IP 每 60 秒最多上传 5 次封面（`COVER`）和 30 次正文插图（`CONTENT`）。新稿省略 `articleId`，已有稿件上传时须有对应编辑权限。正文使用稳定对象键引用插图。

用户、站点、社交链接、友链、经历、技能和文章封面表单通过 `FileRecordService.hasImages` 核对新选对象键和上传用途。已删除文件的原键可保留，可选图片也可清空。新引用无效时，用户头像返回 404，网站、站长、社交图片、友链 Logo、经历 Logo、技能图标和文章封面返回 400。

后台上传只返回对象键和预览地址。博客更换本人头像前先确认账号有效，已停用或已删除的账号返回 401，不访问 OSS。文件登记和头像更新在同一事务内完成。上传期间账号失效时，回滚文件登记并清理本次上传的对象。旧头像保留在文件管理中。

文件列表按上传时间和 ID 倒序排列。前端只提交已选择的时间，未选择时省略对应参数。起始时间包含边界，结束时间不包含边界。预览时先检查 OSS 对象，再生成一小时有效的签名地址。永久删除会保留原业务字段。批量删除逐项执行，失败时可用原 ID 列表重试。
