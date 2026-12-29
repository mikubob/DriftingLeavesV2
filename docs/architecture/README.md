# DriftingLeaves 后端包与类放置图

**业务接口规划**　[/api 接口总览](../api/API.md) · 175 个 HTTP 操作，1 个 WebSocket，30 张业务表。图中以 `com.xuan` 为包根。标为“目标”的类名、方法和测试都是设计建议。所有外部调用使用统一前缀 `/api`。

**先查哪里**　[离线检索图](index.html) 可按路由、类名、权限码、表名筛选。用浏览器打开同目录的 `index.html` 即可，不需要服务。直接阅读源码时用下面的分册。每份图下面都有文字索引，Markdown 阅读器不支持 Mermaid 时仍可查找。

**如何使用这份规划**　先选一个业务用例，再按分册落实所需类型。清单给每个类型预留了查找位置，无需提前建空类或目录。只改查询条件时，通常只涉及请求类型、查询方法和测试。只有读写范围、返回字段或事务也变了，才继续检查相应层。

**反查示例**　修改留言回复摘要时，在离线图的“包与类”中搜 `ReplyTargetVO`，可看到使用该摘要的评论和留言入口。再搜索 `blog_message` 检查表关系。图中把签名直接引用与按共享模型、组件推算的影响范围分开，后者供回归排查。

