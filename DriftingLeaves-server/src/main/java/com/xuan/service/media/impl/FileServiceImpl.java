package com.xuan.service.media.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.media.FileQueryDTO;
import com.xuan.dto.media.FileUploadDTO;
import com.xuan.entity.media.BlogFile;
import com.xuan.entity.system.SysUser;
import com.xuan.mapper.media.FileMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.properties.AliOssProperties;
import com.xuan.properties.SiteProperties;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IAudioMetadataService.ParsedAudio;
import com.xuan.service.media.IAudioMetadataService;
import com.xuan.service.media.IFileService;
import com.xuan.service.media.IFileStorageService;
import com.xuan.utils.LikeUtils;
import com.xuan.utils.UrlUtil;
import com.xuan.validator.media.FileUploadValidator;
import com.xuan.vo.media.BatchFileResultsVO.Item;
import com.xuan.vo.media.BatchFileResultsVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 后台文件库服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl extends ServiceImpl<FileMapper, BlogFile> implements IFileService {

    private static final String DISPLAY_PATH = "/api/blog/display-images/";

    private final SaTokenAuthorization saTokenAuthorization;
    private final SaTokenGrantCache saTokenGrantCache;
    private final AdminGuard adminGuard;
    private final TransactionTemplate transactionTemplate;
    private final IAudioMetadataService audioMetadataService;
    private final UserMapper userMapper;
    private final FileUploadValidator fileUploadValidator;
    private final IFileStorageService fileStorageService;
    private final ObjectProvider<AliOssProperties> aliOssPropertiesProvider;
    private final SiteProperties siteProperties;

    /**
     * 分页查询文件，上传时间相同时按文件 ID 倒序。
     *
     * @param queryDTO 文件筛选和分页参数
     * @return 当前范围内的文件分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public Page<FileVO> pageFiles(FileQueryDTO queryDTO) {
        // 1. 本人范围和表单中的上传者条件取交集，分页总数也按这个范围统计。
        boolean self = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        Long uploaderId = queryDTO.getUploaderId() == null ? null : Long.valueOf(queryDTO.getUploaderId());
        String keyword = LikeUtils.escape(queryDTO.getKeyword());
        String mime = queryDTO.getMimeType() == null ? null : queryDTO.getMimeType().toLowerCase(Locale.ROOT);
        Page<BlogFile> files = lambdaQuery()
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong())
                .eq(uploaderId != null, BlogFile::getUploaderId, uploaderId)
                .eq(mime != null, BlogFile::getMimeType, mime)
                .and(keyword != null, names -> names.like(BlogFile::getOriginalName, keyword)
                        .or().like(BlogFile::getObjectKey, keyword))
                .orderByDesc(BlogFile::getCreateTime, BlogFile::getFileId)
                .page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()));

        // 2. 列表不读文件流和音频标签，只返回可展示的字段。
        Page<FileVO> page = new Page<>(files.getCurrent(), files.getSize(), files.getTotal());
        page.setRecords(files.getRecords().stream().map(file -> fillFile(new FileVO(), file)).toList());
        return page;
    }

    /**
     * 查询文件详情，没有解析记录时不触发解析。
     *
     * @param fileId 文件 ID
     * @return 文件详情
     */
    @Override
    @Transactional(readOnly = true)
    public FileDetailVO getFileById(Long fileId) {
        // 1. 无权访问和文件不存在返回相同的结果。
        boolean self = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        BlogFile file = lambdaQuery().eq(BlogFile::getFileId, fileId)
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()).one();
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }

        // 2. 先确认音频可见，再读最近一次解析结果和可见的派生附件。
        FileDetailVO detail = new FileDetailVO();
        fillFile(detail, file);
        if (file.getMimeType().startsWith("audio/")) {
            detail.setMetadata(audioMetadataService.getAudioMetadata(fileId, self));
        }
        return detail;
    }

    /**
     * 校验文件后写入存储，只在登记文件记录时占用授权锁。
     *
     * @param file 上传的文件
     * @param uploadDTO 文件用途和公开标记
     * @return 已入库的文件信息
     */
    @Override
    public FileVO uploadFile(MultipartFile file, FileUploadDTO uploadDTO) {
        // 1. 无论上传权限范围如何，上传者始终取当前账号，原名不参与路径拼接。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
        long userId = StpUtil.getLoginIdAsLong();
        FileUploadValidator.ValidatedFile upload = fileUploadValidator.validate(file, uploadDTO);
        String key = upload.getDirectory() + UUID.randomUUID() + "." + upload.getExtension();
        BlogFile record = BlogFile.builder().uploaderId(userId).originalName(file.getOriginalFilename())
                .objectKey(key).mimeType(upload.getMimeType()).uploadUsage(upload.getUsage())
                .sizeBytes(BigInteger.valueOf(upload.getSizeBytes())).build();

        // 2. 存储失败时不登记文件。异常只记类别，避免泄露本地路径和云端请求信息。
        boolean stored = false;
        try (InputStream input = upload.openStream()) {
            fileStorageService.storeFile(record, input);
            stored = true;
        } catch (IOException | RuntimeException ex) {
            if (stored || "oss".equals(record.getStorageType())) {
                fileStorageService.discard(record);
            }
            log.warn("文件写入失败，异常={}", ex.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "文件存储暂不可用");
        }

        // 3. 标签提取和派生文件写入都放在锁外，解析失败仍保留有效原文件。
        ParsedAudio audio = record.getMimeType().startsWith("audio/")
                ? audioMetadataService.parseUpload(record, file) : null;

        // 4. 和删号保持相同的加锁顺序，先锁管理权限，再锁上传者，防止留下无主文件。
        try {
            transactionTemplate.executeWithoutResult(status -> {
                adminGuard.lockRecoveryPermissions();
                SysUser uploader = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                        .select(SysUser::getUserId, SysUser::getStatus)
                        .eq(SysUser::getUserId, userId)
                        .last("FOR UPDATE"));
                if (uploader == null || !Integer.valueOf(1).equals(uploader.getStatus())) {
                    throw new NotPermissionException("account:enabled");
                }

                // 5. 等待写入时可能被撤权，不能沿用上传开始前的权限。
                saTokenGrantCache.clearRequestGrants(userId);
                saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
                if (!save(record)) {
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "文件登记失败");
                }
                if (audio != null) {
                    audioMetadataService.replaceAudioMetadata(record.getFileId(), audio);
                }
            });
        } catch (RuntimeException ex) {
            if (audio != null) {
                audio.getAttachments().forEach(fileStorageService::discard);
            }
            fileStorageService.discard(record);
            throw ex;
        }
        return fillFile(new FileVO(), record);
    }

    /**
     * 核对站内展示图是否公开且可用，外链只校验地址，不发起网络请求。
     *
     * @param url 新展示图地址，清空展示图时为 null
     */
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
        if (aliOssProperties != null
                && (uri.getHost().equalsIgnoreCase(aliOssProperties.getCdnDomain())
                || uri.getHost().equalsIgnoreCase(
                        aliOssProperties.getBucketName() + "." + aliOssProperties.getEndpoint()))) {
            if (path.length() < 2 || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("请使用公开展示图直链");
            }
            query.eq(BlogFile::getStorageType, "oss").eq(BlogFile::getBucket, aliOssProperties.getBucketName())
                    .eq(BlogFile::getObjectKey, path.substring(1));
        } else if (path.startsWith(DISPLAY_PATH)) {
            String id = path.substring(DISPLAY_PATH.length());
            if (!UrlUtil.origin(uri).equals(UrlUtil.origin(siteProperties.getBlogBaseUrl()))
                    || !path.equals(uri.getRawPath()) || uri.getQuery() != null || uri.getFragment() != null
                    || !id.matches("[1-9][0-9]{0,18}")) {
                throw new IllegalArgumentException("请使用本站展示图地址");
            }
            query.eq(BlogFile::getFileId, Long.valueOf(id));
        } else if (path.startsWith("/api/admin/") || path.startsWith("/api/blog/") || path.startsWith("/api/me/")) {
            throw new IllegalArgumentException("接口地址不能用作公开展示图");
        } else {
            // 普通外链不查站内文件，也不由服务器下载图片。
            return;
        }

        // 3. 只允许公开图片。使用他人的图片还需全部范围的查询权限。
        BlogFile file = getOne(query);
        if (file == null || !FileUploadValidator.isDisplayImage(file)
                || (file.getUploaderId() != StpUtil.getLoginIdAsLong()
                && saTokenAuthorization.dataScope("blog:file:query") != DataScope.ALL)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "展示图不存在");
        }
    }

    /**
     * 先核验整批范围，再逐项删除。挂起外层事务，访问存储时不占用数据库连接。
     *
     * @param ids 已校验的文件 ID 列表
     * @return 每个 ID 的处理结果
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BatchFileResultsVO batchDeleteFiles(List<Long> ids) {
        // 1. 本人范围混入他人文件时整批拒绝，不能先删除前面的文件。
        long userId = StpUtil.getLoginIdAsLong();
        if (deleteScope() == DataScope.SELF && lambdaQuery().in(BlogFile::getFileId, ids)
                .ne(BlogFile::getUploaderId, userId).exists()) {
            throw new NotPermissionException("blog:file:delete");
        }

        // 2. 单项失败不影响其他文件。会话或权限失效时不再访问后续文件。
        List<Item> results = new ArrayList<>(ids.size());
        Item stopped = null;
        for (Long id : ids) {
            if (stopped != null) {
                results.add(new Item(id, stopped.getHttpStatus(), stopped.getCode(), stopped.getMsg()));
                continue;
            }
            Item item = deleteOne(id, userId);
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
     * @param id 文件 ID
     * @param userId 发起删除的账号 ID
     * @return 当前文件的处理结果
     */
    private Item deleteOne(Long id, long userId) {
        try {
            // 1. 每项开始前重新核验会话和授权，越权时不能访问存储。
            if (!Long.toString(userId).equals(StpUtil.getLoginIdByToken(StpUtil.getTokenValue()))) {
                return new Item(id, 401, "UNAUTHORIZED", "请先登录或重新登录");
            }
            saTokenGrantCache.clearRequestGrants(userId);
            DataScope scope = deleteScope();
            BlogFile file = getById(id);
            if (file == null) {
                return new Item(id, 404, "NOT_FOUND", "文件不存在");
            }
            if (scope == DataScope.SELF && file.getUploaderId() != userId) {
                throw new NotPermissionException("blog:file:delete");
            }

            // 2. 存储删除失败时保留原记录和解析结果。对象已经不存在时继续清理数据库。
            try {
                fileStorageService.deleteFile(file);
            } catch (IOException | RuntimeException ex) {
                log.warn("删除存储文件失败，文件 ID={}，异常={}", id, ex.getClass().getSimpleName());
                return new Item(id, 503, "SERVICE_UNAVAILABLE", "文件存储暂不可用，请重试");
            }

            // 3. 以实际删除行数判断是否已被其他请求删除。只清理原音频的解析结果，保留独立附件。
            return transactionTemplate.execute(status -> {
                if (!removeById(id)) {
                    return new Item(id, 404, "NOT_FOUND", "文件不存在");
                }
                if (file.getMimeType().startsWith("audio/")) {
                    audioMetadataService.removeById(id);
                }
                return new Item(id, 200, "OK", "已删除");
            });
        } catch (NotLoginException ex) {
            return new Item(id, 401, "UNAUTHORIZED", "请先登录或重新登录");
        } catch (NotPermissionException ex) {
            return new Item(id, 403, "FORBIDDEN", "无权执行该操作");
        } catch (RuntimeException ex) {
            log.warn("删除文件记录失败，文件 ID={}，异常={}", id, ex.getClass().getSimpleName());
            return new Item(id, 500, "INTERNAL_SERVER_ERROR", "删除文件记录失败，请重试");
        }
    }

    /**
     * 文件删除只要求后台入口和删除权限，不能借查询权限扩大范围。
     *
     * @return 两项权限共同允许的范围
     */
    private DataScope deleteScope() {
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
        result.setFileId(file.getFileId());
        result.setUploaderId(file.getUploaderId());
        result.setOriginalName(file.getOriginalName());
        result.setStoredName(key.substring(key.lastIndexOf('/') + 1));
        result.setMimeType(file.getMimeType());
        result.setSizeBytes(file.getSizeBytes());
        result.setStorageType(file.getStorageType());
        result.setCreateTime(file.getCreateTime());
        result.setUsage(file.getUploadUsage());
        result.setPreviewUrl("/api/admin/files/" + file.getFileId() + "/content");

        // 2. 只有当前桶的展示图可以使用配置的 CDN 地址。
        if (FileUploadValidator.isDisplayImage(file)) {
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
}
