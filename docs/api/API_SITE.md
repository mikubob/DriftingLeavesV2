# 站点、简历与友链

[总览](API.md) · [公开页面](#public) · [设置](#site) · [社交链接](#socials) · [经历](#experiences) · [技能](#skills) · [友链](#links) · [歌单](API_MEDIA.md#music)

**已接入**　三站公开资料、两项简历查询和 30 个后台操作。各表路径统一加 `/api` 前缀。公开友链与本人申请共 4 项仍在规划中。

管理网页携带管理站来源和 Cookie，Android 携带 Bearer。写入均传 `X-Expected-User-Id`，缺少返回 400，账号不符返回 409。先查 `admin:access` 和[操作权限](API.md#ownership)，标注 `ALL` 的操作要求入口和对应权限均为 `ALL`。保存使用完整表单，显式传 `null` 清空可空字段。单条保存时，未声明的表单字段返回 400。

<a id="public"></a>

## 主页、博客和简历

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 三站公共资料 | `GET /site` | — | `site, profile, socials` |
| 简历经历 | `GET /cv/experiences` | 分页，`experienceType?` | `Page<PublicExperience>` |
| 技能列表 | `GET /cv/skills` | 分页 | `Page<PublicSkill>` |

`site` 取公开设置的 `configValue`，仅主页和博客在 `isPublic=1` 时返回，简历站或未公开时为 `null`。`profile` 为 `Profile`，未设置时为 `null`。`socials` 是公开社交链接数组。三站用当前来源读取，不把私有配置传给前端过滤。

两个简历列表只接受简历站来源，按 `Origin` 核验，缺省时使用 `Referer`。只查询启用记录，按 `sortOrder`、ID 升序[分页](API.md#forms)。未传 `experienceType` 时展示全部类型，传入时按 0 教育、1 工作或实习、2 项目筛选后计数。

- `PublicExperience` 含 `experienceId, experienceType, title, subtitle, logoUrl, htmlContent, startDate, endDate, sortOrder`。副标题和图片可空，日期使用[全局日期格式](../../README.md#时间处理)，默认 `yyyy-MM-dd`，`endDate=null` 表示至今。正文由服务端渲染 Markdown，只返回清理后的 HTML。支持表格、只读任务状态（☑、☐）和自动网页链接。已有链接的标题和代码示例中的网址不自动加链接。链接和图片只允许 HTTP(S)，不保留输入控件或事件属性。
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

- `blog:config` 管理配置，`Config` 在提交字段上增加 `configKey, updateTime`。`configValue` 为最多 16 KiB 的 JSON 对象，不存机密。只允许下表三种键。策略变化不追改历史审核结果。按配置键升序返回已保存项，指定未知键返回 400。保存时必须提交表中完整字段，`description` 外层说明可为 `null`，最多 255 字。按序列化后的 UTF-8 字节数计算大小。互动策略只接受 `isPublic=0`，开启公开标记返回 400。
- `site:ownerProfile` 要求 `ALL`。`Profile` 为 `nickname, tagline, description, avatar, website, publicEmail, githubUrl, location`，昵称 1～64 字，标语和所在地最多 100 字，简介最多 500 字。除昵称和标语外均可空。`AdminProfile` 增加 `profileId` 和维护时间。公开邮箱与登录邮箱互不修改。标语可传空字符串，邮箱最多 254 字。网址采用 HTTP(S) 绝对地址。

| 键 | `configValue` | 限制 |
| --- | --- | --- |
| `site` | `title, description, icp, publicSecurityRecord, startDate` | 标题 1～100 字，描述最多 500 字，两个备案号各最多 100 字，建站日期采用全局日期格式，可空 |
| `comment` | `enabled, reviewRequired`，均为布尔值 | 固定私有，控制文章评论 |
| `message` | `enabled, reviewRequired`，均为布尔值 | 固定私有，控制留言板。关闭后[后台回复](API_ADMIN.md#review)返回 409，已有留言仍可审核 |

例如 `PUT /api/admin/configs/site` 可提交以下内容。

```json
{
  "configValue": {
    "title": "DriftingLeaves",
    "description": "记录与分享",
    "icp": "",
    "publicSecurityRecord": "",
    "startDate": null
  },
  "description": "公开站点资料",
  "isPublic": 1
}
```

<a id="catalogs"></a>

## 展示列表

以下表单都含 `sortOrder, status`。单条保存含显示状态和排序值。批量显隐和拖动排序按[批量与排序规则](API.md#forms)提交。后台记录在表单上增加各自的 ID 和维护时间。社交、经历和技能的后台操作需要各自的 `ALL` 权限。

- **筛选和排序**　四类列表的 `keyword` 去除首尾空白后为 1～100 字，按名称或经历标题字面包含匹配。筛选条件取交集，按排序值、ID 升序。经历和友链用专用顺序读取，同时检查查询和编辑权限。社交和技能使用未筛选列表。保存顺序提交所有状态的完整 ID 字符串数组，成功从 0 编号，ID 缺失、重复或多余返回 400。同一组 ID 的顺序变化无法据此识别。普通批量操作限 1～100 个不同 ID，缺少目标返回 404，整批不写入。编辑和批量显隐会检查更新时目标是否仍在。重复保存原值或重复设置相同状态均可成功。
- **图片**　名片与友链头像、经历标志、技能和社交图标沿用[文件库展示图规则](API_MEDIA.md#files)。本人可使用自己上传的公开图，使用他人上传的图片要求 `blog:file:query` 的 `ALL` 授权。后台预览路径不可用。删除使用中的图片会保留原地址，重新保存时须清空或换图。
- **图标键**　社交和技能共用 [`app.icon-keys`](../../DriftingLeaves-server/src/main/resources/application.yml)，按大小写精确匹配，部署时与前端已注册的键同步。默认值为 `github,gitee,gitlab,mail,email,qq,wechat,weibo,bilibili,zhihu,telegram,linkedin,twitter,website,rss,java,spring,springboot,mysql,redis,sql,git,docker,linux,html,css,javascript,typescript,vue,react,python,kotlin,android`。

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

`home:social`。`SocialForm` 另含 `name, icon, url`。名称 1～64 字，图标用已注册键、公开图片或 `null`。链接另允许仅含一个邮箱的 `mailto:`，例如 `mailto:hello@example.com`，不附加主题、抄送或其他参数。记录 ID 为 `socialId`。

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

`/admin/links` 系列已接入。表中前四项为后续规划，现阶段不提供公开列表、本人申请及撤回入口。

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

- `blog:link` 管理友链。`AdminLinkForm` 在申请字段和展示列表公共字段上增加 `applicantId?`，编辑省略保留原绑定，传 `null` 解绑。新绑定须选启用账号，不存在或已停用返回 400。已有绑定的账号停用后可以保留或解绑。后台新增固定为 `ADMIN`，表单不得传 `source`。绑定冲突返回 `409 UNIQUE_CONFLICT`，指向 `applicantId`。下架保留绑定，解绑或删除释放绑定名额，不改变当日申请次数。名称 1～100 字，说明最多 255 字，头像与说明可空。状态 0 待审、1 展示、2 驳回或下架。友链允许批量改回待审。
- `Link` 为申请字段加 `linkId, status, sortOrder` 和维护时间。`AdminLink` 增加 `source, applicant`。`source` 只取 `APPLICATION`（博客申请）或 `ADMIN`（后台创建），可按这两种来源筛选。换绑或删除申请人账号不改变来源。`applicant` 为 `{userId,nickname}` 或 `null`。`PublicLink` 只含已展示记录的申请字段、ID 和排序值。
- **申请流程规划**　博客申请人由会话确定，初始待审。每个账号限一条绑定记录（含后台绑定），已存在时返回 409。撤回、删除或解绑释放名额。按上海自然日每账号最多成功申请 3 次，超限返回 429 和距次日零点的 `Retry-After`。删除不返还次数，后台绑定不计。
