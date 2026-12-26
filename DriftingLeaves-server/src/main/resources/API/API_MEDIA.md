# 文件与音乐

[总览](API.md) · [文件库](#files) · [预览与下载](#read) · [曲目和歌词](#music) · [音频识别](#metadata)

<a id="files"></a>

## 上传和文件库

`blog:file` 按上传者限制范围。上传、查询、删除分别需要 `upload, query, delete`。

| 操作 | 方法与路径 | 参数 | 返回内容 |
| --- | --- | --- | --- |
| 查找文件 | `GET /admin/files` | 分页，`keyword?, uploaderId?, mimeType?` | `Page<File>` |
| 查看文件和已解析音频 | `GET /admin/files/{fileId}` | — | `File` 加 `metadata` |
| 上传单个文件 | `POST /admin/files` | 表单 `file, usage?, publicImage?` | 201 · `File` |
| 重新解析音频 | `POST /admin/files/{fileId}/reparse` | — | `AudioMetadata` |
| 删除文件 | `DELETE /admin/files` | `ids` | `results` 数组，每项 `{id,httpStatus,code,msg}` |

`File` 含 `fileId, uploaderId, originalName, storedName, mimeType, sizeBytes, storageType, createTime, usage, publicImage, url, previewUrl`。列表不传文件内容。上传使用 `multipart/form-data`，单次请求最多 129 MiB。用途默认按类型推断，指定时须与文件匹配。

| 文件 | 限制 | `usage` |
| --- | --- | --- |
| PNG、JPEG、WebP | 10 MiB，校验解码，可按配置压缩 | `IMAGE` 或 `ARTICLE_COVER, ARTICLE_IMAGE, MUSIC_COVER, AVATAR, LINK_AVATAR, EXPERIENCE_LOGO, ICON` |
| MP3、WAV、OGG、FLAC、M4A、AAC、OPUS | 128 MiB | `SONG`，上传时解析标签 |
| LRC、TXT、JSON 歌词 | 1 MiB，UTF-8，检查对应格式 | `LYRIC` |

- 表单默认 `publicImage=0`，响应中 `publicImage` 为布尔值。保存文章时登记附件引用。正文或封面使用本站文章路径时先建草稿取得文章 ID。已知 ID 后可一次保存正文与发布状态。
- `publicImage=1` 仅限图片，上传后即公开。头像、图标和标志图使用展示图或合规外链。展示图的 `url` 可直接使用，未配置 CDN 时返回下表展示图的绝对地址。其他文件无直链时 `url=null`。`previewUrl` 用于有权限的后台预览，不能写入公开正文。
- [后台账号头像](API_SYSTEM.md#users)已接入引用维护。使用展示图绝对地址或已配置的 OSS、CDN 直链时，核验公开分区、图片类型和上传者。使用他人上传的图须有 `blog:file:query` 的 `ALL` 范围。外链不发起网络请求。删除账号仅释放对应头像引用，保留原文件及其他引用。已移出文件库的存储清理任务保留原上传者 ID，继续用于重试范围校验。上传和展示图读取仍在规划中。
- 保留本地和 OSS 存储、图片压缩和可选 CDN。本站直链也核对文件、归属和引用。固定公开直链可能被缓存，受限文件只能走带权限检查的读取路径。
- 删除前先校验请求和权限，未通过时整批返回 400、401 或 403，不执行删除。已执行的批次返回 200 和按输入顺序排列的 `data.results`，逐项看 `httpStatus`。途中遇到 401 或 403 时停止，剩余项标记同一错误。只重试失败项。
- 单项 409 表示文件仍被引用。草稿、回收站、私密文章、隐藏曲目、展示资料和解析结果的引用都算在内。删除业务记录只解除引用。

```json
{"code":"OK","msg":"批次已处理","data":{"results":[{"id":"7","httpStatus":200,"code":"OK","msg":"已删除"},{"id":"12","httpStatus":409,"code":"RESOURCE_IN_USE","msg":"文件仍被引用"}]},"errors":[]}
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

后台文章同时满足文章与文件查询范围。博客文章须公开且确实引用该文件。音乐文件须有展示中的曲目引用。展示图须已标记为公开，支持用 HEAD 检查可用性，无响应体。不满足公开条件返回 404。

整文件返回 200，单段 `Range: bytes=0-1023` 返回 206 和 `Content-Range`，越界返回 416。Android 分段预览每次携带管理站凭据。音乐校验通过后可跳转 CDN，禁止把本站凭据转发给外部地址。

<a id="music"></a>

## 曲目和歌词

`blog:music` 的后台操作需要对应 `ALL` 权限。公开歌单只展示启用曲目，按 `sortOrder`、ID 升序。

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

<a id="metadata"></a>

## 内嵌信息和手动覆盖

`AudioMetadata` 含 `audioFileId, parseStatus, parserVersion, parsedAt, errorCode, title, artist, album, durationSeconds, durationMs, coverFileId, coverUrl, lyricFileId, lyricUrl, lyricType`。文件详情只读最近结果，未解析为 `null`。重新解析须同时满足文件查询和上传范围，更新默认值与派生引用，不改已保存的曲目。

`parseStatus` 为 `READY`（成功）、`PARTIAL`（部分成功）、`EMPTY`（无标签）、`UNSUPPORTED`（AAC、Opus 含 OGG Opus）或 `FAILED`（解析失败）。支持 MP3、FLAC、M4A、非 Opus 的 OGG 和 WAV。`durationSeconds` 取毫秒换算后的整数部分。解析失败仍可上传和手填。

- `overrideFields` 允许 `TITLE, ARTIST, ALBUM, DURATION, COVER, LYRIC`。只覆盖曲名和封面时传 `["TITLE","COVER"]`。歌词地址和格式作为一项。勾选后可显式清空可空字段。
- 本站音频保存时由服务端用最新识别结果补齐未覆盖字段，`[]` 恢复全部默认。无内嵌标题时可用文件名或手填标题，提交时加 `TITLE`。外链按手填值保存。
- 多首曲目可共用音频并各自保留覆盖值。客户端只展示默认值、标记手改项并提交表单，最终以保存响应为准。
