package xyz.xuan.pojo.utils;

import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * 请求表单的外链校验
 */
@UtilityClass
public class UrlUtils {

    /**
     * HTTP(S) 地址须包含主机名，指定端口时检查范围
     *
     * @param value 去除首尾空白的地址
     * @return 地址是否合法
     */
    public boolean isHttpUrl(String value) {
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
