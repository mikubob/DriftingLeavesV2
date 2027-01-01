package xyz.xuan.server.config;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.util.Assert;
import xyz.xuan.server.properties.OssProperties;

/**
 * 阿里云 OSS 客户端配置
 */
@Configuration
@RequiredArgsConstructor
public class OssConfig {

    private final OssProperties ossProperties;

    /**
     * 按需创建 OSS 客户端
     *
     * @return OSS 客户端
     * @throws IllegalArgumentException 缺少必填配置
     */
    @Bean(destroyMethod = "shutdown")
    @Lazy
    public OSS ossClient() {
        Assert.hasText(ossProperties.getEndpoint(), "请配置 OSS 访问节点");
        Assert.hasText(ossProperties.getRegion(), "请配置 OSS 地域");
        Assert.hasText(ossProperties.getBucket(), "请配置 OSS 存储桶");
        Assert.hasText(ossProperties.getAccessKeyId(), "请配置 OSS AccessKey ID");
        Assert.hasText(ossProperties.getAccessKeySecret(), "请配置 OSS AccessKey Secret");

        // V4 签名需要指定地域
        ClientBuilderConfiguration clientConfiguration = new ClientBuilderConfiguration();
        clientConfiguration.setSignatureVersion(SignVersion.V4);
        clientConfiguration.setConnectionTimeout(ossProperties.getConnectTimeout());
        clientConfiguration.setSocketTimeout(ossProperties.getSocketTimeout());

        return OSSClientBuilder.create()
                .endpoint(ossProperties.getEndpoint())
                .region(ossProperties.getRegion())
                .credentialsProvider(new DefaultCredentialProvider(
                        ossProperties.getAccessKeyId(), ossProperties.getAccessKeySecret()))
                .clientConfiguration(clientConfiguration)
                .build();
    }
}
