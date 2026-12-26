# 文件与音乐 · 接口与类

[架构导航](README.md) · [接口契约](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md) · [完整包树](packages.md) · [表和 SQL](storage.md) · [变更检查](changes.md)

18 个 HTTP 操作。

[文件库与音频识别](#adminfilecontroller) · [管理端预览](#adminfilecontentcontroller) · [公开资源读取](#filecontentcontroller) · [公开播放](#musiccontroller) · [曲库编辑与排序](#adminmusiccontroller)

## 文件生命周期与曲库职责

```mermaid
flowchart TD
    U["AdminFileController.upload"] --> S["IFileService<br/>大小、用途和上传者"]
    S --> FS{"FileStorage"}
    FS --> O["OssFileStorage → integration.oss.AliOssClient"]
    FS --> L["LocalFileStorage"]
    S --> M["FileMapper"]
    S -->|音频| A["IAudioMetadataService"]
    A --> P["AudioTagReader"]
    A --> AM["AudioMetadataMapper"]
    A --> R["IFileReferenceService"]
    T["IMusicService<br/>默认值与覆盖项"] --> AM
    T --> R
    T --> TM["MusicMapper"]
    B["IArticleService 和展示资料服务"] --> R
    R --> RM["FileReferenceMapper"]
```

```mermaid
sequenceDiagram
    participant C as AdminFileController
    participant S as IFileService
    participant R as FileReferenceMapper
    participant F as FileMapper
    participant O as FileStorage
    C->>S: delete(ids)
    loop 每个 ID 独立处理
        S->>R: 查所有来源，包括未公开和回收站
        alt 仍被引用
            R-->>S: 记录该项 409
        else 可以删除
            S->>F: 同事务登记待删项并删除文件记录
            S->>O: 提交后删除实际对象
            O-->>S: 成功才清待删项，失败可重试
        end
    end
    S-->>C: BatchFileResultsVO.results
```

- `IFileReadService` 根据原文件、后台文章、公开文章、公开曲目、展示图五种来源分别授权。先查权限和真实引用，再处理 Range。控制器负责 200、206、302、416 以及 HEAD 输出。
- B04 已接入 `IFileReferenceService.replaceAvatar`。展示图按 `/api/blog/display-images/{fileId}` 或配置的 OSS、CDN 直链查文件并锁定，限 `public/images/` 下的 PNG、JPEG、WebP。使用其他上传者的文件需要 `blog:file:query` 的 `ALL` 范围。按 `USER_AVATAR` 与账号 ID 替换关系，外链和清空仅释放原引用。B05 在删号事务内用 `removeAvatarReferences` 按账号 ID 字符串批量清除该来源，不动其他引用、原文件及 `blog_file_deletion` 任务。C 组上传、读取、删除仍在规划中。
- `IFileReferenceService` 校验本站文件与引用关系，不决定文章是否发布。`IAudioMetadataService` 只更新解析结果与派生附件，不回调 `IMusicService`。派生文件走底层存储与 Mapper，防止与 `IFileService` 循环调用。
- 单项事务可以在 `IFileService` 使用 Spring 事务模板划定，不依赖同类方法自调用触发事务。文件写入后数据库失败时清理未引用对象。批量执行途中凭据失效须停止。
- **验证**　上传成功但解析失败仍可手填。重新解析保留人工覆盖。非公开文章不能用展示图路径绕过。删除部分失败仅重试失败项。

## 接口逐项定位

路径省略 `/api`。标题是 Controller 的相对包名，表内方法属于该类。DTO、VO 仅列类名，括号外的路径参数仍按路由绑定。返回列省略 `Result`。Mapper 列省略 `Mapper` 后缀，列出主要读写点，含由协作服务访问的数据。校验与副作用见上图。

<a id="adminfilecontroller"></a>

### 文件库与音频识别

`com.xuan.controller.admin.AdminFileController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md#files)

服务　`service.media.IFileService`、`service.media.IAudioMetadataService`　模型　`dto.media`、`vo.media`、`dto`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/files`<br>查找文件 | `list`<br>`FileQueryDTO` | `IFileService.list`<br>File | `Page<FileVO>` | blog:file:query，按上传者 |
| `GET /admin/files/{fileId}`<br>查看文件和已解析音频 | `detail`<br>— | `IFileService.detail`<br>File · AudioMetadata | `FileDetailVO` | blog:file:query |
| `POST /admin/files`<br>上传单个文件 | `upload`<br>`FileUploadDTO` | `IFileService.upload`<br>File · AudioMetadata | `FileVO` | blog:file:upload |
| `POST /admin/files/{fileId}/reparse`<br>重新解析音频 | `reparse`<br>— | `IAudioMetadataService.reparse`<br>File · AudioMetadata · FileReference | `AudioMetadataVO` | blog:file:query + upload，按范围交集 |
| `DELETE /admin/files`<br>删除文件 | `delete`<br>`BatchIdsDTO` | `IFileService.delete`<br>File · FileReference · AudioMetadata | `BatchFileResultsVO` | blog:file:delete，逐项事务 |

<a id="adminfilecontentcontroller"></a>

### 管理端预览

`com.xuan.controller.admin.AdminFileContentController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md#read)

服务　`service.media.IFileReadService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/files/{fileId}/content`<br>原文件 | `original`<br>`Range` | `IFileReadService.original`<br>File | `文件流` | blog:file:query |
| `GET /admin/articles/{articleId}/files/{fileId}/content`<br>后台文章 | `article`<br>`Range` | `IFileReadService.adminArticle`<br>Article · FileReference · File | `文件流` | blog:article:query + blog:file:query |

<a id="filecontentcontroller"></a>

### 公开资源读取

`com.xuan.controller.blog.FileContentController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md#read)

服务　`service.media.IFileReadService`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/articles/{articleId}/files/{fileId}/content`<br>博客文章 | `article`<br>`Range` | `IFileReadService.publicArticle`<br>Article · FileReference · File | `文件流` | 公开文章且实际引用 |
| `GET /blog/music/files/{fileId}/content`<br>公开曲目 | `music`<br>`Range` | `IFileReadService.music`<br>Music · FileReference · File | `文件流或 302` | 展示中曲目引用 |
| `GET /blog/display-images/{fileId}`<br>展示图 | `image`<br>`Range` | `IFileReadService.image`<br>File | `文件流` | 仅公开展示图，支持 HEAD |

<a id="musiccontroller"></a>

### 公开播放

`com.xuan.controller.blog.MusicController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md#music)

服务　`service.media.IMusicService`　模型　`dto.page`、`vo.media`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /blog/music`<br>公开歌单 | `list`<br>`PageQueryDTO` | `IMusicService.publicList`<br>Music | `Page<TrackVO>` | 启用且可展示 |

<a id="adminmusiccontroller"></a>

### 曲库编辑与排序

`com.xuan.controller.admin.AdminMusicController` · [接口字段](../../DriftingLeaves-server/src/main/resources/API/API_MEDIA.md#music)

服务　`service.media.IMusicService`　模型　`dto.media`、`vo.media`、`dto`、`vo`

| 接口与用途 | 入口方法与输入 | 服务调用与数据源 | 输出 | 权限与限制 |
| --- | --- | --- | --- | --- |
| `GET /admin/music`<br>曲库 | `list`<br>`MusicQueryDTO` | `IMusicService.list`<br>Music | `Page<AdminTrackVO>` | blog:music:query ALL |
| `POST /admin/music`<br>添加曲目 | `create`<br>`MusicFormDTO` | `IMusicService.create`<br>Music · AudioMetadata · File · FileReference | `AdminTrackVO` | blog:music:create ALL，校验文件范围 |
| `PUT /admin/music/{musicId}`<br>保存曲目 | `update`<br>`MusicFormDTO` | `IMusicService.update`<br>Music · AudioMetadata · File · FileReference | `AdminTrackVO` | blog:music:update ALL，校验文件范围 |
| `PUT /admin/music/status`<br>批量显隐 | `changeStatus`<br>`BinaryStatusDTO` | `IMusicService.changeStatus`<br>Music · File · FileReference | `Void` | blog:music:update ALL，展示时复查 |
| `GET /admin/music/order`<br>读取完整顺序 | `order`<br>— | `IMusicService.order`<br>Music | `OrderItemVO[]` | blog:music:query + update ALL |
| `PUT /admin/music/order`<br>拖动排序 | `reorder`<br>`IdListDTO` | `IMusicService.reorder`<br>Music | `Void` | blog:music:update ALL |
| `DELETE /admin/music`<br>移出曲库 | `delete`<br>`BatchIdsDTO` | `IMusicService.delete`<br>Music · FileReference | `Void` | blog:music:delete ALL |
