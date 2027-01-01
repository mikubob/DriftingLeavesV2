package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.vo.ArticleOptionVO;

/**
 * 博客分类或标签导航
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleNavigationVO extends ArticleOptionVO {

    // 当前读者可读的关联文章数
    private Long articleCount;
}
