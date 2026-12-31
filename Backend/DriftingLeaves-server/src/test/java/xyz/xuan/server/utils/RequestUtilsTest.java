package xyz.xuan.server.utils;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.AddressUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 客户端地址、地区和设备识别测试
 */
class RequestUtilsTest {

    /**
     * 验证客户端 IP 取自容器，IPv4 及其映射地址解析结果一致
     */
    @Test
    void getClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("::ffff:192.0.2.1");
        request.addHeader("X-Real-IP", "192.0.2.2");
        request.addHeader("X-Forwarded-For", "192.0.2.3");
        assertThat(IpUtils.getClientIp(request)).isEqualTo("192.0.2.1");
        assertThat(IpUtils.toBytes("::ffff:c000:201")).isEqualTo(IpUtils.toBytes("192.0.2.1")).hasSize(4);
        byte[] address = IpUtils.toBytes("2001:0DB8:0:0:0:0:0:1");
        assertThat(address).hasSize(16);
        assertThat(IpUtils.fromBytes(address)).isEqualTo("2001:db8::1");
    }

    /**
     * 验证本地地址识别和 IP 格式限制
     */
    @Test
    void validateIp() {
        for (String ip : new String[]{"::1", "::ffff:127.0.0.1", "172.16.0.1", "fe80::1", "fd00::1"}) {
            assertThat(IpUtils.isInternalIp(ip)).as(ip).isTrue();
        }
        assertThat(IpUtils.isInternalIp("172.32.0.1")).isFalse();
        assertThat(IpUtils.isInternalIp("2001:db8::1")).isFalse();
        for (String ip : new String[]{"", "localhost", "192.0.2.1:80", "256.0.0.1", "fe80::1%eth0", "1::2::3"}) {
            assertThatThrownBy(() -> IpUtils.normalize(ip)).as(ip).isInstanceOf(BusinessException.class);
        }
        assertThatThrownBy(() -> IpUtils.fromBytes(new byte[5])).isInstanceOf(BusinessException.class);
    }

    /**
     * 验证离线库可查询 IPv4、IPv6 和 IPv4 映射地址的归属地
     */
    @Test
    void lookupOfflineRegion() {
        AddressUtils.Region ipv4Region = AddressUtils.getRegion(IpUtils.toBytes("223.5.5.5"));
        AddressUtils.Region ipv6Region = AddressUtils.getRegion(IpUtils.toBytes("2400:3200::1"));
        assertThat(ipv4Region).isEqualTo(new AddressUtils.Region("中国", "浙江", "杭州"));
        assertThat(ipv6Region).isEqualTo(new AddressUtils.Region("中国", "浙江", "杭州"));
        assertThat(AddressUtils.getRegion(IpUtils.toBytes("::ffff:223.5.5.5"))).isEqualTo(ipv4Region);
        assertThat(AddressUtils.getRegion(IpUtils.toBytes("::1")).displayName()).isNull();
        assertThat(AddressUtils.getRegion(IpUtils.toBytes("127.0.0.1")).displayName()).isNull();
    }

    /**
     * 验证省市同名时只显示一次，未知地区不显示占位符
     */
    @Test
    void displayRegion() {
        assertThat(new AddressUtils.Region("中国", "浙江", "杭州").displayName()).isEqualTo("浙江 杭州");
        assertThat(new AddressUtils.Region("中国", "北京", "北京").displayName()).isEqualTo("北京");
        assertThat(new AddressUtils.Region("中国", null, null).displayName()).isEqualTo("中国");
        assertThat(AddressUtils.getRegion(null).displayName()).isNull();
    }

    /**
     * 验证电脑、平板、手机和未知客户端的识别结果
     */
    @Test
    void parseBrowser() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertThat(BrowserUtils.parseClientInfo(request).getDeviceType()).isNull();
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/129.0.0.0 Safari/537.36 Edg/129.0.0.0");
        BrowserUtils.ClientInfo desktopClient = BrowserUtils.parseClientInfo(request);
        assertThat(desktopClient.getBrowser()).isEqualTo("Edge");
        assertThat(desktopClient.getOs()).startsWith("Windows");
        assertThat(desktopClient.getDeviceType()).isEqualTo("电脑");

        request.removeHeader("User-Agent");
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:129.0) Gecko/20100101 Firefox/129.0");
        assertThat(BrowserUtils.parseClientInfo(request).getBrowser()).isEqualTo("Firefox");
        request.removeHeader("User-Agent");
        request.addHeader("User-Agent", "Mozilla/5.0 (iPad; CPU OS 14_0 like Mac OS X) AppleWebKit/605.1.15 "
                + "Version/14.0 Mobile/15E148 Safari/604.1");
        BrowserUtils.ClientInfo tabletClient = BrowserUtils.parseClientInfo(request);
        assertThat(tabletClient.getBrowser()).isEqualTo("Safari");
        assertThat(tabletClient.getDeviceType()).isEqualTo("平板");
        request.removeHeader("User-Agent");
        request.addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel) AppleWebKit/537.36 "
                + "Chrome/120.0 Mobile Safari/537.36");
        BrowserUtils.ClientInfo phoneClient = BrowserUtils.parseClientInfo(request);
        assertThat(phoneClient.getBrowser()).isEqualTo("Chrome");
        assertThat(phoneClient.getDeviceType()).isEqualTo("手机");
        request.removeHeader("User-Agent");
        request.addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Safari/537.36");
        BrowserUtils.ClientInfo androidTablet = BrowserUtils.parseClientInfo(request);
        assertThat(androidTablet.getDeviceType()).isEqualTo("平板");
    }
}
