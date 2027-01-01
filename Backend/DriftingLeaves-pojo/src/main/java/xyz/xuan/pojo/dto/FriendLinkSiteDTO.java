package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.net.URI;
import java.net.URISyntaxException;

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
        return url == null || isHttpUrl(url.strip());
    }

    /**
     * 网站和外部 Logo 均须提供主机名和有效端口
     *
     * @param value 去除首尾空白的地址
     * @return 地址是否合法
     */
    protected static boolean isHttpUrl(String value) {
        try {
            URI address = new URI(value);
            if (address.getHost() == null || address.getPort() > 65535) {
                return false;
            }
            return StrUtil.equalsAnyIgnoreCase(address.getScheme(), "http", "https");
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
