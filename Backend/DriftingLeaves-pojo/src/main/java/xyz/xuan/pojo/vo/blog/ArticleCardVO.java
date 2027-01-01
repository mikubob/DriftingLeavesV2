package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.vo.ArticleOptionVO;

import java.util.List;

/**
 * 博客列表和阅读详情共用的文章资料
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleCardVO extends ArticleArchiveVO {

    // 文章摘要
    private String summary;

    // 封面地址
    private String cover;

    // 作者 ID
    private Long authorId;

    // 作者昵称
    private String authorName;

    // 作者头像地址
    private String authorAvatar;

    // 可见分类，未分类或隐藏时为空
    private ArticleOptionVO category;

    // 按关联顺序排列的可见标签
    private List<ArticleOptionVO> tags;

    // 阅读范围，0 公开，1 登录可见，2 私密
    private Integer visibility;

    // 置顶标记，1 置顶，0 不置顶
    private Integer isTop;

    // 累计阅读量
    private Long visitCount;

    // 点赞数
    private Long likeCount;

    // 当前用户是否点赞，1 已点赞，0 未点赞或未登录
    private Integer liked;
}
