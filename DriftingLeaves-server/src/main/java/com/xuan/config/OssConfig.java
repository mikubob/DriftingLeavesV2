package com.xuan.config;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import com.xuan.properties.AliOssProperties;
import com.xuan.utils.AliOssUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/** 配置 Endpoint 后启用，整个应用共享一个 OSS 客户端。 */
@Configuration(proxyBeanMethods = false)
@Conditional(OssConfig.EndpointConfigured.class)
@EnableConfigurationProperties(AliOssProperties.class)
public class OssConfig {
    /** 未设置 Endpoint 或只填入空白字符时，跳过配置绑定和客户端初始化。 */
    static class EndpointConfigured implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("alioss.endpoint"));
        }
    }

    /** 使用 Bucket 所在地域进行 V4 签名，应用关闭时由 Spring 释放连接池。 */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    OSS ossClient(AliOssProperties properties) {
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setSignatureVersion(SignVersion.V4);
        return OSSClientBuilder.create()
                .endpoint("https://" + properties.getEndpoint())
                .region(properties.getRegion())
                .credentialsProvider(new DefaultCredentialProvider(properties.getAccessKeyId(), properties.getAccessKeySecret()))
                .clientConfiguration(config)
                .build();
    }

    /** 允许应用提供自定义上传工具，默认复用共享客户端。 */
    @Bean
    @ConditionalOnMissingBean
    AliOssUtil aliOssUtil(OSS client, AliOssProperties properties) {
        return new AliOssUtil(client, properties.getBucketName(), properties.publicBaseUrl());
    }
}
