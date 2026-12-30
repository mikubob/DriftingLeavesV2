package xyz.xuan.server.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * 阿里云 OSS 配置属性
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.oss")
public class OssProperties {

    // 访问节点
    private String endpoint;

    // 存储地域
    private String region;

    // 存储桶名称
    private String bucket;

    // 访问密钥 ID
    private String accessKeyId;

    // 访问密钥 Secret
    private String accessKeySecret;

    // 连接超时时间（毫秒）
    private int connectTimeout;

    // 读取超时时间（毫秒）
    private int socketTimeout;

    /**
     * 创建客户端前校验 OSS 必填配置
     *
     * @throws IllegalArgumentException 缺少必填配置
     */
    public void validate() {
        Assert.hasText(endpoint, "请配置 OSS 访问节点");
        Assert.hasText(region, "请配置 OSS 地域");
        Assert.hasText(bucket, "请配置 OSS 存储桶");
        Assert.hasText(accessKeyId, "请配置 OSS AccessKey ID");
        Assert.hasText(accessKeySecret, "请配置 OSS AccessKey Secret");
    }
}
