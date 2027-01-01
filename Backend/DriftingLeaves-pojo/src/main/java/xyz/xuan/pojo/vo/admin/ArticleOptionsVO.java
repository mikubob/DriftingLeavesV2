package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import xyz.xuan.pojo.vo.ArticleOptionVO;

import java.util.List;

/**
 * 文章编辑页可选的分类和标签
 */
@Data
public class ArticleOptionsVO {

    // 可见分类
    private List<ArticleOptionVO> categories;

    // 可见标签
    private List<ArticleOptionVO> tags;
}
