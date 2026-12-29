package com.xuan.config.properties;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;

/**
 * 阿里云 OSS 上传配置，支持从标准公网或内网 Endpoint 推导签名地域。
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
@Validated
@ConfigurationProperties("alioss")
public class AliOssProperties {

    /**
     * OSS 服务地址，初始化时统一转换为主机名。
     */
    @NotBlank
    @ToString.Include
    private String endpoint;

    /**
     * V4 签名地域，未指定时从标准服务地址推导。
     */
    private String region;

    /**
     * 访问密钥 ID。
     */
    @NotBlank
    private String accessKeyId;

    /**
     * 访问密钥，禁止写入日志。
     */
    @NotBlank
    private String accessKeySecret;

    /**
     * 接收上传对象的存储空间名称。
     */
    @NotBlank
    @Pattern(regexp = "[a-z0-9][a-z0-9-]{1,61}[a-z0-9]")
    @ToString.Include
    private String bucketName;

    /**
     * 可选的 CDN 域名，未配置时使用存储空间直链。
     */
    private String cdnDomain;

    /**
     * 统一域名格式。未指定地域时，从标准 Endpoint 中提取地域并去掉内网后缀。
     *
     * @throws IllegalArgumentException 域名格式不合法或无法推导签名地域
     */
    @PostConstruct
    void normalize() {
        endpoint = host(endpoint);
        if (cdnDomain != null && !cdnDomain.isBlank()) {
            cdnDomain = host(cdnDomain);
        }
        if (region == null || region.isBlank()) {
            Matcher match = java.util.regex.Pattern.compile("oss-([a-z]+-[a-z0-9-]+?)(?:-internal)?\\.aliyuncs\\.com")
                    .matcher(endpoint);
            if (!match.matches()) {
                throw new IllegalArgumentException("无法从 OSS Endpoint 推导地域，请配置 ALIOSS_REGION");
            }
            region = match.group(1);
        }
    }

    /**
     * 只保留主机名，拒绝可能改变对象访问地址的路径、端口和查询参数。
     *
     * @param value 配置的 OSS 服务地址或 CDN 域名
     * @return 去除协议和末尾斜杠的小写主机名
     */
    private static String host(String value) {
        String domain = value.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "").replaceFirst("/$", "");
        if (!domain.equals(URI.create("https://" + domain).getHost())) {
            throw new IllegalArgumentException("OSS Endpoint 和 CDN 域名不能包含路径、端口或查询参数");
        }
        return domain;
    }

    /**
     * 优先使用 CDN 域名，否则使用 Bucket 直链。返回地址不包含签名。
     *
     * @return 用于拼接对象路径的 HTTPS 基址
     */
    public String publicBaseUrl() {
        return "https://" + (cdnDomain == null || cdnDomain.isBlank() ? bucketName + "." + endpoint : cdnDomain);
    }

    /**
     * 核对展示图和附件直链的存储来源。
     *
     * @param uri 已校验主机名的地址
     * @return 使用当前桶或其 CDN 时为 true
     */
    public boolean isStorageHost(URI uri) {
        return uri.getHost().equalsIgnoreCase(cdnDomain) || uri.getHost().equalsIgnoreCase(bucketName + "." + endpoint);
    }
}
