package com.xuan.dto.stats;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 浏览采集参数类 - 记录本次访问的页面、来源和访客标识。
 * </p>
 */
@Data
public class PageViewCreateDTO {

    /**
     * 公开站点编码
     */
    @NotBlank
    @Pattern(regexp = "home|blog|cv")
    private String siteCode;

    /**
     * 访客统计指纹，不用于认证
     */
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9-]{16,150}")
    private String fingerprint;

    /**
     * 当前站内绝对路径
     */
    @NotBlank
    @Size(max = 2048)
    private String pagePath;

    /**
     * 页面标题
     */
    @Size(max = 200)
    private String pageTitle;

    /**
     * 来源页面地址
     */
    @Size(max = 2048)
    private String referer;

    /**
     * 博客文章ID，须与公开文章路径匹配
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String articleId;

    /**
     * 拒绝 JSON 数值形式的 ID，避免大整数在客户端丢失精度。
     *
     * @param articleId 十进制字符串或空值
     */
    public void setArticleId(Object articleId) {
        if (articleId != null && !(articleId instanceof String)) {
            throw new IllegalArgumentException("文章 ID 应为字符串");
        }
        this.articleId = (String) articleId;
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
