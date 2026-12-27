package com.xuan.service.media.impl;

import com.aliyun.oss.OSS;
import com.xuan.entity.BlogFile;
import com.xuan.integration.oss.AliOssClient;
import com.xuan.properties.StorageProperties;
import com.xuan.service.media.IFileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 验证本地和 OSS 存储只清理本次上传的文件。
 */
class FileStorageServiceImplTest {

    @TempDir
    private Path directory;

    /**
     * 同名写入不能覆盖旧内容，长度不符只清理新文件。
     */
    @Test
    void preservesExistingFilesOnFailure() throws Exception {
        StorageProperties properties = new StorageProperties();
        properties.setLocalRoot(directory);
        IFileStorageService fileStorageService = new FileStorageServiceImpl(properties, Optional.empty());
        BlogFile file = BlogFile.builder().sizeBytes(BigInteger.ONE).objectKey("private/lyrics/a.txt").build();
        fileStorageService.storeFile(file, new ByteArrayInputStream(new byte[]{1}));
        assertThatThrownBy(() -> fileStorageService.storeFile(file, new ByteArrayInputStream(new byte[]{2})))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(Files.readAllBytes(directory.resolve(file.getObjectKey()))).containsExactly(1);
        file.setObjectKey("private/lyrics/b.txt");
        assertThatThrownBy(() -> fileStorageService.storeFile(file, new ByteArrayInputStream(new byte[0])))
                .isInstanceOf(IOException.class);
        assertThat(directory.resolve(file.getObjectKey())).doesNotExist();
    }

    /**
     * 写入和失败补偿都不能越过本地根目录。
     */
    @Test
    void restrictsRoot() throws Exception {
        StorageProperties properties = new StorageProperties();
        properties.setLocalRoot(directory.resolve("root"));
        IFileStorageService fileStorageService = new FileStorageServiceImpl(properties, Optional.empty());
        BlogFile file = BlogFile.builder().sizeBytes(BigInteger.ONE).objectKey("../outside.txt").build();
        Path outside = Files.writeString(directory.resolve("outside.txt"), "保留");
        assertThatThrownBy(() -> fileStorageService.storeFile(file, new ByteArrayInputStream(new byte[]{1})))
                .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> fileStorageService.deleteUnregisteredFile(file)).isInstanceOf(IOException.class);
        assertThat(Files.readString(outside)).isEqualTo("保留");
    }

    /**
     * 文件记录中的桶与当前配置不一致时，不能删除当前桶中的同名对象。
     */
    @Test
    void rejectsCleanupInAnotherBucket() {
        OSS client = mock(OSS.class);
        AliOssClient ossClient = new AliOssClient(client, "current-bucket", "https://cdn.example.test");
        IFileStorageService fileStorageService = new FileStorageServiceImpl(new StorageProperties(),
                Optional.of(ossClient));
        BlogFile file = BlogFile.builder().storageType("oss").bucket("other-bucket")
                .objectKey("private/lyrics/a.txt").build();

        assertThatThrownBy(() -> fileStorageService.deleteUnregisteredFile(file)).isInstanceOf(IOException.class);
        verifyNoInteractions(client);
    }
}
