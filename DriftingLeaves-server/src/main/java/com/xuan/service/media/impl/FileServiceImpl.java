package com.xuan.service.media.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.config.properties.AliOssProperties;
import com.xuan.config.properties.SiteProperties;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.FileQueryDTO;
import com.xuan.dto.FileUploadDTO;
import com.xuan.entity.media.BlogFile;
import com.xuan.entity.system.SysUser;
import com.xuan.enumeration.DataScope;
import com.xuan.handler.FileUploadHandler;
import com.xuan.mapper.media.AudioMetadataMapper;
import com.xuan.mapper.media.FileMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.model.media.ParsedAudio;
import com.xuan.model.media.ValidatedFile;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.article.IArticleService;
import com.xuan.service.media.IAudioMetadataService;
import com.xuan.service.media.IFileService;
import com.xuan.service.media.IFileStorageService;
import com.xuan.service.media.IMediaReferenceService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.media.BatchFileResultsVO.Item;
import com.xuan.vo.media.BatchFileResultsVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.URI;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 文件库管理、受控预览与公开展示图。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl implements IFileService {

    private static final String DISPLAY_PATH = "/api/blog/display-images/";

    private final IArticleService articleService;
    private final IMediaReferenceService mediaReferenceService;
    private final FileMapper fileMapper;
    private final AudioMetadataMapper audioMetadataMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final TransactionTemplate transactionTemplate;
    private final IAudioMetadataService audioMetadataService;
    private final UserMapper userMapper;
    private final FileUploadHandler fileUploadHandler;
    private final IFileStorageService fileStorageService;
    private final ObjectProvider<AliOssProperties> aliOssPropertiesProvider;
    private final SiteProperties siteProperties;

    /** 前端注册的图标键。 */
    @Value("${app.icon-keys}")
    private Set<String> iconKeys;

    @Override
    @Transactional(readOnly = true)
    public IPage<FileVO> pageFiles(FileQueryDTO fileQueryDTO) {
        // 1. 本人范围和表单中的上传者条件取交集，分页总数也按这个范围统计。
        boolean self = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        Long uploaderId = fileQueryDTO.getUploaderId();
        String keyword = LikeUtil.escape(fileQueryDTO.getKeyword());
        String mime = fileQueryDTO.getMimeType() == null ? null : fileQueryDTO.getMimeType().toLowerCase(Locale.ROOT);
        Page<BlogFile> files = fileMapper.selectPage(
                new Page<>(fileQueryDTO.getPage(), fileQueryDTO.getPageSize()),
                new LambdaQueryWrapper<BlogFile>()
                    .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong())
                    .eq(uploaderId != null, BlogFile::getUploaderId, uploaderId)
                    .eq(mime != null, BlogFile::getMimeType, mime)
                    .and(keyword != null, names -> names
                            .like(BlogFile::getOriginalName, keyword)
                            .or()
                            .like(BlogFile::getObjectKey, keyword))
                    .orderByDesc(BlogFile::getCreateTime, BlogFile::getFileId));

        // 2. 列表不读文件流和音频标签，只返回可展示的字段。
        return files.convert(file -> fillFile(new FileVO(), file));
    }

    @Override
    @Transactional(readOnly = true)
    public FileDetailVO getFileById(Long fileId) {
        // 1. 无权访问和文件不存在返回相同的结果。
        boolean self = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        BlogFile file = getReadableFile(fileId, self);

        // 2. 先确认音频可见，再读最近一次解析结果和可见的派生附件。
        FileDetailVO detail = new FileDetailVO();
        fillFile(detail, file);
        if (file.getMimeType().startsWith("audio/")) {
            detail.setMetadata(audioMetadataService.getAudioMetadata(fileId, self));
        }
        return detail;
    }

    @Override
    public FileVO uploadFile(MultipartFile file, FileUploadDTO uploadDTO) {
        // 1. 无论上传权限范围如何，上传者始终取当前账号，原名不参与路径拼接。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
        long userId = StpUtil.getLoginIdAsLong();
        ValidatedFile upload = fileUploadHandler.validate(file, uploadDTO);
        String key = upload.getDirectory() + UUID.randomUUID() + "." + upload.getExtension();
        BlogFile record = BlogFile.builder()
                .uploaderId(userId)
                .originalName(file.getOriginalFilename())
                .objectKey(key)
                .mimeType(upload.getMimeType())
                .uploadUsage(upload.getUsage())
                .sizeBytes(BigInteger.valueOf(upload.getSizeBytes()))
                .build();

        // 2. 存储失败时不登记文件。异常只记类别，避免泄露本地路径和云端请求信息。
        boolean stored = false;
        byte[] compressed = upload.getCompressed();
        try (InputStream input = compressed == null ? file.getInputStream() : new ByteArrayInputStream(compressed)) {
            fileStorageService.storeFile(record, input);
            stored = true;
        } catch (IOException | RuntimeException ex) {
            if (stored || "oss".equals(record.getStorageType())) {
                fileStorageService.discardFile(record);
            }
            log.warn("文件写入失败，异常={}", ex.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "文件存储暂不可用");
        }

        // 3. 标签提取和派生文件写入都放在事务外，解析失败仍保留有效原文件。
        ParsedAudio audio = record.getMimeType().startsWith("audio/")
                ? audioMetadataService.parseUploadedAudio(record, file) : null;

        // 4. 写入存储后再次确认上传者存在且启用。
        try {
            transactionTemplate.executeWithoutResult(status -> {
                SysUser uploader = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                        .select(SysUser::getUserId, SysUser::getStatus)
                        .eq(SysUser::getUserId, userId));
                if (uploader == null || !Integer.valueOf(1).equals(uploader.getStatus())) {
                    throw new NotPermissionException("account:enabled");
                }

                // 5. 存储或解析期间可能被撤权，不能沿用上传开始前的权限。
                saTokenAuthorization.clearRequestGrants(userId);
                saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
                if (fileMapper.insert(record) == 0) {
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "文件登记失败");
                }
                if (audio != null) {
                    audioMetadataService.replaceAudioMetadata(record.getFileId(), audio);
                }
            });
        } catch (RuntimeException ex) {
            if (audio != null) {
                audio.getAttachments().forEach(fileStorageService::discardFile);
            }
            fileStorageService.discardFile(record);
            throw ex;
        }
        return fillFile(new FileVO(), record);
    }

    @Override
    public void checkIcon(String icon) {
        if (icon != null && !iconKeys.contains(icon)) {
            checkPublicImage(icon);
        }
    }

    @Override
    public void checkPublicImage(String url) {
        if (url == null) {
            return;
        }
        URI uri = URI.create(url);

        // 1. 先检查网址，拒绝包含 ../ 等会改变实际访问路径的地址。
        if (!UrlUtil.isWebUrl(uri) || !uri.normalize().equals(uri)) {
            throw new IllegalArgumentException("展示图地址不合法");
        }
        String path = uri.getPath();
        AliOssProperties aliOssProperties = aliOssPropertiesProvider.getIfAvailable();
        LambdaQueryWrapper<BlogFile> query = new LambdaQueryWrapper<BlogFile>()
                .select(BlogFile::getFileId, BlogFile::getUploaderId, BlogFile::getObjectKey, BlogFile::getMimeType);

        // 2. OSS 和 CDN 直链按存储位置查文件，展示图接口按文件 ID 查。
        if (aliOssProperties != null && aliOssProperties.isStorageHost(uri)) {
            if (path.length() < 2 || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("请使用公开展示图直链");
            }
            query.eq(BlogFile::getStorageType, "oss")
                    .eq(BlogFile::getBucket, aliOssProperties.getBucketName())
                    .eq(BlogFile::getObjectKey, path.substring(1));
        } else if (path.startsWith(DISPLAY_PATH)) {
            String fileId = path.substring(DISPLAY_PATH.length());
            if (!UrlUtil.origin(uri).equals(UrlUtil.origin(siteProperties.getBlogBaseUrl()))
                    || !path.equals(uri.getRawPath()) || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("请使用本站展示图地址");
            }
            query.eq(BlogFile::getFileId, IdUtil.parseId(fileId));
        } else if (path.startsWith("/api/admin/") || path.startsWith("/api/blog/") || path.startsWith("/api/me/")) {
            throw new IllegalArgumentException("接口地址不能用作公开展示图");
        } else {
            // 普通外链不查站内文件，也不由服务器下载图片。
            return;
        }

        // 3. 只允许公开图片。使用他人的图片还需全部范围的查询权限。
        BlogFile file = fileMapper.selectOne(query);
        if (file == null || !file.isDisplayImage()
                || (file.getUploaderId() != StpUtil.getLoginIdAsLong()
                && saTokenAuthorization.dataScope("blog:file:query") != DataScope.ALL)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "展示图不存在");
        }
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BatchFileResultsVO batchDeleteFiles(List<Long> fileIds) {
        IdUtil.requireIds(fileIds);

        // 1. 本人范围混入他人文件时整批拒绝，不能先删除前面的文件。
        long userId = StpUtil.getLoginIdAsLong();
        if (getFileDeleteScope() == DataScope.SELF && fileMapper.exists(new LambdaQueryWrapper<BlogFile>()
                .in(BlogFile::getFileId, fileIds)
                .ne(BlogFile::getUploaderId, userId))) {
            throw new NotPermissionException("blog:file:delete");
        }

        // 2. 单项失败不影响其他文件。会话或权限失效时不再访问后续文件。
        List<Item> results = new ArrayList<>(fileIds.size());
        Item stopped = null;
        for (Long fileId : fileIds) {
            if (stopped != null) {
                results.add(new Item(fileId, stopped.getHttpStatus(), stopped.getCode(), stopped.getMsg()));
                continue;
            }
            Item item = deleteSingleFile(fileId, userId);
            results.add(item);
            if (item.getHttpStatus() == 401 || item.getHttpStatus() == 403) {
                stopped = item;
            }
        }
        return new BatchFileResultsVO(results);
    }

    /**
     * 先删除实际文件，再单独提交这项的数据库变更。失败时可以按原 ID 重试。
     *
     * @param fileId 文件 ID
     * @param userId 发起删除的账号 ID
     * @return 当前文件的处理结果
     */
    private Item deleteSingleFile(Long fileId, long userId) {
        try {
            // 1. 每项开始前重新核验会话和授权，越权时不能访问存储。
            if (!Long.toString(userId).equals(StpUtil.getLoginIdByToken(StpUtil.getTokenValue()))) {
                return new Item(fileId, 401, "UNAUTHORIZED", "请先登录或重新登录");
            }
            saTokenAuthorization.clearRequestGrants(userId);
            DataScope scope = getFileDeleteScope();
            BlogFile file = fileMapper.selectById(fileId);
            if (file == null) {
                return new Item(fileId, 404, "NOT_FOUND", "文件不存在");
            }
            if (scope == DataScope.SELF && file.getUploaderId() != userId) {
                throw new NotPermissionException("blog:file:delete");
            }

            // 2. 存储删除失败时保留原记录和解析结果。对象已经不存在时继续清理数据库。
            try {
                fileStorageService.deleteFile(file);
            } catch (IOException | RuntimeException ex) {
                log.warn("删除存储文件失败，文件 ID={}，异常={}", fileId, ex.getClass().getSimpleName());
                return new Item(fileId, 503, "SERVICE_UNAVAILABLE", "文件存储暂不可用，请重试");
            }

            // 3. 以实际删除行数判断是否已被其他请求删除。只清理原音频的解析结果，保留独立附件。
            return transactionTemplate.execute(status -> {
                if (fileMapper.deleteById(fileId) == 0) {
                    return new Item(fileId, 404, "NOT_FOUND", "文件不存在");
                }
                if (file.getMimeType().startsWith("audio/")) {
                    audioMetadataMapper.deleteById(fileId);
                }
                return new Item(fileId, 200, "OK", "已删除");
            });
        } catch (NotLoginException ex) {
            return new Item(fileId, 401, "UNAUTHORIZED", "请先登录或重新登录");
        } catch (NotPermissionException ex) {
            return new Item(fileId, 403, "FORBIDDEN", "无权执行该操作");
        } catch (RuntimeException ex) {
            log.warn("删除文件记录失败，文件 ID={}，异常={}", fileId, ex.getClass().getSimpleName());
            return new Item(fileId, 500, "INTERNAL_SERVER_ERROR", "删除文件记录失败，请重试");
        }
    }

    /**
     * 文件删除只要求后台入口和删除权限，不能借查询权限扩大范围。
     *
     * @return 两项权限共同允许的范围
     */
    private DataScope getFileDeleteScope() {
        return saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:delete");
    }

    /**
     * 组装文件摘要，只有公开分区中的图片能获得直链。
     *
     * @param result 文件摘要或详情
     * @param file 文件记录
     * @return 填好的文件信息
     */
    private FileVO fillFile(FileVO result, BlogFile file) {
        // 1. 只展示存储文件名，目录和桶名留在服务端。
        String key = file.getObjectKey();
        BeanUtil.copyProperties(file, result);
        result.setStoredName(key.substring(key.lastIndexOf('/') + 1));
        result.setUsage(file.getUploadUsage());
        result.setPreviewUrl("/api/admin/files/" + file.getFileId() + "/content");

        // 2. 只有当前桶的展示图可以使用配置的 CDN 地址。
        if (file.isDisplayImage()) {
            result.setPublicImage(true);
            AliOssProperties aliOssProperties = aliOssPropertiesProvider.getIfAvailable();
            if ("oss".equals(file.getStorageType()) && aliOssProperties != null
                    && aliOssProperties.getBucketName().equals(file.getBucket())
                    && aliOssProperties.getCdnDomain() != null && !aliOssProperties.getCdnDomain().isBlank()) {
                result.setUrl(aliOssProperties.publicBaseUrl() + "/" + key);
            } else {
                result.setUrl(UrlUtil.origin(siteProperties.getBlogBaseUrl())
                        + DISPLAY_PATH + file.getFileId());
            }
        }
        return result;
    }

    @Override
    public void readArticleFile(
            Long articleId, Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        // 1. 分别核对作者、上传者和实际引用，避免跨文章预览附件。
        ArticleDetailVO article = articleService.getArticleById(articleId);
        BlogFile file = mediaReferenceService.getArticleFile(article, fileId);

        // 2. 授权通过后再处理 Range，避免向无权访问者透露文件长度。
        writeContent(file, request, response);
    }

    @Override
    public void readOriginalFile(Long fileId, HttpServletRequest request, HttpServletResponse response) {
        // 1. 按上传者范围查询，越权和文件缺失都返回 404。
        boolean self = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        BlogFile file = getReadableFile(fileId, self);

        // 2. 确认可以读取后再处理 Range，避免泄露文件长度。
        writeContent(file, request, response);
    }

    /**
     * 详情与预览按相同的上传者范围取文件，越权与缺失都返回 404。
     *
     * @param fileId 文件 ID
     * @param self 是否限制为本人上传
     * @return 可读取的文件
     */
    private BlogFile getReadableFile(Long fileId, boolean self) {
        BlogFile file = fileMapper.selectOne(new LambdaQueryWrapper<BlogFile>()
                .eq(BlogFile::getFileId, fileId)
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()));
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        return file;
    }

    @Override
    public void readDisplayImage(Long fileId, HttpServletRequest request, HttpServletResponse response) {
        BlogFile file = fileMapper.selectById(fileId);
        if (file == null || !file.isDisplayImage()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        writeContent(file, request, response);
    }

    /**
     * 输出完整内容或单段内容，未获准读取的请求不能通过 416 探测文件大小。
     *
     * @param file 已授权的文件
     * @param request 原始请求
     * @param response 文件响应
     */
    private void writeContent(BlogFile file, HttpServletRequest request, HttpServletResponse response) {
        // 1. 重复请求头、多段和空区间都不读存储。
        response.setHeader(HttpHeaders.ACCEPT_RANGES, "bytes");
        long size = file.getSizeBytes().longValueExact();
        long start = 0;
        long end = size - 1;
        Enumeration<String> ranges = request.getHeaders(HttpHeaders.RANGE);
        boolean partial = ranges.hasMoreElements();
        if (partial) {
            try {
                String value = ranges.nextElement();
                if (ranges.hasMoreElements() || !value.matches("(?i)bytes=([0-9]+-[0-9]*|-[0-9]+)")) {
                    throw new IllegalArgumentException();
                }
                HttpRange range = HttpRange.parseRanges("bytes=" + value.substring(6)).getFirst();
                start = range.getRangeStart(size);
                end = range.getRangeEnd(size);
                if (start > end || start >= size) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException ex) {
                response.setStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes */" + size);
                response.setContentLengthLong(0);
                return;
            }
        }

        // 2. 确认可读后才写文件头，不把上传文件名或云端响应头带回浏览器。
        boolean head = "HEAD".equals(request.getMethod());
        try (InputStream input = fileStorageService.openFile(file, start, end, head)) {
            if (partial) {
                response.setStatus(HttpStatus.PARTIAL_CONTENT.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + size);
            }
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "inline");
            response.setContentType(file.getMimeType());
            response.setContentLengthLong(end - start + 1);

            // 3. 存储流已经定位，只复制约定的字节数。
            if (!head && StreamUtils.copyRange(input, response.getOutputStream(), 0, end - start) != end - start + 1) {
                throw new IOException("文件内容不完整");
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("文件读取中断，文件 ID={}，异常={}", file.getFileId(), ex.getClass().getSimpleName());
            // 已发送的文件不能再追加 JSON，客户端按 Content-Length 判断中断。
            if (!response.isCommitted()) {
                response.resetBuffer();
                response.setHeader(HttpHeaders.CONTENT_RANGE, null);
                response.setContentLengthLong(-1);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "文件存储暂不可用");
            }
        }
    }
}
