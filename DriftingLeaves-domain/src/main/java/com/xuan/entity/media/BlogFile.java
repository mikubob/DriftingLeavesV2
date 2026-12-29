package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * 记录上传文件的存储位置、大小、类型和上传人。
 * 受限文件由服务端鉴权后读取。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@TableName("blog_file")
public class BlogFile {

    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    /**
     * 主键，文件 ID
     */
    @TableId(value = "file_id", type = IdType.AUTO)
    private Long fileId;

    /**
     * 上传者用户 ID，关联sys_user.user_id
     */
    private Long uploaderId;

    /**
     * 上传时的原始文件名，仅用于展示
     */
    private String originalName;

    /**
     * 存储类型，如local本地存储、oss对象存储
     */
    private String storageType;

    /**
     * 对象存储桶名称，本地存储时为空字符串
     */
    private String bucket;

    /**
     * 服务端生成的存储键，不使用用户文件名作为路径
     */
    private String objectKey;

    /**
     * 文件MIME类型，如image/png
     */
    private String mimeType;

    /**
     * 上传时指定的单一用途
     */
    private String uploadUsage;

    /**
     * 文件大小，单位字节
     */
    private BigInteger sizeBytes;

    /**
     * 文件上传记录创建时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;

    /**
     * 文件用途不授予公开访问权限，展示图必须同时满足公开分区、文件名和类型要求。
     *
     * @return 是否允许作为公开图片展示
     */
    public boolean isDisplayImage() {
        return objectKey.matches("public/images/[a-zA-Z0-9_-]+[.](png|jpe?g|webp)")
                && IMAGE_TYPES.contains(mimeType);
    }
}
