package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 博客文章列表筛选条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleQueryDTO extends KeywordPageQuery {

    // 可见分类的别名
    @Size(max = 128)
    @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*")
    private String categorySlug;

    // 可见标签的别名
    @Size(max = 128)
    @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*")
    private String tagSlug;
}
