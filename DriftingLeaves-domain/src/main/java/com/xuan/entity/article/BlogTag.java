package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 文章标签实体类 - 保存标签名称和用于生成访问路径的别名。
 * 对应数据库表 {@code blog_tag}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_tag")
public class BlogTag extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，标签ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)// 标签ID格式化为字符串
    @TableId(value = "tag_id", type = IdType.AUTO)
    private Long tagId;

    /**
     * 标签名称
     */
    @TableField("tag_name")
    private String tagName;

    /**
     * 标签URL别名，唯一且区分大小写
     */
    @TableField("slug")
    private String slug;
}
