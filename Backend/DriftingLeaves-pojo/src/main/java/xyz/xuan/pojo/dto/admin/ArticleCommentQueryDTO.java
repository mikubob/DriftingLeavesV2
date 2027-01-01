package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 后台文章评论分页条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentQueryDTO extends KeywordPageQuery {

    // 所属文章 ID，空表示不限
    @Positive
    private Long articleId;

    // 审核状态，0 待审核，1 已通过，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;
}
