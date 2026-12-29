package com.xuan.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.xuan.utils.IdUtil;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 完整文章表单，只有发布状态允许省略。
 */
@Getter
@Setter
public class ArticleFormDTO {

    /** 单篇文章允许关联的标签上限，编辑和批量发布共用。 */
    public static final int MAX_TAGS = 20;

    /**
     * 文章标题
     */
    @NotBlank
    @Size(max = 200)
    private String title;

    /**
     * 区分大小写的文章别名
     */
    @NotNull
    @Size(max = 200)
    @Pattern(regexp = "[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*")
    private String slug;

    /**
     * 列表摘要，可提交空字符串
     */
    @NotNull
    @Size(max = 500)
    private String summary;

    /**
     * 封面地址，传空值清除封面
     */
    @Size(max = 2048)
    private final String coverUrl;

    /**
     * 正文的 Markdown 原文
     */
    @NotNull
    private String markdownContent;

    /**
     * 所属分类 ID，传空值解除分类
     */
    private final Long categoryId;

    /**
     * 标签 ID 列表，空数组清空关联
     */
    @Size(max = MAX_TAGS)
    private final List<Long> tagIds;

    /**
     * 文章类型，1 原创，2 转载，3 翻译
     */
    @NotNull
    @Min(1)
    @Max(3)
    private Integer articleType;

    /**
     * 原文地址，转载或翻译时必填
     */
    @Size(max = 2048)
    private final String originalUrl;

    /**
     * 可见范围，1 公开，2 私密
     */
    @NotNull
    @Min(1)
    @Max(2)
    private Integer visibility;

    /**
     * 是否置顶，0 否，1 是
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isTop;

    /**
     * 是否允许新评论，0 否，1 是
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer allowComment;

    /**
     * 发布状态，0 草稿，1 已发布，2 下架，省略时新建为草稿、编辑保留原状态
     */
    @Min(0)
    @Max(2)
    @JsonSetter(nulls = Nulls.FAIL)
    private Integer status;

    /**
     * 接收完整表单，空数组清空标签，显式空值可解除分类。
     *
     * @param coverUrl 封面地址
     * @param categoryId 分类 ID
     * @param tagIds 标签 ID 列表
     * @param originalUrl 原文地址
     */
    @JsonCreator
    public ArticleFormDTO(
            @JsonProperty(value = "coverUrl", required = true) String coverUrl,
            @JsonProperty(value = "categoryId", required = true) String categoryId,
            @JsonProperty(value = "tagIds", required = true) List<String> tagIds,
            @JsonProperty(value = "originalUrl", required = true) String originalUrl) {
        this.coverUrl = coverUrl;
        this.categoryId = categoryId == null ? null : IdUtil.parseId(categoryId);
        this.tagIds = IdUtil.parseIds(tagIds);
        this.originalUrl = originalUrl;
    }
}
