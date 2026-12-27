package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigInteger;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文件实体类 - 记录上传文件的存储位置、大小、类型和上传人。
 * 对应数据库表 {@code blog_file}。受限文件由服务端鉴权后读取。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_file")
public class BlogFile implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，文件ID
     */
    @TableId(value = "file_id", type = IdType.AUTO)
    private Long fileId;

    /**
     * 上传者用户ID，关联sys_user.user_id
     */
    @TableField("uploader_id")
    private Long uploaderId;

    /**
     * 上传时的原始文件名，仅用于展示
     */
    @TableField("original_name")
    private String originalName;

    /**
     * 存储类型，如local本地存储、oss对象存储
     */
    @TableField("storage_type")
    private String storageType;

    /**
     * 对象存储桶名称，本地存储时为空字符串
     */
    @TableField("bucket")
    private String bucket;

    /**
     * 服务端生成的存储键，不使用用户文件名作为路径
     */
    @TableField("object_key")
    private String objectKey;

    /**
     * 文件MIME类型，如image/png
     */
    @TableField("mime_type")
    private String mimeType;

    /**
     * 上传时指定的单一用途
     */
    @TableField("upload_usage")
    private String uploadUsage;

    /**
     * 文件大小，单位字节
     */
    @TableField("size_bytes")
    private BigInteger sizeBytes;

    /**
     * 文件上传记录创建时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
