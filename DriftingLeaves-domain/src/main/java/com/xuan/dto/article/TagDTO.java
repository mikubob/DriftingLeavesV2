package com.xuan.dto.article;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 标签资料参数类 - 新增和修改标签时接收名称与别名。
 * </p>
 */
@Data
public class TagDTO {

    /**
     * 标签名称
     */
    @NotBlank
    @Size(max = 64)
    private String tagName;

    /**
     * URL 别名，保留字母大小写
     */
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
    private String slug;

    /**
     * 设置标签名称。
     *
     * @param tagName 标签名称
     */
    public void setTagName(String tagName) {
        this.tagName = tagName == null ? null : tagName.strip();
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
