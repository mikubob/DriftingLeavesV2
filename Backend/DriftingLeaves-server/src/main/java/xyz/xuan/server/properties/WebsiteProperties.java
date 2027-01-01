package xyz.xuan.server.properties;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import xyz.xuan.pojo.enums.SiteEnum;

import java.net.URI;

/**
 * 四端站点地址
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.website")
public class WebsiteProperties {

    // 管理后台基址
    private URI admin;

    // 博客基址
    private URI blog;

    // 个人首页基址
    private URI home;

    // 在线简历基址
    private URI cv;

    /**
     * 校验各端的 HTTP 或 HTTPS 基址，跳过未配置的站点
     *
     * @return 所有已配置的地址是否有效
     */
    @AssertTrue(message = "站点地址须为含主机名的 HTTP 或 HTTPS 基址")
    public boolean isAddressValid() {
        for (URI address : new URI[]{admin, blog, home, cv}) {
            if (address == null) {
                continue;
            }
            if (!StrUtil.equalsAnyIgnoreCase(address.getScheme(), "http", "https")) {
                return false;
            }
            if (address.getHost() == null) {
                return false;
            }
            boolean isBaseUrl = ArrayUtil.isAllNull(address.getUserInfo(), address.getQuery(), address.getFragment());
            if (!isBaseUrl) {
                return false;
            }
        }
        return true;
    }

    /**
     * 获取前台站点允许的浏览器来源
     *
     * @param site 上报站点
     * @return 站点来源，未配置时为空
     */
    public String getSiteOrigin(SiteEnum site) {
        return switch (site) {
            case BLOG -> getOrigin(blog);
            case HOME -> getOrigin(home);
            case CV -> getOrigin(cv);
        };
    }

    /**
     * 按浏览器 Origin 格式去除基址路径和默认端口
     *
     * @param address 站点基址
     * @return 协议、主机和非默认端口，未配置时为空
     */
    public String getOrigin(URI address) {
        if (address == null) {
            return null;
        }
        String origin = address.getScheme() + "://" + address.getHost();
        int defaultPort = 80;
        if ("https".equalsIgnoreCase(address.getScheme())) {
            defaultPort = 443;
        }
        if (address.getPort() != -1 && address.getPort() != defaultPort) {
            origin += ":" + address.getPort();
        }
        return origin;
    }
}
