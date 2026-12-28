package com.xuan.dto.stats;

import com.xuan.validation.DecimalId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 浏览采集参数类，记录本次访问的页面、来源和访客标识。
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
    @DecimalId
    private String articleId;
}
