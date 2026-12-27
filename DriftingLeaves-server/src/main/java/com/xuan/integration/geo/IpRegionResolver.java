package com.xuan.integration.geo;

import cn.hutool.core.lang.Validator;
import jakarta.servlet.http.HttpServletRequest;
import org.lionsoul.ip2region.service.Ip2Region;
import org.lionsoul.ip2region.xdb.InetAddressException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.stream.Stream;

import static java.util.stream.Collectors.joining;

/**
 * 获取客户端 IP，使用本地 IPv4 和 IPv6 地址库查询归属地。
 * 支持直接展示地区名称，也可以分别读取国家、省份和城市。
 */
public class IpRegionResolver {

    private static final Logger log = LoggerFactory.getLogger(IpRegionResolver.class);

    /**
     * 未命中地址库时仍保留三个地区字段，方便调用方按相同的键取值。
     */
    private static final Map<String, String> UNKNOWN = Map.of("country", "", "province", "", "city", "");

    private final Ip2Region ip2Region;

    /**
     * 初始化离线查询工具。
     *
     * @param ip2Region 共享的双栈离线地址库
     */
    public IpRegionResolver(Ip2Region ip2Region) {
        this.ip2Region = ip2Region;
    }

    /**
     * 获取容器识别的客户端地址。使用反向代理时，由容器处理可信代理的转发头。
     *
     * @param request 当前 HTTP 请求
     * @return 远端 IP，请求为空时返回 {@code unknown}
     */
    public String getClientIp(HttpServletRequest request) {
        return request == null ? "unknown" : request.getRemoteAddr();
    }

    /**
     * 获取用于页面展示的归属地，省市同名时只显示一次。
     *
     * @param ip IPv4 或 IPv6 地址
     * @return 优先显示省市，其次显示国家，特殊地址返回本地、内网或未知
     */
    public String getIpLocation(String ip) {
        // 1. 先处理无效地址和本地地址，避免无意义的查询。
        InetAddress address = parse(ip);
        if (address == null) {
            return "未知";
        }
        if (address.isLoopbackAddress()) {
            return "本地";
        }
        if (isLocal(address)) {
            return "内网";
        }

        // 2. 合并有效的省市名称，缺少省市时使用国家名称。
        Map<String, String> geo = lookup(address);
        String location = Stream.of(geo.get("province"), geo.get("city"))
                .filter(part -> !part.isBlank()).distinct().collect(joining(" "));
        if (!location.isEmpty()) {
            return location;
        }
        return geo.get("country").isEmpty() ? "未知" : geo.get("country");
    }

    /**
     * 查询可分别写入访客记录的地区信息。
     *
     * @param ip IPv4 或 IPv6 地址
     * @return 包含 country、province、city 的映射，缺失字段为空字符串
     */
    public Map<String, String> getGeoInfo(String ip) {
        InetAddress address = parse(ip);
        return address == null || isLocal(address) ? UNKNOWN : lookup(address);
    }

    /**
     * 校验并解析 IP 地址字面量。
     *
     * @param ip 待解析的地址
     * @return 解析后的网络地址，格式无效时返回 null
     */
    private static InetAddress parse(String ip) {
        if (ip == null) {
            return null;
        }
        String value = ip.strip();
        // 仅允许 IP 字面量，避免解析主机名触发外部 DNS 请求。
        if (!Validator.isIpv4(value) && !(value.contains(":") && value.matches("[0-9a-fA-F:.]+"))) {
            return null;
        }
        try {
            return InetAddress.getByName(value);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /**
     * 判断是否可跳过公网地址库查询。
     *
     * @param address 已解析的 IP 地址
     * @return 回环、站点本地、链路本地或 IPv6 唯一本地地址返回 true
     */
    private static boolean isLocal(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || (address.getAddress().length == 16 && (address.getAddress()[0] & 0xfe) == 0xfc);
    }

    /**
     * 按地址字节查询对应版本的 XDB 地址库。
     *
     * @param address 待查询的公网地址
     * @return 国家、省份和城市信息，查询失败时返回空地区信息
     */
    private Map<String, String> lookup(InetAddress address) {
        try {
            String region = ip2Region.search(address.getAddress());
            if (region == null) {
                return UNKNOWN;
            }
            // 随项目提供的 XDB 格式为国家|省份|城市|运营商|国家代码。
            String[] parts = region.split("\\|", -1);
            return Map.of("country", part(parts, 0), "province", part(parts, 1), "city", part(parts, 2));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | InetAddressException e) {
            log.warn("离线 IP 地址库查询失败", e);
        }
        return UNKNOWN;
    }

    /**
     * 读取指定地区字段，将地址库中的占位符 0 转换为空字符串。
     *
     * @param parts 按竖线分隔后的地址库记录
     * @param index 地区字段下标
     * @return 去除首尾空白的字段值，字段缺失时返回空字符串
     */
    private static String part(String[] parts, int index) {
        return index >= parts.length || "0".equals(parts[index]) ? "" : parts[index].strip();
    }
}
