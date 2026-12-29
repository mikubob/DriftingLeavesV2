# 文件与音乐

[总览](API.md) · [文件库](#files) · [预览与下载](#read) · [曲目和歌词](#music) · [音频识别](#metadata)

<a id="files"></a>

## 上传和文件库

**文件库五项均已接入**。管理网页 Cookie 或 Android Bearer 均先核验 `admin:access`。上传、重解析和删除均带 `X-Expected-User-Id`，上传者取登录账号。`blog:file` 按上传者限制范围。上传、查询、删除分别需要 `upload, query, delete`。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 查找文件 | `GET /admin/files` | 分页，`keyword?, uploaderId?, mimeType?` | `Page<File>` |
| 查看文件和已解析音频 | `GET /admin/files/{fileId}` | — | `File` 加 `metadata` |
| 上传单个文件 | `POST /admin/files` | 表单 `file, usage?, publicImage?` | 201 · `File` |
| 重新解析音频 | `POST /admin/files/{fileId}/reparse` | — | `AudioMetadata` |
| 删除文件 | `DELETE /admin/files` | `ids` | `results` 数组，每项 `{id,httpStatus,code,msg}` |

`File` 含 `fileId, uploaderId, originalName, storedName, mimeType, sizeBytes, storageType, createTime, usage, publicImage, url, previewUrl`。列表不传文件内容和解析结果。`keyword` 去首尾空白后 1～100 字，按原名或存储键字面包含匹配。`mimeType` 按完整类型匹配。`SELF` 仅本人，传他人 `uploaderId` 返回空页。按上传时间、文件 ID 倒序，详情不可见返回 404。上传使用 `multipart/form-data`，单次请求最多 129 MiB。用途默认按类型推断，指定时须与文件匹配。

| 文件 | 限制 | `usage` |
| --- | --- | --- |
| PNG、JPEG、WebP | 10 MiB，解码前限 2400 万像素，PNG、JPEG 可按配置压缩 | `IMAGE` 或 `ARTICLE_COVER, ARTICLE_IMAGE, MUSIC_COVER, AVATAR, LINK_AVATAR, EXPERIENCE_LOGO, ICON` |
| MP3、WAV、OGG、FLAC、M4A、AAC、OPUS | 128 MiB | `SONG`，先校验容器或帧，再[解析标签](#metadata) |
| LRC、TXT、JSON 歌词 | 1 MiB，UTF-8，检查对应格式 | `LYRIC` |

- 文件名最多 255 字且不能含路径或控制字符。扩展名、声明类型与内容须匹配。缺省类型或 `application/octet-stream` 也要检验内容。超限返回 413，不支持的扩展名或声明类型不匹配返回 415，空文件、损坏内容、用途不符等返回 400。存储服务不可用返回 503。
- LRC 至少一行以合法时间轴开头，如 `[00:10.50]`。JSON 为非空数组，每项含非负有限数值 `time` 和字符串 `text`。TXT 不得为空白，三种格式均拒绝非法 UTF-8 和非换行、制表的控制字符。
- 表单默认 `publicImage=0`，响应中 `publicImage` 为布尔值。文章中直接保存附件地址。正文或封面使用本站文章路径时先建草稿取得文章 ID。已知 ID 后可一次保存正文与发布状态。
- `publicImage=1` 仅限图片，上传后即公开。头像、图标和标志图使用展示图或合规外链。当前 OSS 桶配置 CDN 后，展示图的 `url` 为 CDN 直链。其他展示图返回博客来源下的绝对地址。其他文件无直链时 `url=null`。`previewUrl` 用于有权限的后台预览，不能写入公开正文。
- [本人头像](API_ACCESS.md#profile)、[后台账号头像](API_SYSTEM.md#users)与[站点名片、社交、经历、技能及友链图片](API_SITE.md#catalogs)由文件服务校验地址。本站展示图使用博客来源下的完整地址，不附加查询串或片段。使用展示图绝对地址或已配置的 OSS、CDN 直链时，核验公开分区、图片类型和上传者。使用他人上传的图须有 `blog:file:query` 的 `ALL` 范围。外链不发起网络请求。更换头像或删除账号时保留原文件。文件库返回 `/api/admin/files/{fileId}/content` 作为预览路径。后台预览和本站展示图均由服务端读取。
- 保留本地和 OSS 存储、图片压缩和可选 CDN。本站直链也核对文件及归属。固定公开直链可能被缓存，受限文件只能走带权限检查的读取路径。
- 删除前先校验请求和权限，未通过时整批返回 400、401、403 或 409（预期账号不符），不执行删除。已执行的批次返回 200 和按输入顺序排列的 `data.results`，逐项看 `httpStatus`。途中遇到 401 或 403 时停止，剩余项标记同一错误。只重试失败项。
- `ids` 为 1～100 个不同正整数，逗号分隔。本人范围混入他人上传的文件，整批拒绝。每项开始前复核会话、删除权限及上传者范围。允许删除使用中的文件，保留账号、站点资料、简历、友链、文章和曲目的原地址，管理端应提示相关内容可能失效。
- 先删除本地文件或 OSS 对象，存储失败返回单项 503 并保留记录。实际对象已不存在时继续清理数据库。每项单独提交，删除原音频时一并清除其解析结果，保留独立的封面和歌词。
- 数据库中没有文件记录或另一请求已删除该行，返回单项 404。数据库异常返回单项 500，回滚数据库变更，无法恢复实际文件。500、503 均可按原 ID 重试。

```json
{"code":"OK","msg":"批次已处理","data":{"results":[{"id":"7","httpStatus":200,"code":"OK","msg":"已删除"},{"id":"12","httpStatus":404,"code":"NOT_FOUND","msg":"文件不存在"}]},"errors":[]}
```

<a id="read"></a>

## 预览与下载

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 原文件 | `GET /admin/files/{fileId}/content` | `Range?` 请求头 | 文件流 |
| 后台文章 | `GET /admin/articles/{articleId}/files/{fileId}/content` | `Range?` 请求头 | 文件流 |
| 博客文章 | `GET /blog/articles/{articleId}/files/{fileId}/content` | `Range?` 请求头 | 文件流 |
| 公开曲目 | `GET /blog/music/files/{fileId}/content` | `Range?` 请求头 | 文件流或 302 |
| 展示图 | `GET /blog/display-images/{fileId}` | `Range?` 请求头 | 文件流 |

已接入后台原文件、后台文章附件和展示图。展示图须已标记为公开，支持用 HEAD 检查可用性，无响应体。不满足公开条件返回 404。

正文中的 Markdown 图片、显式链接、尖括号网址及原生 HTML 图片和链接按实际引用校验。裸写的路径或网址、普通邮箱及 `<author@example.com>` 不作为附件。显式 `mailto:`、FTP 等非 HTTP(S) 外链仍会被拒绝。

后台文章预览要求 `blog:article:query` 和 `blog:file:query`。分别按作者、上传者限定范围。核对封面或 Markdown 渲染出的图片与链接，不把代码示例、相似路径或其他文章的引用当作授权。范围外或无引用返回 404，不能借 Range 探测文件大小。

- 保存受限附件用 `/api/blog/articles/{articleId}/files/{fileId}/content` 或同一博客来源下的绝对地址。先创建草稿取得 ID。封面用 `ARTICLE_COVER`，插图用 `ARTICLE_IMAGE`，两处均可使用通用 `IMAGE`。公开图也可使用文件库返回的展示地址。站内文件必须在查询范围内，保存与发布都核对实际对象。
- 博客文章附件、公开歌单和曲目文件读取仍待接入。规划中，博客文章须公开且确实引用该文件，音乐文件须有展示中的曲目引用。

本站原文件、后台文章附件和展示图均先核验访问范围，限制缓存并返回 `Accept-Ranges: bytes`。整文件返回 200，单段 `Range: bytes=0-1023` 返回 206 和 `Content-Range`，支持开放结尾及后缀区间。越界、无效或多段返回 416 和 `Content-Range: bytes */总长度`，无响应体。文件记录存在但存储不可用返回 503。Android 分段预览每次携带管理站凭据。音乐校验通过后可跳转 CDN，禁止把本站凭据转发给外部地址。

<a id="music"></a>

## 曲目和歌词

曲库后台 7 项已接入。后台入口和 `blog:music` 对应操作均需 `ALL`。查询按标题、歌手或专辑字面包含匹配，关键词去首尾空白后 1～100 字。按排序值、ID 升序，指定 `id` 也返回分页。读取完整顺序同时检查 `query` 和 `update`，排序提交全部 ID，包含隐藏项。移出曲库保留音频、解析记录和附件。规划中的公开歌单只展示启用曲目，按 `sortOrder`、ID 升序。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 公开歌单 | `GET /blog/music` | 分页 | `Page<Track>` |
| 曲库 | `GET /admin/music` | 分页，`id?, keyword?, status?` | `Page<AdminTrack>` |
| 添加曲目 | `POST /admin/music` | `MusicForm` | 201 · `AdminTrack` |
| 保存曲目 | `PUT /admin/music/{musicId}` | `MusicForm` | `AdminTrack` |
| 批量显隐 | `PUT /admin/music/status` | `ids, status` | `null` |
| 读取完整顺序 | `GET /admin/music/order` | — | `OrderItem[]` |
| 拖动排序 | `PUT /admin/music/order` | `ids` | `null` |
| 移出曲库 | `DELETE /admin/music` | `ids` | `null` |

`MusicForm` 含 `title, artist, album, durationSeconds, coverUrl, audioUrl, lyricUrl, lyricType, overrideFields, sortOrder, status`。音频、标题必填。标题、歌手、专辑各最多 200 字，时长为 0～4294967295 整秒。歌手、专辑、时长和封面可空。歌词地址和格式同时填写或同时清空，格式为 `lrc, json, txt`。

`Track` 返回 `musicId` 及表单的生效值，省略 `status, overrideFields`。`AdminTrack` 再含 `audioFileId, status, overrideFields` 和维护时间。外链音频的 `audioFileId=null`。支持本站音乐路径、CDN 和外链。保存、重新展示时校验本站文件的查询范围、用途和可用性。解析出的封面与歌词跟随公开曲目授权。

- 音频、封面、歌词可使用 `/api/blog/music/files/{fileId}/content`。本地和当前 OSS、CDN 对象按 `blog:file:query` 的上传者范围核对，分别要求 `SONG`、`MUSIC_COVER` 或 `IMAGE`、`LYRIC`，歌词扩展名须与格式相同。外链只校验 HTTP(S) 网址，服务端不下载。
- 每次保存均提交 `audioUrl, sortOrder, status`。最终曲名必填。编辑省略 `overrideFields` 保留原覆盖列表，显式传 `null`、重复项或未知项返回 400。被覆盖字段省略时沿用保存值，传 `null` 清空可空字段。歌词两个字段要同时提交或同时省略。外链使用手填值，本站音频未覆盖项按下方规则重新合并。
- 重新展示只校验已保存地址，不用新解析结果替换曲目。文件缺失、越权、用途不符或存储暂不可用时整批失败，隐藏或移出仍可操作。

<a id="metadata"></a>

## 内嵌信息和手动覆盖

`AudioMetadata` 含 `audioFileId, parseStatus, parserVersion, parsedAt, errorCode, title, artist, album, durationSeconds, durationMs, coverFileId, coverUrl, lyricFileId, lyricUrl, lyricType`。文件详情只读最近结果，未解析为 `null`。可见的封面和歌词使用 `/api/blog/music/files/{fileId}/content` 路径，读取待公开音乐接口接入。上传音频后从详情读取结果。重新解析须同时满足文件查询和上传范围，更新默认值与附件 ID，不改已保存的曲目。

`parseStatus` 为 `READY`（成功）、`PARTIAL`（部分成功）、`EMPTY`（无标签）、`UNSUPPORTED`（AAC、Opus 含 OGG Opus）或 `FAILED`（解析失败）。支持 MP3、FLAC、M4A、OGG Vorbis、OGG FLAC 和 WAV。`durationSeconds` 取毫秒换算后的整数部分。解析失败仍可上传和手填。没有可用标签时也尽量提供时长。错误只返回分类码。封面和歌词沿用原上传者、存为受限文件，分别校验图片和 UTF-8 文本。重解析保留旧附件。删除封面或歌词后，详情对应的附件 ID、访问地址及已删歌词的类型返回 `null`。原文件暂不可读时返回 503 并保留上次结果。

- `overrideFields` 允许 `TITLE, ARTIST, ALBUM, DURATION, COVER, LYRIC`。只覆盖曲名和封面时传 `["TITLE","COVER"]`。歌词地址和格式作为一项。勾选后可显式清空可空字段。
- 本站音频保存时由服务端用最新识别结果补齐未覆盖字段，`[]` 恢复全部默认。无内嵌标题时可用文件名或手填标题，提交时加 `TITLE`。外链按手填值保存。
- 多首曲目可共用音频并各自保留覆盖值。客户端只展示默认值、标记手改项并提交表单，最终以保存响应为准。
