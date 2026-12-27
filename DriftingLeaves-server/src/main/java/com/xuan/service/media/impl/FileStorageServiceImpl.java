package com.xuan.service.media.impl;

import com.xuan.entity.BlogFile;
import com.xuan.integration.oss.AliOssClient;
import com.xuan.properties.StorageProperties;
import com.xuan.service.media.IFileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/**
 * 文件存储服务实现类，启用 OSS 时写入指定存储桶，否则写入本地文件目录。
 */
@Service
@RequiredArgsConstructor
public class FileStorageServiceImpl implements IFileStorageService {

    private final StorageProperties storageProperties;
    private final Optional<AliOssClient> ossClient;

    /**
     * 将上传内容写入选定的存储位置，不将整首音频读入内存。
     *
     * @param file 待保存的文件记录
     * @param input 校验后的文件内容流，由调用方关闭
     * @throws IOException 创建或写入本地文件失败
     */
    @Override
    public void storeFile(BlogFile file, InputStream input) throws IOException {
        // 1. 上传前记下桶名。即使 OSS 响应中断，也能按本次的存储位置清理对象。
        if (ossClient.isPresent()) {
            AliOssClient client = ossClient.get();
            file.setStorageType("oss");
            file.setBucket(client.getBucketName());
            client.putFile(file.getObjectKey(), input, file.getSizeBytes().longValueExact(), file.getMimeType());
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

    /**
     * 按实际写入位置清理未登记的文件，避免清理其他存储桶的同名对象。
     *
     * @param file 本次上传的文件记录
     * @throws IOException 本地清理失败或存储位置与当前配置不符
     */
    @Override
    public void deleteUnregisteredFile(BlogFile file) throws IOException {
        if ("local".equals(file.getStorageType())) {
            Files.deleteIfExists(resolveLocalPath(file.getObjectKey()));
            return;
        }
        if (!"oss".equals(file.getStorageType()) || ossClient.isEmpty()
                || !ossClient.get().getBucketName().equals(file.getBucket())) {
            throw new IOException("文件存储位置与当前配置不符");
        }
        ossClient.get().deleteFile(file.getObjectKey());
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
