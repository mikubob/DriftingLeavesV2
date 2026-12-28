package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

/**
 * 社交链接保存参数。
 */
@Getter
public class SocialDTO {

    /**
     * 平台名称
     */
    @NotBlank
    @Size(max = 64)
    private final String name;

    /**
     * 图标键或展示图
     */
    @Size(max = 2048)
    private final String icon;

    /**
     * 跳转地址
     */
    @NotBlank
    @Size(max = 2048)
    private final String url;

    /**
     * 排序值
     */
    @NotNull
    private final Integer sortOrder;

    /**
     * 展示状态，0 隐藏，1 展示
     */
    @NotNull
    @Min(0)
    @Max(1)
    private final Integer status;

    /**
     * 接收社交链接表单，校验字段类型。
     *
     * @param name 平台名称
     * @param icon 图标键或展示图
     * @param url 跳转地址
     * @param sortOrder 排序值
     * @param status 展示状态
     */
    @JsonCreator
    public SocialDTO(
            @JsonProperty(value = "name", required = true) String name,
            @JsonProperty(value = "icon", required = true) String icon,
            @JsonProperty(value = "url", required = true) String url,
            @JsonProperty(value = "sortOrder", required = true) Integer sortOrder,
            @JsonProperty(value = "status", required = true) Integer status) {
        this.name = name;
        this.icon = icon;
        this.url = url;
        this.sortOrder = sortOrder;
        this.status = status;
    }
}
