package com.xuan.service.media.impl;

import com.xuan.config.properties.StorageProperties;
import com.xuan.entity.media.BlogFile;
import com.xuan.integration.AliOssClient;
import com.xuan.service.media.IFileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/**
 * 文件存储服务实现类，启用 OSS 时写入指定存储桶，否则写入本地文件目录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageServiceImpl implements IFileStorageService {

    private final StorageProperties storageProperties;
    private final Optional<AliOssClient> optionalAliOssClient;

    @Override
    public void storeFile(BlogFile file, InputStream input) throws IOException {
        // 1. 上传前记下桶名。即使 OSS 响应中断，也能按本次的存储位置清理对象。
        if (optionalAliOssClient.isPresent()) {
            AliOssClient aliOssClient = optionalAliOssClient.get();
            file.setStorageType("oss");
            file.setBucket(aliOssClient.getBucketName());
            aliOssClient.putFile(file.getObjectKey(), input, file.getSizeBytes().longValueExact(), file.getMimeType());
            return;
        }

        // 2. 本地只允许新建文件。同名文件创建失败时，不能误删原文件。
        file.setStorageType("local");
        file.setBucket("");
        Path path = resolveLocalPath(file.getObjectKey());
        OutputStream output = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW);
        try (output) {
            if (input.transferTo(output) != file.getSizeBytes().longValueExact()) {
                throw new IOException("文件长度不符");
            }
        } catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(path);
            throw ex;
        }
    }

    @Override
    public InputStream openFile(BlogFile file, long start, long end, boolean head) throws IOException {
        // 1. OSS 只允许读取配置的桶，不能按数据库里的桶名切换目标。
        long size = file.getSizeBytes().longValueExact();
        checkLocation(file);
        if ("oss".equals(file.getStorageType())) {
            return optionalAliOssClient.orElseThrow().openFile(file.getObjectKey(), size, start, end, head);
        }

        // 2. 本地文件不能跟随符号链接，定位失败时由这里关闭通道。
        Path path = resolveLocalPath(file.getObjectKey());
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("文件不可用");
        }
        FileChannel channel = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        try {
            if (channel.size() != size) {
                throw new IOException("文件长度不符");
            }
            if (head) {
                channel.close();
                return InputStream.nullInputStream();
            }
            return Channels.newInputStream(channel.position(start));
        } catch (IOException | RuntimeException ex) {
            channel.close();
            throw ex;
        }
    }

    @Override
    public void discardFile(BlogFile file) {
        try {
            deleteFile(file);
        } catch (IOException | RuntimeException ex) {
            String key = file.getObjectKey();
            log.warn("清理上传文件失败，存储名={}，异常={}", key.substring(key.lastIndexOf('/') + 1),
                    ex.getClass().getSimpleName());
        }
    }

    @Override
    public void deleteFile(BlogFile file) throws IOException {
        checkLocation(file);
        if ("local".equals(file.getStorageType())) {
            Files.deleteIfExists(resolveLocalPath(file.getObjectKey()));
            return;
        }
        optionalAliOssClient.orElseThrow().deleteFile(file.getObjectKey());
    }

    /**
     * 只允许访问文件库分区中的单个对象，拒绝路径跳转和跨桶操作。
     *
     * @param file 待读取或清理的对象
     * @throws IOException 位置不属于当前存储
     */
    private void checkLocation(BlogFile file) throws IOException {
        if (!file.getObjectKey().matches("(public/images|private/(images|audio|lyrics))/[a-zA-Z0-9_-]+[.][a-z0-9]+")) {
            throw new IOException("文件路径不合法");
        }
        if ("local".equals(file.getStorageType()) && "".equals(file.getBucket())) {
            return;
        }
        if (!"oss".equals(file.getStorageType()) || optionalAliOssClient.isEmpty()
                || !optionalAliOssClient.get().getBucketName().equals(file.getBucket())) {
            throw new IOException("文件存储位置与当前配置不符");
        }
    }

    /**
     * 逐级检查分区目录，防止链接把文件引到根目录外。
     *
     * @param key 服务端生成的相对路径
     * @return 已检查父目录的目标路径
     * @throws IOException 目录无效或指向其他位置
     */
    private Path resolveLocalPath(String key) throws IOException {
        // 1. 先核对规范化后的路径，拒绝越过存储根目录的对象键。
        Path root = Files.createDirectories(storageProperties.getLocalRoot()).toRealPath();
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new IOException("文件路径不合法");
        }

        // 2. 每创建一级目录就检查实际路径，防止后续操作跟随目录链接。
        Path directory = root;
        for (Path part : root.relativize(target.getParent())) {
            directory = directory.resolve(part);
            if (!Files.createDirectories(directory).toRealPath().equals(directory)) {
                throw new IOException("文件目录不合法");
            }
        }
        return target;
    }
}
