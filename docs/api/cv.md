# DriftingLeaves CV 简历接口设计

简历页读取[经历](#experiences)、[技能](#skills)和[社交链接](./home.md#social)。页面展示成功后记录一次访问，切换页内标签无需重复上报。访问和在线登记始终使用 `CV` 及同一浏览器 UUID。[后台分站统计](./admin.md#stats)单独计算简历的 PV 和 UV，文章排行固定返回 `[]`。

[1. 简历展示](#resume)　[共用接口](#shared)

**调用约定**

- 请求路径已含基址 `/api`。公开访问，无需登录。可选的 `Authorization: Bearer <token>` 只识别博客令牌，后台令牌不关联访问身份。
- HTTP 接口统一返回 `code`、`msg`、`data`。HTTP 状态与 `code` 相同。200 成功，400 参数错误，401 未登录或凭据失效，403 无权访问，404 未找到，409 数据冲突，429 请求过于频繁，500 服务异常。
- HTTP 业务接口响应携带 `Cache-Control: no-store`，浏览器和代理不得缓存。
- IP 被封禁时，HTTP 业务请求返回 403 和“当前 IP 已被封禁”，在线登记和心跳也会被拒绝。解封或到期后自动放行。
- 业务 ID 为正整数，后端使用 `Long`，前端使用 `number`。JSON 中的 ID 和 ID 数组元素均不加引号，可空 ID 保留 `null`。访问上报和在线登记使用浏览器生成的 UUID 字符串 `visitorKey`。
- 数量、大小和状态使用 JSON 数字。枚举只接受表中列出的值。超过 `9007199254740991` 的整数在 JavaScript 中可能丢失精度。
- 访问上报的站点、路径与 UUID 按[访问和心跳约定](./home.md#traffic)校验。HTTP 上报格式错误或字段超长返回 400，WebSocket 握手参数错误返回 400，连接建立后使用关闭码。
- 跨域请求须来自允许的站点。按需携带 `Authorization`、`Content-Type`、`Accept`。
- 日期时间统一使用北京时间，精确到秒，格式为 `yyyy-MM-dd HH:mm:ss`。纯日期格式为 `yyyy-MM-dd`。
- 展示列表一次返回全部数据，无需分页。可空项用 `null` 表示，本端没有资料编辑接口。
- 响应表中的“非必须”允许值为空。嵌套行属于上一级对象或数组元素。

**失败样例**

```json
{
  "code": 403,
  "msg": "当前 IP 已被封禁",
  "data": null
}
```

<a id="shared"></a>
**共用接口**

| 用途 | 调用 | 参数与响应 |
| --- | --- | --- |
| 可见社交链接和图标 | `GET /api/social-links` | [Home 1.2](./home.md#social) |
| 页面成功打开后上报一次 | `POST /api/page-views` | [Home 2.1](./home.md#views) |
| 登记在线访客并发送心跳 | `WS /api/ws/visitor` | [Home 2.2](./home.md#heartbeat) |

访问上报和 WebSocket 握手的 `Origin` 须与 `DL_CV_URL` 同源，详见[来源校验](./home.md#traffic)。站点传 `CV`。社交链接按返回顺序展示，按动作类型打开网址、发送邮件、展示二维码或复制账号。自定义图标或二维码为空时跳过对应图片，签名过期后重新请求列表。

`POST /api/page-views` 请求样例

```json
{
  "site": "CV",
  "visitorKey": "4a79c217-462a-43b4-85ef-7eb97e059938",
  "pagePath": "/",
  "referrerHost": null
}
```

WebSocket 握手示例

```text
wss://cv.example.com/api/ws/visitor?site=CV&visitorKey=4a79c217-462a-43b4-85ef-7eb97e059938
```

连接成功即登记，每 30 秒发送纯文本 `ping`，服务端回复 `pong`。同站多标签页只计一人，最后一个连接关闭时立即离线。详见[访客登记与重连](./home.md#heartbeat)。

仅 `POST /api/page-views` 成功时返回以下结果。

```json
{
  "code": 200,
  "msg": "success",
  "data": null
}
```

<a id="resume"></a>
## 1. 简历展示

简历图片与[社交链接](./home.md#social)中的自定义图片均直接使用返回地址，内置图标按名称加载。经历 Logo 为空时跳过。后台维护用的对象键和预览字段不在公开响应中返回。

两个接口都按组排序，再按组内条目排序。各层按 `orderNum` 升序，同序按 ID 升序。隐藏条目和没有可见条目的组不展示，没有数据时返回 `[]`。

<a id="experiences"></a>
### 1.1 按类型查询经历

#### 1.1.1 基本信息

> 请求路径：/api/cv/experiences
>
> 请求方式：GET
>
> 接口描述：按类型及组内顺序返回可见经历，隐藏空类型。详情只返回由 Markdown 渲染并过滤的 HTML。
>
> 访问权限：公开

没有可见经历时返回 `[]`。未填写详情时 `contentHtml` 为 `null`。Logo 示例省略签名参数，过期后重新请求列表。

接口日期精确到日。前端将 `2025-09-01` 显示为 `2025.09.01`，结束日期为空时显示“2025.09.01 至今”。

#### 1.1.2 请求参数

无

请求参数样例：

```http
GET /api/cv/experiences
```

#### 1.1.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 经历类型列表 |
| \|- typeId | number | 必须 | 经历类型 ID |
| \|- typeName | string | 必须 | 经历类型名称 |
| \|- experiences | object[] | 必须 | 该类型的经历 |
| \|- \|- id | number | 必须 | 经历 ID |
| \|- \|- title | string | 必须 | 标题 |
| \|- \|- subtitle | string | 非必须 | 副标题 |
| \|- \|- logo | string | 非必须 | 经历 Logo 签名地址，有效期 1 小时，文件删除后为空 |
| \|- \|- externalUrl | string | 非必须 | HTTP(S) 外链 |
| \|- \|- startDate | string | 必须 | 开始日期 |
| \|- \|- endDate | string | 非必须 | 结束日期，空表示至今 |
| \|- \|- contentHtml | string | 非必须 | 由 Markdown 渲染并过滤的 HTML |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "typeId": 11,
      "typeName": "项目经历",
      "experiences": [
        {
          "id": 101,
          "title": "山野手记",
          "subtitle": "独立开发",
          "logo": "https://img.example.com/cv/field.webp",
          "externalUrl": "https://example.com/field",
          "startDate": "2025-09-01",
          "endDate": null,
          "contentHtml": "<p>开发了<strong>路线检索</strong>功能。</p>"
        },
        {
          "id": 102,
          "title": "城市地图",
          "subtitle": null,
          "logo": null,
          "externalUrl": null,
          "startDate": "2024-03-01",
          "endDate": "2025-08-31",
          "contentHtml": null
        }
      ]
    }
  ]
}
```

**常见错误**　403 表示当前 IP 已被封禁。

<a id="skills"></a>
### 1.2 按分组查询技能

#### 1.2.1 基本信息

> 请求路径：/api/cv/skills
>
> 请求方式：GET
>
> 接口描述：一次取回分组和组内可见技能。内置图标按名称加载，自定义图标直接使用图片地址。
>
> 访问权限：公开

熟练度按百分比展示，0 和 100 都是有效值。没有可见技能时返回 `[]`。

内置图标按名称加载。自定义图片地址有效期 1 小时，过期后重新请求列表。文件删除后保留技能，`icon` 返回 `null`，前端跳过图片。示例省略签名参数。

#### 1.2.2 请求参数

无

请求参数样例：

```http
GET /api/cv/skills
```

#### 1.2.3 响应数据

参数格式：application/json

参数说明：

| 参数名 | 类型 | 是否必须 | 备注 |
| --- | --- | --- | --- |
| code | number | 必须 | 响应码，200 表示成功 |
| msg | string | 必须 | 提示信息 |
| data | object[] | 必须 | 技能分组列表 |
| \|- groupId | number | 必须 | 技能分组 ID |
| \|- groupName | string | 必须 | 技能分组名称 |
| \|- skills | object[] | 必须 | 该组的技能 |
| \|- \|- id | number | 必须 | 技能 ID |
| \|- \|- name | string | 必须 | 技能名称 |
| \|- \|- description | string | 非必须 | 技能说明 |
| \|- \|- proficiency | number | 必须 | 熟练度，0 到 100 的整数 |
| \|- \|- iconType | number | 必须 | 1 内置图标，2 自定义图片 |
| \|- \|- icon | string | 非必须 | 内置图标名或图片签名地址，文件删除后为空 |

响应数据样例：

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "groupId": 21,
      "groupName": "后端开发",
      "skills": [
        {
          "id": 201,
          "name": "Java",
          "description": "编写 Web 接口",
          "proficiency": 85,
          "iconType": 2,
          "icon": "https://img.example.com/cv/java.webp"
        },
        {
          "id": 202,
          "name": "MySQL",
          "description": null,
          "proficiency": 80,
          "iconType": 1,
          "icon": "mysql"
        }
      ]
    }
  ]
}
```

**常见错误**　403 表示当前 IP 已被封禁。
