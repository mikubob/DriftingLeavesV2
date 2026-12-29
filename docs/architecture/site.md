# 站点与简历 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_SITE.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

37 个 HTTP 操作，已接入三项公开查询和 30 个后台操作。公开友链与本人申请的四项操作仍在规划中。

[三站公共资料](#sitecontroller) · [公开简历](#cvcontroller) · [设置](#adminconfigcontroller) · [站长名片](#adminprofilecontroller) · [社交链接](#adminsocialcontroller) · [经历](#adminexperiencecontroller) · [技能](#adminskillcontroller) · [友链展示](#linkcontroller) · [本人申请](#linkapplicationcontroller) · [维护与审核友链](#adminlinkcontroller)

## 站点展示和个人账号的边界

```mermaid
flowchart LR
    S["SiteController"] --> A["ISiteService<br/>只读组合"]
    A --> C["ConfigMapper<br/>公开 site 键"]
    A --> P["OwnerProfileMapper<br/>站长名片"]
    A --> L["SocialMapper<br/>展示中的社交链接"]
    E["CvController"] --> X["IExperienceService"]
    E --> K["ISkillService"]
    X --> XM["ExperienceMapper<br/>按展示状态、类型分页"]
    K --> KM["SkillMapper<br/>仅查询公开字段"]
    U["MeController"] --> B["IAccountService"]
    B --> D["UserMapper<br/>登录邮箱和账号资料"]
    T["AdminProfileController"] --> O["IOwnerProfileService"]
    O --> P
```

```mermaid
flowchart TD
    U["本人申请（规划）"] --> G{"IFriendLinkService<br/>用户绑定与当日限额"}
    G -->|可提交| W["同事务新增待审记录及更新配额"]
    G -->|已有绑定| C["409"]
    G -->|达到上限| R["429"]
    A["后台新增或换绑"] --> B["校验启用账号及唯一绑定"]
    B --> M["FriendLinkMapper"]
    W --> M
    M --> P["公开展示状态 1 的友链（规划）"]
```

- `GET /site` 只组合允许公开的字段，简历站不返回 site 设置。后台单项写入调用各自的服务。公开邮箱与账号绑定邮箱独立。
- 简历列表由 `SiteOriginResolver.checkSource` 核验简历站来源，复用公开接口的封禁和限流。`UrlUtil.publicImageUrl` 过滤无效的技能图标和经历图片。两个 Mapper 按排序值、主键升序分页。`IExperienceService` 仅渲染当前页的 Markdown，由 `MarkdownProcessor.renderExperience` 保留表格、只读任务和自动网页链接，使用独立的 jsoup 白名单过滤后写入 `htmlContent`。简历允许 HTTP(S) 图片和链接，留言禁止图片。
- 为了避免排序覆盖分页以外的记录，经历和友链的排序读取只返回 `OrderItemVO`。技能与社交链接复用未过滤的完整列表。排序时检查完整 ID 集合。
- **并发删除**　社交链接、经历、技能和友链的编辑与批量改状态使用读已提交。编辑更新 0 行或批量更新少于所选数量时复查目标，允许原值保存。发现目标已删除则返回 404，整批回滚。
- **后台授权**　`SaTokenAuthorization` 复用本次请求的授权，按入口和操作核对写入范围。名片、社交、经历、技能均要求入口和相应操作为 `ALL`。配置和友链按操作码授权。专用顺序读取需要查询和编辑两项权限。
- **读取和存储**　三站公开资料和简历分页直接查库，响应为 `no-store`。配置只允许三种键。后台保存名片、标志图和头像时调用 `IFileService.checkPublicImage`，社交和技能的图标先经过 `SiteIconValidator`。删除文件保留展示资料中的地址。
- **友链**　`IFriendLinkService` 按当前页批量查询申请人的 ID 和昵称。新绑定先核对账号是否启用，唯一索引防止重复。下架不解绑，编辑省略申请人保留原值，显式 `null` 解绑。换绑和删号保留来源。后台操作不占用或返还申请次数。
- **回归**　[AdminSiteApiTest](../../DriftingLeaves-server/src/test/java/com/xuan/controller/admin/AdminSiteApiTest.java) 通过双端真实 HTTP 验证 30 项操作、撤权提交与回滚、并发换绑、整批回滚、审计与三站连续读取。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="sitecontroller"></a>

### 三站公共资料

`com.xuan.controller.site.SiteController` · [接口字段](../api/API_SITE.md#public)

服务　`service.site.ISiteService`　模型　`vo.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /site`<br>三站公共资料 | `getSite`<br>— | `ISiteService.getSite`<br>Config · OwnerProfile · Social | `SiteVO` | 站点公开字段白名单 |

<a id="cvcontroller"></a>

### 公开简历

`com.xuan.controller.site.CvController` · [接口字段](../api/API_SITE.md#public)

服务　`service.site.IExperienceService`、`service.site.ISkillService`　模型　`dto.site`、`vo.site`、`dto.page`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /cv/experiences`<br>简历经历 | `pagePublicExperiences`<br>`PublicExperienceQueryDTO` | `IExperienceService.pagePublicExperiences`<br>Experience | `Page<PublicExperienceVO>` | 简历站来源，仅展示项与过滤后的 HTML |
| `GET /cv/skills`<br>技能列表 | `pagePublicSkills`<br>`PageQueryDTO` | `ISkillService.pagePublicSkills`<br>Skill | `Page<PublicSkillVO>` | 简历站来源，仅展示项 |

<a id="adminconfigcontroller"></a>

### 设置

`com.xuan.controller.admin.AdminConfigController` · [接口字段](../api/API_SITE.md#site)

服务　`service.site.IConfigService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/configs`<br>配置列表或指定键 | `listSiteConfigs`<br>`configKey` | `IConfigService.listSiteConfigs`<br>Config | `ConfigVO[]` | blog:config:query |
| `PUT /admin/configs/{configKey}`<br>保存配置 | `updateSiteConfig`<br>`ConfigDTO` | `IConfigService.updateSiteConfig`<br>Config | `ConfigVO` | blog:config:update |

<a id="adminprofilecontroller"></a>

### 站长名片

`com.xuan.controller.admin.AdminProfileController` · [接口字段](../api/API_SITE.md#site)

服务　`service.site.IOwnerProfileService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/profile`<br>查看名片 | `getOwnerProfile`<br>— | `IOwnerProfileService.getOwnerProfile`<br>OwnerProfile | `AdminProfileVO` | site:ownerProfile:query ALL |
| `PUT /admin/profile`<br>保存名片 | `saveOwnerProfile`<br>`OwnerProfileDTO` | `IOwnerProfileService.saveOwnerProfile`<br>OwnerProfile · File | `AdminProfileVO` | site:ownerProfile:update ALL |

<a id="adminsocialcontroller"></a>

### 社交链接

`com.xuan.controller.admin.AdminSocialController` · [接口字段](../api/API_SITE.md#socials)

服务　`service.site.ISocialService`　模型　`dto`、`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/socials`<br>社交链接列表与当前顺序 | `listSocialLinks`<br>`CatalogQueryDTO` | `ISocialService.listSocialLinks`<br>Social | `SocialVO[]` | home:social:query ALL |
| `POST /admin/socials`<br>新增社交链接 | `addSocialLink`<br>`SocialDTO` | `ISocialService.addSocialLink`<br>Social · File | `SocialVO` | home:social:create ALL |
| `PUT /admin/socials/{socialId}`<br>编辑社交链接 | `updateSocialLink`<br>`SocialDTO` | `ISocialService.updateSocialLink`<br>Social · File | `SocialVO` | home:social:update ALL |
| `PUT /admin/socials/status`<br>批量显隐 | `batchUpdateSocialLinkStatus`<br>`BinaryStatusDTO` | `ISocialService.batchUpdateSocialLinkStatus`<br>Social | `Void` | home:social:update ALL |
| `PUT /admin/socials/order`<br>拖动排序 | `updateSocialLinkOrder`<br>`IdListDTO` | `ISocialService.updateSocialLinkOrder`<br>Social | `Void` | home:social:update ALL |
| `DELETE /admin/socials`<br>删除社交链接 | `batchDeleteSocialLinks`<br>查询串 `ids` | `ISocialService.batchDeleteSocialLinks`<br>Social | `Void` | home:social:delete ALL |

<a id="adminexperiencecontroller"></a>

### 经历

`com.xuan.controller.admin.AdminExperienceController` · [接口字段](../api/API_SITE.md#experiences)

服务　`service.site.IExperienceService`　模型　`dto.site`、`vo.site`、`dto`、`vo`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/experiences`<br>经历列表 | `pageExperiences`<br>`ExperienceQueryDTO` | `IExperienceService.pageExperiences`<br>Experience | `Page<ExperienceVO>` | cv:experience:query ALL |
| `POST /admin/experiences`<br>新增经历 | `addExperience`<br>`ExperienceDTO` | `IExperienceService.addExperience`<br>Experience · File | `ExperienceVO` | cv:experience:create ALL |
| `PUT /admin/experiences/{experienceId}`<br>编辑经历 | `updateExperience`<br>`ExperienceDTO` | `IExperienceService.updateExperience`<br>Experience · File | `ExperienceVO` | cv:experience:update ALL |
| `PUT /admin/experiences/status`<br>批量显隐 | `batchUpdateExperienceStatus`<br>`BinaryStatusDTO` | `IExperienceService.batchUpdateExperienceStatus`<br>Experience | `Void` | cv:experience:update ALL |
| `GET /admin/experiences/order`<br>读取完整顺序 | `getExperienceOrder`<br>— | `IExperienceService.getExperienceOrder`<br>Experience | `OrderItemVO[]` | cv:experience:query + update ALL |
| `PUT /admin/experiences/order`<br>拖动排序 | `updateExperienceOrder`<br>`IdListDTO` | `IExperienceService.updateExperienceOrder`<br>Experience | `Void` | cv:experience:update ALL |
| `DELETE /admin/experiences`<br>删除经历 | `batchDeleteExperiences`<br>查询串 `ids` | `IExperienceService.batchDeleteExperiences`<br>Experience | `Void` | cv:experience:delete ALL |

<a id="adminskillcontroller"></a>

### 技能

`com.xuan.controller.admin.AdminSkillController` · [接口字段](../api/API_SITE.md#skills)

服务　`service.site.ISkillService`　模型　`dto`、`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/skills`<br>技能列表与当前顺序 | `listSkills`<br>`CatalogQueryDTO` | `ISkillService.listSkills`<br>Skill | `SkillVO[]` | cv:skill:query ALL |
| `POST /admin/skills`<br>新增技能 | `addSkill`<br>`SkillDTO` | `ISkillService.addSkill`<br>Skill · File | `SkillVO` | cv:skill:create ALL |
| `PUT /admin/skills/{skillId}`<br>编辑技能 | `updateSkill`<br>`SkillDTO` | `ISkillService.updateSkill`<br>Skill · File | `SkillVO` | cv:skill:update ALL |
| `PUT /admin/skills/status`<br>批量显隐 | `batchUpdateSkillStatus`<br>`BinaryStatusDTO` | `ISkillService.batchUpdateSkillStatus`<br>Skill | `Void` | cv:skill:update ALL |
| `PUT /admin/skills/order`<br>拖动排序 | `updateSkillOrder`<br>`IdListDTO` | `ISkillService.updateSkillOrder`<br>Skill | `Void` | cv:skill:update ALL |
| `DELETE /admin/skills`<br>删除技能 | `batchDeleteSkills`<br>查询串 `ids` | `ISkillService.batchDeleteSkills`<br>Skill | `Void` | cv:skill:delete ALL |

<a id="linkcontroller"></a>

### 友链展示（规划）

`com.xuan.controller.blog.LinkController` · [接口字段](../api/API_SITE.md#links)

服务　`service.site.IFriendLinkService`　模型　`dto.page`、`vo.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/links`<br>公开友链 | `list`<br>`PageQueryDTO` | `IFriendLinkService.publicList`<br>FriendLink | `Page<PublicLinkVO>` | 仅展示项 |

<a id="linkapplicationcontroller"></a>

### 本人申请（规划）

`com.xuan.controller.me.LinkApplicationController` · [接口字段](../api/API_SITE.md#links)

服务　`service.site.IFriendLinkService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/link-application`<br>本人当前申请 | `current`<br>— | `IFriendLinkService.currentApplication`<br>FriendLink | `LinkVO` | 博客登录，按申请人 |
| `POST /me/link-application`<br>提交申请 | `apply`<br>`LinkApplicationDTO` | `IFriendLinkService.apply`<br>FriendLink · File | `LinkVO` | 博客登录，按上海自然日限额 |
| `DELETE /me/link-application/{linkId}`<br>撤回本人申请 | `withdraw`<br>— | `IFriendLinkService.withdraw`<br>FriendLink | `Void` | 博客登录，本人绑定 |

<a id="adminlinkcontroller"></a>

### 维护与审核友链

`com.xuan.controller.admin.AdminLinkController` · [接口字段](../api/API_SITE.md#links)

服务　`service.site.IFriendLinkService`　模型　`dto.site`、`vo.site`、`vo`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/links`<br>友链列表 | `pageFriendLinks`<br>`LinkQueryDTO` | `IFriendLinkService.pageFriendLinks`<br>FriendLink · User | `Page<AdminLinkVO>` | blog:link:query |
| `POST /admin/links`<br>新增友链 | `addFriendLink`<br>`AdminLinkDTO` | `IFriendLinkService.addFriendLink`<br>FriendLink · User · File | `AdminLinkVO` | blog:link:create |
| `PUT /admin/links/{linkId}`<br>编辑友链 | `updateFriendLink`<br>`AdminLinkDTO` | `IFriendLinkService.updateFriendLink`<br>FriendLink · User · File | `AdminLinkVO` | blog:link:update |
| `PUT /admin/links/status`<br>批量审核或下架 | `batchUpdateFriendLinkStatus`<br>`LinkStatusDTO` | `IFriendLinkService.batchUpdateFriendLinkStatus`<br>FriendLink | `Void` | blog:link:update，可回待审 |
| `GET /admin/links/order`<br>读取完整顺序 | `getFriendLinkOrder`<br>— | `IFriendLinkService.getFriendLinkOrder`<br>FriendLink | `OrderItemVO[]` | blog:link:query + update |
| `PUT /admin/links/order`<br>拖动排序 | `updateFriendLinkOrder`<br>`IdListDTO` | `IFriendLinkService.updateFriendLinkOrder`<br>FriendLink | `Void` | blog:link:update |
| `DELETE /admin/links`<br>删除友链 | `batchDeleteFriendLinks`<br>查询串 `ids` | `IFriendLinkService.batchDeleteFriendLinks`<br>FriendLink | `Void` | blog:link:delete |
