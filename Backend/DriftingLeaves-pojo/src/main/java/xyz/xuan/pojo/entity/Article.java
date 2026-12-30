package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigInteger;
import java.time.LocalDateTime;

/**
 * 文章主表
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("article")
public class Article {

    // 文章 ID
    private Long id;

    // 作者用户 ID
    private Long authorId;

    // 分类 ID，空表示未分类
    private Long categoryId;

    // 标题
    private String title;

    // 文章网址别名，回收期间保留
    private String slug;

    // 文章摘要
    private String summary;

    // 封面 OSS 对象键
    private String cover;

    // 文章类型，1 原创，2 转载，3 翻译
    private Integer articleType;

    // 原作者
    private String originalAuthor;

    // 原文链接
    private String sourceUrl;

    // 状态，0 草稿，1 待审核，2 已发布，3 已驳回，4 已下架
    private Integer status;

    // 本次审核驳回原因，重新提交时清空
    private String rejectReason;

    // 可见性，0 公开，1 登录可见，2 私密
    private Integer visibility;

    // 是否置顶，1 是，0 否
    private Integer isTop;

    // 是否允许评论，1 是，0 否
    private Integer allowComment;

    // 阅读量
    private BigInteger visitCount;

    // 首次发布时间，重新发布时保留
    private LocalDateTime publishTime;

    // 首次公开发布时间
    private LocalDateTime firstPublicTime;

    // 移入回收站时间，空表示未回收
    private LocalDateTime trashTime;

    // 移入时确定的永久删除时间，空表示不自动删除
    private LocalDateTime purgeTime;

    // 创建时间
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;

    // 文章修改时间，阅读计数不更新
    private LocalDateTime updateTime;
}
