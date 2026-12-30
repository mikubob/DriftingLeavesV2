package xyz.xuan.server.properties;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * 四端站点地址
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.website")
public class WebsiteProperties {

    // 后台管理
    private URI admin;

    // 博客
    private URI blog;

    // 个人主页
    private URI home;

    // 在线简历
    private URI cv;

    /**
     * 校验已配置的站点地址，允许各端独立部署
     *
     * @return 是否均为有效的 HTTP 或 HTTPS 基址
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
}
