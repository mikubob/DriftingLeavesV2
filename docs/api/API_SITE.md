# 站点、简历与友链

[总览](API.md) · [公开页面](#public) · [设置](#site) · [社交链接](#socials) · [经历](#experiences) · [技能](#skills) · [友链](#links) · [歌单](API_MEDIA.md#music)

<a id="public"></a>

## 主页、博客和简历

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 三站公共资料 | `GET /site` | — | `site, profile, socials` |
| 简历经历 | `GET /cv/experiences` | 分页，`experienceType?` | `Page<PublicExperience>` |
| 技能列表 | `GET /cv/skills` | 分页 | `Page<PublicSkill>` |

`site` 取公开设置的 `configValue`，仅主页和博客在 `isPublic=1` 时返回，简历站或未公开时为 `null`。`profile` 为 `Profile`，未设置时为 `null`。`socials` 是公开社交链接数组。三站用当前来源读取，不把私有配置传给前端过滤。

两个简历列表只接受简历站来源，按 `Origin` 核验，缺省时使用 `Referer`。只查询启用记录，按 `sortOrder`、ID 升序[分页](API.md#forms)。未传 `experienceType` 时展示全部类型，传入时按 0 教育、1 工作或实习、2 项目筛选后计数。

- `PublicExperience` 含 `experienceId, experienceType, title, subtitle, logoUrl, htmlContent, startDate, endDate, sortOrder`。副标题和图片可空，日期格式为 `yyyy-MM-dd`，`endDate=null` 表示至今。正文由服务端渲染 Markdown 并过滤不安全的 HTML，不返回原文。
- `PublicSkill` 含 `skillId, name, description, icon, sortOrder`。说明与图标可空，图标为前端图标键或公开图片地址。

简历站通过[浏览采集](API_STATS.md#views)和[在线票据](API_STATS.md#online)上报 `siteCode="cv"`，浏览记录的 `articleId` 为 `null`。即使携带博客会话也按匿名访客处理。

<a id="site"></a>

## 站点设置和站长名片

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 配置列表或指定键 | `GET /admin/configs` | `configKey?` | `Config[]` |
| 保存配置 | `PUT /admin/configs/{configKey}` | `configValue, description, isPublic` | `Config` |
| 查看名片 | `GET /admin/profile` | — | `AdminProfile` 或 `null` |
| 保存名片 | `PUT /admin/profile` | `Profile` | `AdminProfile` |

- `blog:config` 管理配置，`Config` 在提交字段上增加 `configKey, updateTime`。`configValue` 为最多 16 KiB 的 JSON 对象，不存机密。只允许下表三种键。策略变化不追改历史审核结果。
- `site:ownerProfile` 要求 `ALL`。`Profile` 为 `nickname, tagline, description, avatar, website, publicEmail, githubUrl, location`，昵称 1～64 字，标语和所在地最多 100 字，简介最多 500 字。除昵称和标语外均可空。`AdminProfile` 增加 `profileId` 和维护时间。公开邮箱与登录邮箱互不修改。

| 键 | `configValue` | 限制 |
| --- | --- | --- |
| `site` | `title, description, icp, publicSecurityRecord, startDate` | 标题 1～100 字，描述最多 500 字，两个备案号各最多 100 字，日期可空 |
| `comment` | `enabled, reviewRequired`，均为布尔值 | 固定私有，控制文章评论 |
| `message` | `enabled, reviewRequired`，均为布尔值 | 固定私有，控制留言板 |

<a id="catalogs"></a>

## 展示列表

以下表单都含 `sortOrder, status`。单条保存含显示状态和排序值。批量显隐和拖动排序按[批量与排序规则](API.md#forms)提交。后台记录在表单上增加各自的 ID 和维护时间。社交、经历和技能的后台操作需要各自的 `ALL` 权限。

<a id="socials"></a>

### 社交链接

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 社交链接列表与当前顺序 | `GET /admin/socials` | `id?, keyword?, status?` | `Social[]` |
| 新增社交链接 | `POST /admin/socials` | `SocialForm` | 201 · `Social` |
| 编辑社交链接 | `PUT /admin/socials/{socialId}` | `SocialForm` | `Social` |
| 批量显隐 | `PUT /admin/socials/status` | `ids, status` | `null` |
| 拖动排序 | `PUT /admin/socials/order` | `ids` | `null` |
| 删除社交链接 | `DELETE /admin/socials` | `ids` | `null` |

`home:social`。`SocialForm` 另含 `name, icon, url`。名称 1～64 字，图标用已注册键、公开图片或 `null`。链接另允许仅含一个邮箱的 `mailto:`。记录 ID 为 `socialId`。

<a id="experiences"></a>

### 简历经历

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 经历列表 | `GET /admin/experiences` | 分页，`id?, keyword?, status?, experienceType?` | `Page<Experience>` |
| 新增经历 | `POST /admin/experiences` | `ExperienceForm` | 201 · `Experience` |
| 编辑经历 | `PUT /admin/experiences/{experienceId}` | `ExperienceForm` | `Experience` |
| 批量显隐 | `PUT /admin/experiences/status` | `ids, status` | `null` |
| 读取完整顺序 | `GET /admin/experiences/order` | — | `OrderItem[]` |
| 拖动排序 | `PUT /admin/experiences/order` | `ids` | `null` |
| 删除经历 | `DELETE /admin/experiences` | `ids` | `null` |

`cv:experience`。`ExperienceForm` 另含 `experienceType, title, subtitle, logoUrl, content, startDate, endDate`。0 教育、1 工作或实习、2 项目。标题 1～200 字，副标题最多 200 字。副标题和图片可空。正文为非空 Markdown，最多 65535 字节。开始日期必填，结束日期不得早于开始日期，至今填 `null`。记录 ID 为 `experienceId`。

<a id="skills"></a>

### 技能

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 技能列表与当前顺序 | `GET /admin/skills` | `id?, keyword?, status?` | `Skill[]` |
| 新增技能 | `POST /admin/skills` | `SkillForm` | 201 · `Skill` |
| 编辑技能 | `PUT /admin/skills/{skillId}` | `SkillForm` | `Skill` |
| 批量显隐 | `PUT /admin/skills/status` | `ids, status` | `null` |
| 拖动排序 | `PUT /admin/skills/order` | `ids` | `null` |
| 删除技能 | `DELETE /admin/skills` | `ids` | `null` |

`cv:skill`。`SkillForm` 另含 `name, description, icon`。名称 1～64 字，说明最多 500 字，说明与图标可空。记录 ID 为 `skillId`。

<a id="links"></a>

## 友链和本人申请

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 公开友链 | `GET /blog/links` | 分页 | `Page<PublicLink>` |
| 本人当前申请 | `GET /me/link-application` | — | `Link` 或 `null` |
| 提交申请 | `POST /me/link-application` | `linkName, url, avatar?, description?` | 201 · `Link` |
| 撤回本人申请 | `DELETE /me/link-application/{linkId}` | — | `null` |
| 友链列表 | `GET /admin/links` | 分页，`id?, keyword?, status?, source?, applicantId?` | `Page<AdminLink>` |
| 新增友链 | `POST /admin/links` | `AdminLinkForm` | 201 · `AdminLink` |
| 编辑友链 | `PUT /admin/links/{linkId}` | `AdminLinkForm` | `AdminLink` |
| 批量审核或下架 | `PUT /admin/links/status` | `ids, status` | `null` |
| 读取完整顺序 | `GET /admin/links/order` | — | `OrderItem[]` |
| 拖动排序 | `PUT /admin/links/order` | `ids` | `null` |
| 删除友链 | `DELETE /admin/links` | `ids` | `null` |

- `blog:link` 管理友链。`AdminLinkForm` 在申请字段和展示列表公共字段上增加 `applicantId?`，编辑省略保留原绑定，传 `null` 解绑。新绑定须选启用账号。名称 1～100 字，说明最多 255 字，头像与说明可空。状态 0 待审、1 展示、2 驳回或下架。友链允许批量改回待审。
- `Link` 为申请字段加 `linkId, status, sortOrder` 和维护时间。`AdminLink` 增加 `source, applicant`。`source` 只取 `APPLICATION`（博客申请）或 `ADMIN`（后台创建），可按这两种来源筛选。换绑或删除申请人账号不改变来源。`applicant` 为 `{userId,nickname}` 或 `null`。`PublicLink` 只含已展示记录的申请字段、ID 和排序值。
- 博客申请人由会话确定，初始待审。每个账号限一条绑定记录（含后台绑定），已存在时返回 409。撤回、删除或解绑释放名额。按上海自然日每账号最多成功申请 3 次，超限返回 429 和距次日零点的 `Retry-After`。删除不返还次数，后台绑定不计。
