package com.xuan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文件删除任务实体类 - 保存待清理的存储对象信息，供后续执行删除操作。
 * 对应数据库表 {@code blog_file_deletion}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_file_deletion")
public class BlogFileDeletion implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，已删除的文件ID
     */
    @TableId(value = "file_id", type = IdType.INPUT)
    private Long fileId;

    /**
     * 原上传者ID，用于重试时检查范围
     */
    @TableField("uploader_id")
    private Long uploaderId;

    /**
     * 存储类型
     */
    @TableField("storage_type")
    private String storageType;

    /**
     * OSS Bucket，本地存储为空
     */
    @TableField("bucket")
    private String bucket;

    /**
     * 待清理的存储对象键
     */
    @TableField("object_key")
    private String objectKey;
}
