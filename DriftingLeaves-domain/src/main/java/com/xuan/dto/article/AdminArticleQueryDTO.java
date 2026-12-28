package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台文章和回收站共用的筛选条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminArticleQueryDTO extends KeywordPageQueryDTO {

    /**
     * 所属分类 ID
     */
    private Long categoryId;

    /**
     * 关联标签 ID
     */
    private Long tagId;

    /**
     * 文章作者账号 ID
     */
    private Long authorId;

    /**
     * 发布状态，0 草稿，1 已发布，2 下架
     */
    @Min(0)
    @Max(2)
    private Integer status;

    /**
     * 可见范围，1 公开，2 私密
     */
    @Min(1)
    @Max(2)
    private Integer visibility;

    /**
     * 回收站筛选，1 仅查回收站，0 或省略查正常文章
     */
    @Min(0)
    @Max(1)
    private Integer trash;
}