| 要解决的问题 | 查阅位置 |
| --- | --- |
| 一个类属于哪个 Maven 模块、Java 包，哪些可以直接复用 | [完整包树与类清单](packages.md) |
| 要改接口、加字段或查权限 | 下方按业务选分册，用 HTTP 方法和路径查 Controller、DTO、Service、Mapper、VO |
| 调整时区、日期格式与 ID 校验 | [ID 绑定](../../DriftingLeaves-server/src/main/java/com/xuan/binder/DecimalIdBinder.java) · [时间处理](../../README.md#时间处理) · [统计日界](stats.md) |
| 定义数据类、检查 JSON 输出和日志展示 | [模型位置](packages.md) · [日志详情](../api/API_SYSTEM.md#logs) |
| 核对批量删除回滚、完整排序和大整数 ID 筛选 | [数据访问](storage.md) · [并发处理](../write-concurrency.md) · [回归测试](changes.md) |
| 改表、主键、关联删除或查询投影 | [表 → 实体 → Mapper → XML](storage.md) |
| 调整路径、选测试、核对文档 | [开发与测试检查](changes.md) |

![三个 Maven 模块、八个业务包和请求处理顺序](overview.svg)

## 1　模块依赖

```mermaid
flowchart TB
    Boot["DriftingLeaves-server<br/>com.xuan.DriftingLeavesApplication"]
    Common["DriftingLeaves-common<br/>响应、异常和通用工具"]
    Domain["DriftingLeaves-domain<br/>DTO、VO、实体、内部模型"]
    Boot -->|编译依赖| Common
    Boot -->|编译依赖| Domain
    Domain -->|ID 与邮箱工具| Common
    Boot --> HTTP["controller / interceptor / handler"]
    HTTP --> S["service 按业务分包"]
    HTTP --> O["resolver.SiteOriginResolver<br/>站点来源与路径校验"]
    S -.访问统计.-> O
    S --> M["mapper 按主实体分包"]
    M -->|MyBatis-Plus| DB
    M -->|自定义 SQL| XML["server 资源目录 mapper/*.xml"]
    XML --> DB[("MySQL · 30 表")]
    S --> IO["会话、缓存、邮件、文件存储"]
    IO --> Outside["Redis · SMTP · 本地或 OSS"]
    classDef blue fill:#e5f0ff,stroke:#4e76ad,color:#153452
    classDef green fill:#ddf5ec,stroke:#388a71,color:#143f33
    class Boot,Common,Domain blue
    class S,M,DB green
```

[业务写入与并发处理指南](../write-concurrency.md)说明请求鉴权、批量核对、事务回滚和并发覆盖的边界。[浏览采集](stats.md#analyticscontroller)和[站点资料编辑](site.md)展示了如何在读已提交的事务内回读结果。

**依赖方向**　domain 通过 common 复用 ID 解析和邮箱归一化，二者均不引用 server。common 定义异常和响应结构，server 负责 HTTP 状态映射、Spring Bean 装配和框架回调。Controller 只处理接入和输出。Service 负责事务、权限范围和用例。Mapper 负责数据读写。读模型可以跨表，写入要找到负责该数据的服务。三个站点、管理 Web 和 Android 共用一套业务服务。

## 2　按功能定位

| 分册 | HTTP | 主要业务包 | 最容易改错的边界 |
| --- | ---: | --- | --- |
| [账号与登录](access.md) | 16 | `auth` | 已接入 15 项，含[网页授权](access.md#oauthcontroller)、[三端个人中心](access.md#mecontroller)。创建账号仍为规划 |
| [博客与互动](blog.md) | 25 | `article`、`discussion`、`subscription` | 已接入[列表、详情与导航](blog.md#articlecontroller)共 3 项。阅读量与 PV 分开统计，其他 22 项仍为规划 |
| [写作与审核](admin.md) | 33 | `article`、`discussion`、`subscription` | [文章、回收站与订阅](admin.md#adminarticlecontroller)、分类标签及[评论和留言审核](admin.md#admincommentcontroller)共 33 项已接入 |
| [文件与音乐](media.md) | 18 | `media` | [文件库、预览、解析与删除](media.md#adminfilecontroller)及[后台预览与曲库](media.md#adminmusiccontroller)共 15 项已接入，公开文章附件、歌单与播放待开发 |
| [站点与简历](site.md) | 37 | `site` | [后台管理](site.md#adminconfigcontroller)与三站公开资料共 33 项已接入，公开友链和本人申请待接入 |
| [工作台与统计](stats.md) | 16 + WS | `stats` | [工作台](stats.md#admindashboardcontroller)、[访客与明细](stats.md#adminvisitorcontroller)、[后台报表](stats.md#adminstatisticscontroller)、采集、网页上报共 15 项及在线连接已接入。博客汇总待开发 |
| [用户与系统](system.md) | 30 | `system`、`auth` | [权限字典](system.md#adminpermissioncontroller)、[菜单树与同级排序](system.md#adminmenucontroller)、[角色授权](system.md#adminrolecontroller)、[账号、换绑、分配角色、批量操作和设备会话](system.md#adminusercontroller)、最后管理员、[授权表与权限规则](storage.md#authorization-policy)、[操作日志查询与清理](system.md#adminlogcontroller) |

## 3　一次请求经过哪些包

```mermaid
flowchart TD
    W["Web 或 Android"] --> B["interceptor.SessionInterceptor<br/>会话绑定与写请求账号核对"]
    B -.网页会话.-> Cred["security.session.SessionCredentials"]
    Cred --> Origin["resolver.SiteOriginResolver<br/>识别博客或管理站"]
    B --> Gate["config.SaTokenConfig<br/>路径和注解鉴权"]
    Gate --> A["security.authorization.SaTokenAuthorization"]
    A --> G["security.cache.SaTokenGrantCache<br/>仅请求内复用授权"]
    G --> Q["UserMapper.listGrants<br/>mapper/UserMapper.xml"]
    Q --> D
    Gate --> C["controller.*<br/>DTO 校验、粗粒度权限"]
    C --> I["service.业务包<br/>IXxxService"]
    I --> S["service.业务包.impl<br/>XxxServiceImpl 执行权限判断和事务"]
    S -.范围.-> A
    S -.授权写入.-> Guard["AdminGuard<br/>按整批结果核验最后管理员"]
    Guard --> M
    S --> M["mapper.* + XML<br/>按范围查询和条件更新"]
    M --> D[("MySQL")]
    S --> V["vo.* / Page 或文件流"]
    V --> R["Result / HTTP 响应"]
    C -.异常.-> E["server · handler.GlobalExceptionHandler"]
    S -.异常.-> E
    E --> R
    S -.提交成功.-> T["撤销会话、清理缓存、通知"]
```

| 边界 | 传递内容 | 不能遗漏的条件 |
| --- | --- | --- |
| HTTP → Controller | 路径、会话、查询、正文或文件 | 路径中的用户 ID 是目标，操作者取会话。公开读、可选身份和强制登录分开 |
| Controller → Service | 结构化请求和可信身份 | 动态字段授权留在同一处判断。Web 和手机不能复制两份写逻辑 |
| Service → Mapper | 已校验的 ID、筛选项、数据范围 | 写前核对全部目标，更新条件仍约束归属。本人查询不能通过传别人的 ID 扩权 |
| Mapper → Service → HTTP | 视图字段或受控流 | 公开作者只有 ID、昵称和头像。列表不返回密码、私密正文、存储凭据或原始授权快照 |
| [Markdown 处理](blog.md#markdown) | 原文、可见字数、展示 HTML 或附件引用 | `MarkdownProcessor` 按场景解析。文章返回原文，留言和简历分开过滤，附件校验不用自动链接扩展 |
| 数据库提交之后 | 受影响的账号、文章、文件 ID | 回滚不触发通知。鉴权失效、文件回收与邮件失败的处理见各分册 |

## 4　接口地址

`application.yml` 通过 `server.servlet.context-path` 设置 `/api`。控制器、拦截器、跨域过滤器和 WebSocket 注册均使用应用内路径。以站点资料为例，`SiteController` 声明 `/site`，浏览器请求 `GET /api/site`。三站通过 `/api/ws/online` 建立在线连接。

## 5　图里各名称怎么读

以 `GET /api/cv/experiences` 为例。`CvController.pagePublicExperiences` 通过 `service.site.IExperienceService` 调用 `pagePublicExperiences`，实现位于 `service.site.impl.ExperienceServiceImpl`。用 MyBatis-Plus 的 `experienceMapper.selectPage(...)` 按启用状态和经历类型分页，实现类渲染并过滤正文后返回 `Page<PublicExperienceVO>`。

[服务接口与实现类对照表](packages.md#services)列出已落地的源码。各分册按接口名标注服务调用。未开放的功能仅列规划，接口名不代表所有方法均已接入。

接口契约位于 `docs/api/`，空库初始化脚本位于 `db/init/`，两者均在运行资源目录之外。路径和字段以 [API 文档](../api/API.md) 为准，代码位置以本目录为准。接口数量与表数用于核对覆盖范围，不是以后新增功能的上限。
