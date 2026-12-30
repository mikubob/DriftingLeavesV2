package xyz.xuan.pojo.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台文章列表项
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArticleListVO {

    // 文章 ID
    private String id;

    // 作者 ID
    private String authorId;

    // 作者昵称
    private String authorName;

    // 文章标题
    private String title;

    // 文章网址别名
    private String slug;

    // 文章摘要
    private String summary;

    // 封面对象键
    private String cover;

    // 分类 ID，空表示未分类
    private String categoryId;

    // 关联标签 ID
    @Builder.Default
    private List<String> tagIds = List.of();

    // 文章类型
    private Integer articleType;

    // 阅读范围
    private Integer visibility;

    // 是否置顶
    private Integer isTop;

    // 是否允许评论
    private Integer allowComment;

    // 文章状态
    private Integer status;

    // 累计阅读量
    private BigInteger visitCount;

    // 首次发布时间
    private LocalDateTime publishTime;

    // 移入回收站时间
    private LocalDateTime trashTime;

    // 永久删除时间
    private LocalDateTime purgeTime;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;

    // 封面预览地址
    private String coverUrl;
}
