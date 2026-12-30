package xyz.xuan.server.utils;

import io.netty.util.NetUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.experimental.UtilityClass;
import xyz.xuan.common.exception.BusinessException;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * 客户端 IP 获取和地址转换
 */
@UtilityClass
public class IpUtils {

    /**
     * 获取由容器按可信代理配置还原的客户端地址
     *
     * @param request 当前请求
     * @return 规范化的 IP 地址
     */
    public String getClientIp(HttpServletRequest request) {
        // 转发头由 Tomcat 统一处理，业务代码只读取连接地址
        return normalize(request.getRemoteAddr());
    }

    /**
     * 统一 IPv6 写法，将 IPv4 映射地址还原为 IPv4
     *
     * @param ip IP 地址
     * @return 规范化的 IP 地址
     * @throws BusinessException 地址格式错误
     */
    public String normalize(String ip) {
        return NetUtil.toAddressString(parseIpAddress(ip));
    }

    /**
     * 转换为封禁表和离线归属地库使用的网络字节序
     *
     * @param ip IP 地址
     * @return IPv4 的 4 字节或 IPv6 的 16 字节
     * @throws BusinessException 地址格式错误
     */
    public byte[] toBytes(String ip) {
        return parseIpAddress(ip).getAddress();
    }

    /**
     * 还原封禁表中的 IP 地址
     *
     * @param address IP 字节
     * @return 规范化的 IP 地址
     * @throws BusinessException 地址长度错误
     */
    public String fromBytes(byte[] address) {
        return NetUtil.toAddressString(toInetAddress(address));
    }

    /**
     * 判断是否为内网、回环、链路本地或未指定地址
     *
     * @param ip IP 地址
     * @return 是否为本地地址
     * @throws BusinessException 地址格式错误
     */
    public boolean isInternalIp(String ip) {
        InetAddress address = parseIpAddress(ip);
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()) {
            return true;
        }
        if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
            return true;
        }

        byte[] addressBytes = address.getAddress();
        if (addressBytes.length != 16) {
            return false;
        }
        // IPv6 唯一本地地址 fc00::/7
        return (addressBytes[0] & 0xfe) == 0xfc;
    }

    /**
     * 仅解析 IP 字面量，不查询域名
     *
     * @param ip IP 地址
     * @return 地址对象
     * @throws BusinessException 地址格式错误
     */
    private InetAddress parseIpAddress(String ip) {
        if (ip == null || ip.isBlank()) {
            throw new BusinessException(400, "IP 地址格式错误");
        }
        if (ip.contains("%") || ip.startsWith("[")) {
            throw new BusinessException(400, "IP 地址格式错误");
        }
        return toInetAddress(NetUtil.createByteArrayFromIpAddressString(ip));
    }

    /**
     * 通过 JDK 统一处理 IPv4 映射地址
     *
     * @param address IP 字节
     * @return 地址对象
     * @throws BusinessException 地址长度错误
     */
    private InetAddress toInetAddress(byte[] address) {
        try {
            return InetAddress.getByAddress(address);
        } catch (UnknownHostException exception) {
            throw new BusinessException(400, "IP 地址格式错误");
        }
    }
}
