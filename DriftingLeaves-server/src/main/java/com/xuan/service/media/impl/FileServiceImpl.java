package com.xuan.service.media.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.media.FileQueryDTO;
import com.xuan.dto.media.FileUploadDTO;
import com.xuan.entity.BlogAudioMetadata;
import com.xuan.entity.BlogFile;
import com.xuan.entity.SysUser;
import com.xuan.mapper.AudioMetadataMapper;
import com.xuan.mapper.FileMapper;
import com.xuan.mapper.UserMapper;
import com.xuan.properties.AliOssProperties;
import com.xuan.properties.SiteProperties;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IFileService;
import com.xuan.service.media.IFileStorageService;
import com.xuan.utils.LikeUtils;
import com.xuan.utils.UrlUtil;
import com.xuan.validator.media.FileUploadValidator;
import com.xuan.vo.media.AudioMetadataVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.util.Locale;
import java.util.UUID;

/**
 * 后台文件库服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl extends ServiceImpl<FileMapper, BlogFile> implements IFileService {

    private final SaTokenAuthorization authorization;
    private final SaTokenGrantCache grantCache;
    private final AdminGuard adminGuard;
    private final TransactionTemplate transaction;
    private final AudioMetadataMapper audioMetadataMapper;
    private final UserMapper userMapper;
    private final FileUploadValidator fileUploadValidator;
    private final IFileStorageService fileStorageService;
    private final ObjectProvider<AliOssProperties> ossProperties;
    private final SiteProperties sites;

    /**
     * 分页查询文件，上传时间相同时按文件 ID 倒序。
     *
     * @param queryDTO 文件筛选和分页参数
     * @return 当前范围内的文件分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public Page<FileVO> list(FileQueryDTO queryDTO) {
        // 1. 本人范围和表单中的上传者条件取交集，分页总数也按这个范围统计。
        boolean self = authorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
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
    public FileDetailVO detail(Long fileId) {
        // 1. 无权访问和文件不存在返回相同的结果。
        boolean self = authorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query") == DataScope.SELF;
        BlogFile file = lambdaQuery().eq(BlogFile::getFileId, fileId)
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()).one();
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }

        // 2. 先确认音频可见，再读最近一次解析结果和可见的派生附件。
        FileDetailVO detail = new FileDetailVO();
        fillFile(detail, file);
        if (file.getMimeType().startsWith("audio/")) {
            BlogAudioMetadata row = audioMetadataMapper.selectById(fileId);
            if (row != null) {
                detail.setMetadata(buildAudioMetadata(row, self));
            }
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
    public FileVO upload(MultipartFile file, FileUploadDTO uploadDTO) {
        // 1. 无论上传权限范围如何，上传者始终取当前账号，原名不参与路径拼接。
        authorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
        long userId = StpUtil.getLoginIdAsLong();
        FileUploadValidator.ValidatedFile upload = fileUploadValidator.validate(file, uploadDTO);
        String key = upload.directory() + UUID.randomUUID() + "." + upload.extension();
        BlogFile record = BlogFile.builder().uploaderId(userId).originalName(file.getOriginalFilename())
                .objectKey(key).mimeType(upload.mimeType()).uploadUsage(upload.usage())
                .sizeBytes(BigInteger.valueOf(upload.sizeBytes())).build();

        // 2. 存储失败时不登记文件。异常只记类别，避免泄露本地路径和云端请求信息。
        boolean stored = false;
        try (InputStream input = upload.openStream()) {
            fileStorageService.storeFile(record, input);
            stored = true;
        } catch (IOException | RuntimeException ex) {
            if (stored || "oss".equals(record.getStorageType())) {
                deleteUnregisteredFile(record);
            }
            log.warn("文件写入失败，异常={}", ex.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "文件存储暂不可用");
        }

        // 3. 和删号保持相同的加锁顺序，先锁管理权限，再锁上传者，防止留下无主文件。
        try {
            transaction.executeWithoutResult(status -> {
                adminGuard.lockRecoveryPermissions();
                SysUser uploader = userMapper.selectForUpdate(userId);
                if (uploader == null || !Integer.valueOf(1).equals(uploader.getStatus())) {
                    throw new NotPermissionException("account:enabled");
                }

                // 4. 等待写入时可能被撤权，不能沿用上传开始前的权限。
                grantCache.clearRequestGrants(userId);
                authorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:upload");
                if (!save(record)) {
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "文件登记失败");
                }
            });
        } catch (RuntimeException ex) {
            deleteUnregisteredFile(record);
            throw ex;
        }
        return fillFile(new FileVO(), record);
    }

    /**
     * 清理未入库的文件，失败时保留原业务异常，记录随机文件名供排查。
     *
     * @param file 本次上传但未入库的文件记录
     */
    private void deleteUnregisteredFile(BlogFile file) {
        try {
            fileStorageService.deleteUnregisteredFile(file);
        } catch (IOException | RuntimeException ex) {
            String key = file.getObjectKey();
            log.warn("清理上传文件失败，存储名={}，异常={}", key.substring(key.lastIndexOf('/') + 1),
                    ex.getClass().getSimpleName());
        }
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
            AliOssProperties oss = ossProperties.getIfAvailable();
            if ("oss".equals(file.getStorageType()) && oss != null && oss.getBucketName().equals(file.getBucket())
                    && oss.getCdnDomain() != null && !oss.getCdnDomain().isBlank()) {
                result.setUrl(oss.publicBaseUrl() + "/" + key);
            } else {
                result.setUrl(UrlUtil.origin(sites.blogBaseUrl()) + "/api/blog/display-images/" + file.getFileId());
            }
        }
        return result;
    }

    /**
     * 按毫秒换算整秒，派生附件使用仍需核对曲目引用的路径。
     *
     * @param row 最近一次音频解析结果
     * @param self 是否只允许查看本人上传的附件
     * @return 可展示的音频信息
     */
    private AudioMetadataVO buildAudioMetadata(BlogAudioMetadata row, boolean self) {
        // 1. 保留最近一次解析的状态和原始时长，未识别的时长仍为空。
        AudioMetadataVO result = new AudioMetadataVO();
        result.setAudioFileId(row.getAudioFileId());
        result.setParseStatus(row.getParseStatus());
        result.setParserVersion(row.getParserVersion());
        result.setParsedAt(row.getParsedAt());
        result.setErrorCode(row.getErrorCode());
        result.setTitle(row.getTitle());
        result.setArtist(row.getArtist());
        result.setAlbum(row.getAlbum());
        result.setDurationMs(row.getDurationMs());
        if (row.getDurationMs() != null) {
            result.setDurationSeconds(row.getDurationMs().divide(BigInteger.valueOf(1000)));
        }

        // 2. 分别核对封面和歌词的归属，不能借音频详情查看其他人的附件。
        if (isFileVisible(row.getCoverFileId(), self)) {
            result.setCoverFileId(row.getCoverFileId());
            result.setCoverUrl("/api/blog/music/files/" + row.getCoverFileId() + "/content");
        }
        if (isFileVisible(row.getLyricFileId(), self)) {
            result.setLyricFileId(row.getLyricFileId());
            result.setLyricUrl("/api/blog/music/files/" + row.getLyricFileId() + "/content");
            result.setLyricType(row.getLyricType());
        }
        return result;
    }

    /**
     * 派生附件也要按上传者限制，避免通过音频详情读到范围外的文件 ID。
     *
     * @param fileId 派生附件 ID
     * @param self 是否只查本人文件
     * @return 附件存在且可见时返回 true
     */
    private boolean isFileVisible(Long fileId, boolean self) {
        return fileId != null && lambdaQuery().eq(BlogFile::getFileId, fileId)
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()).exists();
    }
}
