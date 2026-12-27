package com.xuan.dto.article;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 分类资料参数类 - 接收分类名称、别名、说明和排序值。
 * </p>
 */
@Data
public class CategoryDTO {

    /**
     * 分类名称
     */
    @NotBlank
    @Size(max = 64)
    private String categoryName;

    /**
     * URL 别名，保留字母大小写
     */
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
    private String slug;

    /**
     * 分类说明，修改时显式传 null 可清空
     */
    @Size(max = 255)
    private String description;

    /**
     * 排序值，越小越靠前
     */
    @NotNull
    private Integer sortOrder;

    /**
     * 初始化分类资料，修改时必须提交分类说明。
     *
     * @param description 分类说明，传 null 表示清空
     */
    @JsonCreator
    public CategoryDTO(@JsonProperty(value = "description", required = true) String description) {
        setDescription(description);
    }

    /**
     * 设置分类说明。
     *
     * @param description 分类说明，空白文本按 null 处理
     */
    public void setDescription(String description) {
        this.description = description == null || description.isBlank() ? null : description.strip();
    }

    /**
     * 设置分类名称。
     *
     * @param categoryName 分类名称
     */
    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName == null ? null : categoryName.strip();
    }

    /**
     * 设置URL 别名。
     *
     * @param slug URL 别名
     */
    public void setSlug(String slug) {
        this.slug = slug == null ? null : slug.strip();
    }

    /**
     * 拒绝请求体中未声明的字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
