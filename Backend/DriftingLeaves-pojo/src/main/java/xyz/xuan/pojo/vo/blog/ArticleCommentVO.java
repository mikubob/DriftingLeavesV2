package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 博客主评论及其全部可见回复
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCommentVO extends ArticleCommentContentVO {

    // 各级回复，按发表时间和 ID 升序平铺
    private List<ArticleCommentReplyVO> replies;
}
