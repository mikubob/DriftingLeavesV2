package com.xuan.vo.article;

import com.xuan.vo.PublicUserVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 公开文章列表项，不含个人互动状态。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleVO extends ArticleLinkVO {

    /**
     * 文章摘要，可以为空字符串
     */
    private String summary;

    /**
     * 封面地址，未设置时为空
     */
    private String coverUrl;

    /**
     * 公开署名，仅包含账号 ID、昵称和头像
     */
    private PublicUserVO author;

    /**
     * 展示分类，未分类、隐藏或已删除时为空
     */
    private PublicCategoryVO category;

    /**
     * 按 ID 升序排列的标签，无关联时为空列表
     */
    private List<PublicTagVO> tags;

    /**
     * 文章类型，1 原创，2 转载，3 翻译
     */
    private Integer articleType;

    /**
     * 原文地址，原创文章可为空
     */
    private String originalUrl;

    /**
     * 置顶标记，0 普通，1 置顶
     */
    private Integer isTop;

    /**
     * 评论开关，0 关闭，1 开放
     */
    private Integer allowComment;

    /**
     * 累计阅读量
     */
    private BigInteger viewCount;

    /**
     * 当前点赞数
     */
    private Long likeCount;

    /**
     * 自身及全部祖先均已通过审核的评论数
     */
    private BigInteger commentCount;

    /**
     * 首次发布时间
     */
    private LocalDateTime publishTime;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后修改时间
     */
    private LocalDateTime updateTime;
}
