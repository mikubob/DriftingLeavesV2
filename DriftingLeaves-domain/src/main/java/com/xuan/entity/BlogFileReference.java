package com.xuan.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文件引用实体类 - 通过业务类型和业务标识定位引用文件的记录。
 * 对应数据库表 {@code blog_file_reference}。文件引用与业务记录应在同一事务中维护。
 * 复合主键为 source_type、source_key、file_id，按主键操作时须同时指定全部键列。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_file_reference")
public class BlogFileReference implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 引用来源
     */
    @TableField("source_type")
    private String sourceType;

    /**
     * 来源记录的主键或配置键
     */
    @TableField("source_key")
    private String sourceKey;

    /**
     * 站内文件ID
     */
    @TableField("file_id")
    private Long fileId;
}
