package com.xuan.service.media.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.BlogFile;
import com.xuan.entity.BlogFileReference;
import com.xuan.mapper.FileMapper;
import com.xuan.mapper.FileReferenceMapper;
import com.xuan.properties.AliOssProperties;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IFileReferenceService;
import com.xuan.utils.UrlUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Set;

/**
 * 站内文件引用服务实现类。
 */
@Service
@RequiredArgsConstructor
public class FileReferenceServiceImpl extends ServiceImpl<FileReferenceMapper, BlogFileReference>
        implements IFileReferenceService {

    private static final String AVATAR = "USER_AVATAR";
    private static final String DISPLAY_PATH = "/api/blog/display-images/";
    private static final Set<String> IMAGES = Set.of("image/png", "image/jpeg", "image/webp");

    private final FileMapper fileMapper;
    private final ObjectProvider<AliOssProperties> ossProperties;
    private final SaTokenAuthorization authorization;

    /**
     * 在账号事务中核验并替换头像引用。
     *
     * @param userId 目标账号 ID
     * @param avatar 公开头像地址，清空时为 null
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void replaceAvatar(Long userId, String avatar) {
        // 1. 先检查新头像能不能用，检查失败时保留原头像。
        Long fileId = avatar == null ? null : avatarFile(URI.create(avatar));

        // 2. 只解除这个账号和旧头像的关联，其他人仍能使用同一张图。
        removeAvatarReferences(List.of(userId));

        // 3. 站内图片要记录文件 ID。清空头像或改用外链时不需要新增记录。
        if (fileId != null) {
            save(BlogFileReference.builder().sourceType(AVATAR).sourceKey(userId.toString()).fileId(fileId).build());
        }
    }

    /**
     * 在账号事务中批量释放头像引用。
     *
     * @param ids 目标账号 ID 列表
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void removeAvatarReferences(List<Long> ids) {
        // 同一个 ID 也可能用于其他业务，只清理这批账号的头像引用。
        if (!ids.isEmpty()) {
            remove(new LambdaQueryWrapper<BlogFileReference>()
                    .eq(BlogFileReference::getSourceType, AVATAR)
                    .in(BlogFileReference::getSourceKey, ids.stream().map(Object::toString).toList()));
        }
    }

    /**
     * 识别展示图接口和已配置的 OSS 或 CDN 直链，外链只校验地址，不发起网络请求。
     *
     * @param uri 头像地址
     * @return 站内文件 ID，外链为空
     */
    private Long avatarFile(URI uri) {
        // 1. 先检查网址，拒绝包含 ../ 等会改变实际访问路径的地址。
        if (!UrlUtil.isWebUrl(uri) || !uri.normalize().equals(uri)) {
            throw new IllegalArgumentException("头像地址不合法");
        }
        String path = uri.getPath();
        AliOssProperties oss = ossProperties.getIfAvailable();
        LambdaQueryWrapper<BlogFile> query = new LambdaQueryWrapper<BlogFile>()
                .select(BlogFile::getFileId, BlogFile::getUploaderId, BlogFile::getObjectKey, BlogFile::getMimeType);

        // 2. OSS 和 CDN 直链按存储位置查文件，展示图接口按文件 ID 查。
        if (oss != null && (uri.getHost().equalsIgnoreCase(oss.getCdnDomain())
                || uri.getHost().equalsIgnoreCase(oss.getBucketName() + "." + oss.getEndpoint()))) {
            if (path.length() < 2 || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("请使用公开展示图直链");
            }
            query.eq(BlogFile::getStorageType, "oss").eq(BlogFile::getBucket, oss.getBucketName())
                    .eq(BlogFile::getObjectKey, path.substring(1));
        } else if (path.startsWith(DISPLAY_PATH)) {
            String id = path.substring(DISPLAY_PATH.length());
            if (!id.matches("[1-9][0-9]{0,18}")) {
                throw new IllegalArgumentException("展示图 ID 不合法");
            }
            query.eq(BlogFile::getFileId, Long.valueOf(id));
        } else if (path.startsWith("/api/admin/") || path.startsWith("/api/blog/") || path.startsWith("/api/me/")) {
            throw new IllegalArgumentException("接口地址不能用作公开头像");
        } else {
            // 普通外链不查站内文件，也不由服务器下载图片。
            return null;
        }

        // 3. 先锁住文件，防止保存头像时文件被删。
        BlogFile file = fileMapper.selectOne(query.last("FOR UPDATE"));

        // 4. 只允许公开目录里的图片。使用他人上传的图片还要有 ALL 范围的文件查询权限。
        if (file == null || !file.getObjectKey().startsWith("public/images/") || !IMAGES.contains(file.getMimeType())
                || (file.getUploaderId() != StpUtil.getLoginIdAsLong()
                && authorization.dataScope("blog:file:query") != DataScope.ALL)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "展示图不存在");
        }
        return file.getFileId();
    }
}
