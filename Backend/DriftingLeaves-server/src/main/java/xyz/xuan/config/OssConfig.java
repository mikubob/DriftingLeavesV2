package xyz.xuan.config;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.util.Assert;

/**
 * 阿里云 OSS 配置
 */
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.oss")
public class OssConfig {

    private String endpoint;
    private String region;

    /**
     * 存储桶名称
     */
    @Getter
    private String bucket;

    private String accessKeyId;
    private String accessKeySecret;
    private int connectTimeout;
    private int socketTimeout;

    /**
     * 按需创建 OSS 客户端
     *
     * @return OSS 客户端
     */
    @Bean(destroyMethod = "shutdown")
    @Lazy
    public OSS ossClient() {
        Assert.hasText(endpoint, "请配置 OSS 访问节点");
        Assert.hasText(region, "请配置 OSS 地域");
        Assert.hasText(bucket, "请配置 OSS 存储桶");
        Assert.hasText(accessKeyId, "请配置 OSS AccessKey ID");
        Assert.hasText(accessKeySecret, "请配置 OSS AccessKey Secret");

        // V4 签名需要指定地域
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setSignatureVersion(SignVersion.V4);
        config.setConnectionTimeout(connectTimeout);
        config.setSocketTimeout(socketTimeout);

        return OSSClientBuilder.create()
                .endpoint(endpoint)
                .region(region)
                .credentialsProvider(new DefaultCredentialProvider(accessKeyId, accessKeySecret))
                .clientConfiguration(config)
                .build();
    }
}
