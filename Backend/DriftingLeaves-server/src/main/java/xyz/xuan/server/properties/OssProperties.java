package xyz.xuan.server.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 阿里云 OSS 配置属性
 */
@Getter
@Setter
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
}
