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
 * 文章分类实体类 - 保存分类信息，一篇文章只归入一个分类。
 * 对应数据库表 {@code blog_category}。归档按文章发布时间查询，不另建归档表。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_category")
public class BlogCategory extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，分类ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @TableId(value = "category_id", type = IdType.AUTO)
    private Long categoryId;

    /**
     * 分类名称
     */
    @TableField("category_name")
    private String categoryName;

    /**
     * 分类URL别名，唯一且区分大小写
     */
    @TableField("slug")
    private String slug;

    /**
     * 分类说明
     */
    @TableField("description")
    private String description;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0隐藏 1展示；不改变文章发布状态
     */
    @TableField("status")
    private Integer status;
}
