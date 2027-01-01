package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 后台文章与回收站分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleQueryDTO extends KeywordPageQuery {

    // 0 普通列表，1 回收站
    @NotNull
    @Min(0)
    @Max(1)
    private Integer inTrash = 0;

    // 状态，0 草稿，1 待审核，2 已发布，3 已驳回，4 已下架
    @Min(0)
    @Max(4)
    private Integer status;

    // 作者 ID，仅全站列表可选其他作者
    @Positive
    private Long authorId;

    // 阅读范围，0 公开，1 登录可见，2 私密
    @Min(0)
    @Max(2)
    private Integer visibility;

    // 分类 ID
    @Positive
    private Long categoryId;

    // 标签 ID
    @Positive
    private Long tagId;
}
