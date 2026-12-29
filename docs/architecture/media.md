# 文件与音乐 · 接口与类

[架构导航](README.md) · [接口契约](../api/API_MEDIA.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

18 个 HTTP 操作中，文件管理已接入 7 个，涵盖文件库、上传、预览、展示图、音频解析和删除。见 [AdminFileController](../../DriftingLeaves-server/src/main/java/com/xuan/controller/admin/AdminFileController.java)、[FileServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/FileServiceImpl.java)。后台文章附件与曲库另有 8 项已接入。公开文章附件、公开歌单与播放 3 项为规划。

[文件库与音频识别](#adminfilecontroller) · [管理端预览](#adminfilecontentcontroller) · [公开资源读取](#filecontentcontroller) · [公开播放](#musiccontroller) · [曲库编辑与排序](#adminmusiccontroller)

## 文件生命周期与曲库职责

```mermaid
flowchart TD
    U["AdminFileController.uploadFile"] --> S["IFileService<br/>大小、用途和上传者"]
    S --> V["handler.FileUploadHandler"]
    V --> AV["AudioUtil"]
    V --> VF["model.media.ValidatedFile"]
    S --> FS["IFileStorageService"]
    FS --> FI{"FileStorageServiceImpl"}
    FI --> O["integration.AliOssClient"]
    FI --> L["本地存储目录"]
    S --> M["FileMapper"]
    S -->|登记前刷新授权| G["SaTokenAuthorization"]
    G --> UM["UserMapper"]
    S -->|上传与详情| A["IAudioMetadataService"]
    A --> FS
    A --> P["integration.AudioParser"]
    P --> AT["model.media.AudioTags"]
    A -->|内嵌封面和歌词| V
    A --> AM["AudioMetadataMapper"]
    A --> M
    T["IMusicService<br/>默认值与覆盖项"] --> A
    T --> R["IMediaReferenceService<br/>地址、上传者和用途"]
    AS["IArticleService"] -->|保存文章时检查引用| R
    R --> FS
    R --> M
    S -->|预览时核验实际引用| R
    R -->|按作者读取封面| AR["ArticleMapper"]
    R -->|未命中封面时读取原文| AC["ArticleContentMapper"]
    T --> TM["MusicMapper"]
    B["账号与展示资料服务"] -->|校验站内图片| S
```

```mermaid
sequenceDiagram
    participant C as AdminFileController
    participant S as IFileService
    participant F as FileMapper
    participant O as IFileStorageService
    participant A as IAudioMetadataService
    C->>S: delete(ids)
    S->>F: 核对整批文件的上传者范围
    loop 按请求顺序逐项处理
        S->>S: 重验会话和权限，失效时停止
        S->>F: 读取文件，核对上传者
        alt 没有记录
            S-->>S: 记录该项 404
        else 有权限且记录存在
            S->>O: 在事务外删除实际文件
            alt 存储异常
                S-->>S: 记录该项 503，保留数据库记录
            else 对象已删除或已不存在
                S->>F: 在独立事务内删除文件记录
                alt 删除行数为零
                    S-->>S: 记录该项 404
                else 删除的是音频
                    S->>A: 同一事务内删除解析结果，保留封面和歌词
                end
            end
        end
    end
    S-->>C: BatchFileResultsVO.results
```

- [IFileService](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/IFileService.java) 已接入原文件和展示图。后台按上传者核验，展示图检查公开分区和图片类型。授权后处理单段 Range，输出 200、206 或 416。HEAD 只检查可用性。后台文章预览由 `IMediaReferenceService.getArticleFile` 按作者范围读取文章 ID 和封面，含回收站。再按上传者范围查文件，封面命中时跳过正文，否则只读 Markdown 核验引用。校验用途后复用区间输出。公开文章和曲目文件读取待接入。
- 后台账号、站点展示资料与[本人资料](access.md#mecontroller)调用 `IFileService.checkPublicImage`，按展示图地址或配置的 OSS、CDN 直链校验文件，限 `public/images/` 下的 PNG、JPEG、WebP。使用他人的图片需要 `blog:file:query` 的 `ALL` 范围。账号和展示资料只保存地址，更换图片不会删除原文件。本站展示图只接受博客来源下的标准地址，不带查询串和片段。
- 上传时用 `FileUploadHandler` 校验上传表单、内嵌封面和歌词，并按存储配置解码和压缩图片，`AudioUtil` 核对音频容器或帧。只写服务端生成的随机文件名，展示图放 `public/images/`，受限文件放 `private/`。本地目录不做静态映射。仅当前 OSS 桶的展示图可用配置的 CDN，其他展示图使用博客来源下的绝对地址。
- 上传先校验并写存储，再在登记事务内清除请求授权副本，通过 `UserMapper.listGrants` 一次复查账号启用状态、后台入口和上传权限。撤权、删号或登记失败时尝试移除本次对象。上传审计使用 `create` 和 `blog:file`，不采集表单。详情按原音频 ID 读解析结果，按上传者范围一次查询封面和歌词的可见 ID，没有附件时跳过查询。上传和重解析在事务外读取音频临时副本。Ogg 先区分编码，Opus 标记为不支持，FLAC 按流编号取出数据并用页内采样位置换算时长。派生文件先写受限分区。重解析写回前复核授权、原文件、上传者和对象键。新附件与解析结果在同一事务登记，回滚时仅回收本轮新对象。
- `IAudioMetadataService` 通过存储服务和 Mapper 登记派生附件。`ParsedAudio` 汇总元数据与附件记录，`AudioAttachment` 保存附件字节和格式。`ValidatedFile` 只保存存储信息和可选的压缩图片，原始文件流由上传服务按需打开。重解析保留旧附件和已保存曲目，查询时隐藏已删除或不可见的封面、歌词。
- `FileServiceImpl.batchDeleteFiles` 先核验整批范围，再按项复核会话和权限。中途 401、403 停止并标记剩余项。删除不查使用关系，不对文件加显式行锁。原地址可能失效，业务资料保持原样。
- 实际对象删除后，数据库异常只回滚当前项的记录，返回单项 500。存储失败返回单项 503。两者都可按原 ID 重新删除，无需后台任务。重复请求按实际删除行数判断是否已删除。
- [MediaReferenceServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MediaReferenceServiceImpl.java) 通过 `MarkdownUtil.articleReferences` 提取图片和链接，保存与预览共用同一规则。附件解析只使用 CommonMark 基础语法。代码示例和裸地址不授权。依据 CommonMark 源码位置排除尖括号邮箱，显式协议和原生 HTML 引用仍要校验。按完整路径核对文章及文件 ID。本站文件 ID 与配置的 OSS、CDN 地址共用带上传者范围的文件查询。直链按存储类型、桶和对象键定位，再精确比较对象键。本站附件以存储服务检查可读性和长度，外链不联网。
- [MusicServiceImpl](../../DriftingLeaves-server/src/main/java/com/xuan/service/media/impl/MusicServiceImpl.java) 保存时按字段合并，手动清空也算覆盖。未传覆盖列表时保留原列表，空数组恢复本站音频的默认值。重新展示只校验保存的地址。重排在写入前后核对含隐藏曲目的 ID 集合，移出仅删曲目。
- **验证**　上传成功但解析失败仍可手填。重新解析保留人工覆盖。非公开文章不能用展示图路径绕过。删除部分失败仅重试失败项。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminfilecontroller"></a>

### 文件库与音频识别

`com.xuan.controller.admin.AdminFileController` · [接口字段](../api/API_MEDIA.md#files)

服务　`service.media.IFileService`、`service.media.IAudioMetadataService`　模型　`dto`、`vo.media`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/files`<br>查找文件 | `pageFiles`<br>`FileQueryDTO` | `IFileService.pageFiles`<br>File | `Page<FileVO>` | blog:file:query，按上传者 |
| `GET /admin/files/{fileId}`<br>查看文件和已解析音频 | `getFileById`<br>— | `IFileService.getFileById`<br>File · AudioMetadata | `FileDetailVO` | blog:file:query，按上传者 |
| `POST /admin/files`<br>上传单个文件 | `uploadFile`<br>`FileUploadDTO` | `IFileService.uploadFile`<br>File · AudioMetadata | `FileVO` | blog:file:upload |
| `POST /admin/files/{fileId}/reparse`<br>重新解析音频 | `reparseAudio`<br>— | `IAudioMetadataService.reparseAudio`<br>File · AudioMetadata | `AudioMetadataVO` | blog:file:query + upload，按范围交集 |
| `DELETE /admin/files`<br>删除文件 | `batchDeleteFiles`<br>`ids` | `IFileService.batchDeleteFiles`<br>File · AudioMetadata | `BatchFileResultsVO` | blog:file:delete，逐项事务 |

<a id="adminfilecontentcontroller"></a>

### 管理端预览

`com.xuan.controller.admin.AdminFileController` · [接口字段](../api/API_MEDIA.md#read)

服务　`service.media.IFileService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/files/{fileId}/content`<br>原文件 | `readOriginalFile`<br>`Range` | `IFileService.readOriginalFile`<br>File | `文件流` | blog:file:query |
| `GET /admin/articles/{articleId}/files/{fileId}/content`<br>后台文章 | `readArticleFile`<br>`Range` | `IFileService.readArticleFile`<br>Article · ArticleContent · File | `文件流` | blog:article:query + blog:file:query |

<a id="filecontentcontroller"></a>

### 公开资源读取

`com.xuan.controller.blog.FileContentController` · [接口字段](../api/API_MEDIA.md#read)

服务　`service.media.IFileService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/files/{fileId}/content`<br>博客文章 | `article`<br>`Range` | `IFileService.publicArticle`<br>Article · File | `文件流` | 公开文章且实际引用 |
| `GET /blog/music/files/{fileId}/content`<br>公开曲目 | `music`<br>`Range` | `IFileService.music`<br>Music · File | `文件流或 302` | 展示中曲目引用 |
| `GET /blog/display-images/{fileId}`<br>展示图 | `readDisplayImage`<br>`Range` | `IFileService.readDisplayImage`<br>File | `文件流` | 仅公开展示图，支持 HEAD |

<a id="musiccontroller"></a>

### 公开播放

`com.xuan.controller.blog.MusicController` · [接口字段](../api/API_MEDIA.md#music)

服务　`service.media.IMusicService`　模型　`dto`、`vo.media`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/music`<br>公开歌单 | `list`<br>`PageQueryDTO` | `IMusicService.publicList`<br>Music | `Page<TrackVO>` | 启用且可展示 |

<a id="adminmusiccontroller"></a>

### 曲库编辑与排序

`com.xuan.controller.admin.AdminMusicController` · [接口字段](../api/API_MEDIA.md#music)

服务　`service.media.IMusicService`　模型　`dto`、`vo.media`、`vo`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/music`<br>曲库 | `pageMusicTracks`<br>`CatalogPageQueryDTO` | `IMusicService.pageMusicTracks`<br>Music | `Page<AdminTrackVO>` | blog:music:query ALL |
| `POST /admin/music`<br>添加曲目 | `addMusicTrack`<br>`MusicFormDTO` | `IMusicService.addMusicTrack`<br>Music · AudioMetadata · File | `AdminTrackVO` | blog:music:create ALL，校验文件范围 |
| `PUT /admin/music/{musicId}`<br>保存曲目 | `updateMusicTrack`<br>`MusicFormDTO` | `IMusicService.updateMusicTrack`<br>Music · AudioMetadata · File | `AdminTrackVO` | blog:music:update ALL，校验文件范围 |
| `PUT /admin/music/status`<br>批量显隐 | `batchUpdateMusicStatus`<br>`BinaryStatusDTO` | `IMusicService.batchUpdateMusicStatus`<br>Music · File | `Void` | blog:music:update ALL，展示时复查 |
| `GET /admin/music/order`<br>读取完整顺序 | `getMusicOrder`<br>— | `IMusicService.getMusicOrder`<br>Music | `OrderItemVO[]` | blog:music:query + update ALL |
| `PUT /admin/music/order`<br>拖动排序 | `updateMusicOrder`<br>`IdListDTO` | `IMusicService.updateMusicOrder`<br>Music | `Void` | blog:music:update ALL |
| `DELETE /admin/music`<br>移出曲库 | `batchDeleteMusicTracks`<br>`ids` | `IMusicService.batchDeleteMusicTracks`<br>Music | `Void` | blog:music:delete ALL |
