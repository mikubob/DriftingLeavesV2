package xyz.xuan.pojo.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.utils.UrlUtils;

/**
 * 博客申请和后台维护共用的网站资料
 */
@Data
public class FriendLinkSiteDTO {

    // 网站名称
    @NotBlank
    @Size(max = 100)
    private String name;

    // 网站 HTTP(S) 地址
    @NotBlank
    @Size(max = 2048)
    private String url;

    // 网站简介
    @Size(max = 500)
    private String description;

    /**
     * 校验网站地址
     *
     * @return 是否为 HTTP(S) 地址
     */
    @AssertTrue
    public boolean isUrlValid() {
        return url == null || UrlUtils.isHttpUrl(url.strip());
    }
}
