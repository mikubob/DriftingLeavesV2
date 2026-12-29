package com.xuan.config.properties;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

/**
 * 文件库本地存储和图片压缩配置。
 */
@Data
@Component
@Validated
@ConfigurationProperties("app.storage")
public class StorageProperties {

    /**
     * 本地文件根目录，部署时应与静态资源目录分开。
     */
    @NotNull
    private Path localRoot;

    /**
     * 开启后尝试压缩图片，仅保存更小的版本。
     */
    private boolean compressImages;
}
