# 站点与简历 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

37 个 HTTP 操作。

[三站公共资料](#sitecontroller) · [公开简历](#cvcontroller) · [设置](#adminconfigcontroller) · [站长名片](#adminprofilecontroller) · [社交链接](#adminsocialcontroller) · [经历](#adminexperiencecontroller) · [技能](#adminskillcontroller) · [友链展示](#linkcontroller) · [本人申请](#linkapplicationcontroller) · [维护与审核友链](#adminlinkcontroller)

## 站点展示和个人账号的边界

```mermaid
flowchart LR
    S["SiteController"] --> A["SiteService<br/>只读组合"]
    A --> C["ConfigMapper<br/>公开 site 键"]
    A --> P["OwnerProfileMapper<br/>站长名片"]
    A --> L["SocialMapper<br/>展示中的社交链接"]
    E["CvController"] --> X["ExperienceService"]
    E --> K["SkillService"]
    X --> XM["ExperienceMapper<br/>按展示状态、类型分页"]
    K --> KM["SkillMapper<br/>仅查询公开字段"]
    U["MeController"] --> B["AccountService"]
    B --> D["UserMapper<br/>登录邮箱和账号资料"]
    T["AdminProfileController"] --> O["OwnerProfileService"]
    O --> P
```

```mermaid
flowchart TD
    U["本人申请"] --> G{"FriendLinkService<br/>用户绑定与当日限额"}
    G -->|可提交| W["同事务新增待审记录及更新配额"]
    G -->|已有绑定| C["409"]
    G -->|达到上限| R["429"]
    A["后台新增或换绑"] --> B["校验启用账号及唯一绑定"]
    B --> M["FriendLinkMapper"]
    W --> M
    M --> P["仅展示状态 1 的友链"]
```

- `GET /site` 只组合允许公开的字段，简历站不返回 site 设置。后台单项写入调用各自的服务。公开邮箱与账号绑定邮箱独立。
- 简历列表由 `SiteProperties.checkSource` 核验简历站来源，复用公开接口的封禁和限流。两个 Mapper 按排序值、主键升序分页。`ExperienceService` 仅渲染当前页的 Markdown，使用 jsoup 白名单过滤后写入 `htmlContent`。
- 为了避免排序覆盖分页以外的记录，经历和友链的排序读取只返回 `OrderItemVO`。技能与社交链接复用未过滤的完整列表。排序时检查完整 ID 集合。
- **验证**　后台绑定不消耗申请名额。撤回不返还次数。省略申请人保留原值，显式 `null` 解绑定。更改名片不影响登录或订阅。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="sitecontroller"></a>

### 三站公共资料

`com.xuan.controller.site.SiteController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#public)

服务　`service.site.SiteService`　模型　`vo.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /site`<br>三站公共资料 | `detail`<br>— | `SiteService.detail`<br>Config · OwnerProfile · Social | `SiteVO` | 站点公开字段白名单 |

<a id="cvcontroller"></a>

### 公开简历

`com.xuan.controller.site.CvController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#public)

服务　`service.site.ExperienceService`、`service.site.SkillService`　模型　`dto.site`、`vo.site`、`dto.page`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /cv/experiences`<br>简历经历 | `experiences`<br>`PublicExperienceQueryDTO` | `ExperienceService.publicList`<br>Experience | `Page<PublicExperienceVO>` | 简历站来源，仅展示项与过滤后的 HTML |
| `GET /cv/skills`<br>技能列表 | `skills`<br>`PageQueryDTO` | `SkillService.publicList`<br>Skill | `Page<PublicSkillVO>` | 简历站来源，仅展示项 |

<a id="adminconfigcontroller"></a>

### 设置

`com.xuan.controller.admin.AdminConfigController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#site)

服务　`service.site.ConfigService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/configs`<br>配置列表或指定键 | `list`<br>`configKey` | `ConfigService.list`<br>Config | `ConfigVO[]` | blog:config:query |
| `PUT /admin/configs/{configKey}`<br>保存配置 | `update`<br>`ConfigDTO` | `ConfigService.update`<br>Config | `ConfigVO` | blog:config:update |

<a id="adminprofilecontroller"></a>

### 站长名片

`com.xuan.controller.admin.AdminProfileController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#site)

服务　`service.site.OwnerProfileService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/profile`<br>查看名片 | `detail`<br>— | `OwnerProfileService.detail`<br>OwnerProfile | `AdminProfileVO` | site:ownerProfile:query ALL |
| `PUT /admin/profile`<br>保存名片 | `save`<br>`OwnerProfileDTO` | `OwnerProfileService.save`<br>OwnerProfile · FileReference | `AdminProfileVO` | site:ownerProfile:update ALL |

<a id="adminsocialcontroller"></a>

### 社交链接

`com.xuan.controller.admin.AdminSocialController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#socials)

服务　`service.site.SocialService`　模型　`dto`、`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/socials`<br>社交链接列表与当前顺序 | `list`<br>`CatalogQueryDTO` | `SocialService.list`<br>Social | `SocialVO[]` | home:social:query ALL |
| `POST /admin/socials`<br>新增社交链接 | `create`<br>`SocialDTO` | `SocialService.create`<br>Social · FileReference | `SocialVO` | home:social:create ALL |
| `PUT /admin/socials/{socialId}`<br>编辑社交链接 | `update`<br>`SocialDTO` | `SocialService.update`<br>Social · FileReference | `SocialVO` | home:social:update ALL |
| `PUT /admin/socials/status`<br>批量显隐 | `changeStatus`<br>`BinaryStatusDTO` | `SocialService.changeStatus`<br>Social | `Void` | home:social:update ALL |
| `PUT /admin/socials/order`<br>拖动排序 | `reorder`<br>`IdListDTO` | `SocialService.reorder`<br>Social | `Void` | home:social:update ALL |
| `DELETE /admin/socials`<br>删除社交链接 | `delete`<br>`BatchIdsDTO` | `SocialService.delete`<br>Social · FileReference | `Void` | home:social:delete ALL |

<a id="adminexperiencecontroller"></a>

### 经历

`com.xuan.controller.admin.AdminExperienceController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#experiences)

服务　`service.site.ExperienceService`　模型　`dto.site`、`vo.site`、`dto`、`vo`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/experiences`<br>经历列表 | `list`<br>`ExperienceQueryDTO` | `ExperienceService.list`<br>Experience | `Page<ExperienceVO>` | cv:experience:query ALL |
| `POST /admin/experiences`<br>新增经历 | `create`<br>`ExperienceDTO` | `ExperienceService.create`<br>Experience · FileReference | `ExperienceVO` | cv:experience:create ALL |
| `PUT /admin/experiences/{experienceId}`<br>编辑经历 | `update`<br>`ExperienceDTO` | `ExperienceService.update`<br>Experience · FileReference | `ExperienceVO` | cv:experience:update ALL |
| `PUT /admin/experiences/status`<br>批量显隐 | `changeStatus`<br>`BinaryStatusDTO` | `ExperienceService.changeStatus`<br>Experience | `Void` | cv:experience:update ALL |
| `GET /admin/experiences/order`<br>读取完整顺序 | `order`<br>— | `ExperienceService.order`<br>Experience | `OrderItemVO[]` | cv:experience:query + update ALL |
| `PUT /admin/experiences/order`<br>拖动排序 | `reorder`<br>`IdListDTO` | `ExperienceService.reorder`<br>Experience | `Void` | cv:experience:update ALL |
| `DELETE /admin/experiences`<br>删除经历 | `delete`<br>`BatchIdsDTO` | `ExperienceService.delete`<br>Experience · FileReference | `Void` | cv:experience:delete ALL |

<a id="adminskillcontroller"></a>

### 技能

`com.xuan.controller.admin.AdminSkillController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#skills)

服务　`service.site.SkillService`　模型　`dto`、`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/skills`<br>技能列表与当前顺序 | `list`<br>`CatalogQueryDTO` | `SkillService.list`<br>Skill | `SkillVO[]` | cv:skill:query ALL |
| `POST /admin/skills`<br>新增技能 | `create`<br>`SkillDTO` | `SkillService.create`<br>Skill · FileReference | `SkillVO` | cv:skill:create ALL |
| `PUT /admin/skills/{skillId}`<br>编辑技能 | `update`<br>`SkillDTO` | `SkillService.update`<br>Skill · FileReference | `SkillVO` | cv:skill:update ALL |
| `PUT /admin/skills/status`<br>批量显隐 | `changeStatus`<br>`BinaryStatusDTO` | `SkillService.changeStatus`<br>Skill | `Void` | cv:skill:update ALL |
| `PUT /admin/skills/order`<br>拖动排序 | `reorder`<br>`IdListDTO` | `SkillService.reorder`<br>Skill | `Void` | cv:skill:update ALL |
| `DELETE /admin/skills`<br>删除技能 | `delete`<br>`BatchIdsDTO` | `SkillService.delete`<br>Skill · FileReference | `Void` | cv:skill:delete ALL |

<a id="linkcontroller"></a>

### 友链展示

`com.xuan.controller.blog.LinkController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#links)

服务　`service.site.FriendLinkService`　模型　`dto.page`、`vo.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/links`<br>公开友链 | `list`<br>`PageQueryDTO` | `FriendLinkService.publicList`<br>FriendLink | `Page<PublicLinkVO>` | 仅展示项 |

<a id="linkapplicationcontroller"></a>

### 本人申请

`com.xuan.controller.me.LinkApplicationController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#links)

服务　`service.site.FriendLinkService`　模型　`vo.site`、`dto.site`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /me/link-application`<br>本人当前申请 | `current`<br>— | `FriendLinkService.currentApplication`<br>FriendLink | `LinkVO` | 博客登录，按申请人 |
| `POST /me/link-application`<br>提交申请 | `apply`<br>`LinkApplicationDTO` | `FriendLinkService.apply`<br>FriendLink · FileReference | `LinkVO` | 博客登录，按上海自然日限额 |
| `DELETE /me/link-application/{linkId}`<br>撤回本人申请 | `withdraw`<br>— | `FriendLinkService.withdraw`<br>FriendLink · FileReference | `Void` | 博客登录，本人绑定 |

<a id="adminlinkcontroller"></a>

### 维护与审核友链

`com.xuan.controller.admin.AdminLinkController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_SITE.md#links)

服务　`service.site.FriendLinkService`　模型　`dto.site`、`vo.site`、`vo`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/links`<br>友链列表 | `list`<br>`LinkQueryDTO` | `FriendLinkService.list`<br>FriendLink | `Page<AdminLinkVO>` | blog:link:query |
| `POST /admin/links`<br>新增友链 | `create`<br>`AdminLinkDTO` | `FriendLinkService.create`<br>FriendLink · User · FileReference | `AdminLinkVO` | blog:link:create |
| `PUT /admin/links/{linkId}`<br>编辑友链 | `update`<br>`AdminLinkDTO` | `FriendLinkService.update`<br>FriendLink · User · FileReference | `AdminLinkVO` | blog:link:update |
| `PUT /admin/links/status`<br>批量审核或下架 | `changeStatus`<br>`LinkStatusDTO` | `FriendLinkService.changeStatus`<br>FriendLink | `Void` | blog:link:update，可回待审 |
| `GET /admin/links/order`<br>读取完整顺序 | `order`<br>— | `FriendLinkService.order`<br>FriendLink | `OrderItemVO[]` | blog:link:query + update |
| `PUT /admin/links/order`<br>拖动排序 | `reorder`<br>`IdListDTO` | `FriendLinkService.reorder`<br>FriendLink | `Void` | blog:link:update |
| `DELETE /admin/links`<br>删除友链 | `delete`<br>`BatchIdsDTO` | `FriendLinkService.delete`<br>FriendLink · FileReference | `Void` | blog:link:delete |
