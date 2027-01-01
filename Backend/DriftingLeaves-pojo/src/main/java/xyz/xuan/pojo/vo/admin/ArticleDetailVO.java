package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台文章编辑详情和审核进度
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleDetailVO extends ArticleListVO {

    // 分类名称，未分类时为空
    private String categoryName;

    // 分类显示状态，0 隐藏，1 显示，未分类时为空
    private Integer categoryVisible;

    // 已关联标签，包含隐藏项
    private List<ArticleTagVO> tags;

    // 转载或翻译时的原作者
    private String originalAuthor;

    // 原文链接
    private String sourceUrl;

    // Markdown 正文
    private String contentMd;

    // 本次审核驳回原因
    private String rejectReason;

    // 文章首次公开时间
    private LocalDateTime firstPublicTime;
}
