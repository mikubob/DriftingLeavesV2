package com.xuan.properties;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;

/** OSS 上传配置。标准公网和内网 Endpoint 可直接推导 V4 签名地域。 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Validated
@ConfigurationProperties("alioss")
public class AliOssProperties {

    @NotBlank
    private String endpoint;

    private String region;

    @NotBlank
    private String accessKeyId;

    @NotBlank
    private String accessKeySecret;

    @NotBlank
    @Pattern(regexp = "[a-z0-9][a-z0-9-]{1,61}[a-z0-9]")
    private String bucketName;

    private String cdnDomain;

    /** 统一域名格式。未指定地域时，从标准 Endpoint 中提取地域并去掉内网后缀。 */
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

    /** 只保留主机名，拒绝可能改变对象访问地址的路径、端口和查询参数。 */
    private static String host(String value) {
        String domain = value.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "").replaceFirst("/$", "");
        if (!domain.equals(URI.create("https://" + domain).getHost())) {
            throw new IllegalArgumentException("OSS Endpoint 和 CDN 域名不能包含路径、端口或查询参数");
        }
        return domain;
    }

    /** 优先使用 CDN 域名，否则使用 Bucket 直链。返回地址不包含签名。 */
    public String publicBaseUrl() {
        return "https://" + (cdnDomain == null || cdnDomain.isBlank() ? bucketName + "." + endpoint : cdnDomain);
    }

    /** 仅输出域名和 Bucket 名，避免泄露访问密钥。 */
    @Override
    public String toString() {
        return "AliOssProperties[endpoint=" + endpoint + ", bucketName=" + bucketName + "]";
    }
}
