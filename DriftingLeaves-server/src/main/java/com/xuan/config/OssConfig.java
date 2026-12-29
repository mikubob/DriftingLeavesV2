package com.xuan.config;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import com.xuan.config.properties.AliOssProperties;
import com.xuan.integration.AliOssClient;
import org.jspecify.annotations.NullMarked;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * 阿里云 OSS 配置类，指定 Endpoint 后才创建共享客户端。
 */
@Configuration(proxyBeanMethods = false)
@Conditional(OssConfig.EndpointConfigured.class)
@EnableConfigurationProperties(AliOssProperties.class)
public class OssConfig {

    /**
     * 未设置 Endpoint 或只填入空白字符时，跳过配置绑定和客户端初始化。
     */
    static class EndpointConfigured implements Condition {

        /**
         * 在绑定 OSS 配置属性前检查是否已指定服务地址。
         *
         * @param context 配置条件上下文
         * @param metadata 当前配置类的注解元数据
         * @return Endpoint 含有非空白字符时返回 true
         */
        @Override
        @NullMarked
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("alioss.endpoint"));
        }
    }

    /**
     * 使用 Bucket 所在地域进行 V4 签名，应用关闭时由 Spring 释放连接池。
     *
     * @param aliOssProperties 已校验的 OSS 配置
     * @return 应用共享的 OSS 客户端
     */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    OSS ossClient(AliOssProperties aliOssProperties) {
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setSignatureVersion(SignVersion.V4);
        return OSSClientBuilder.create()
                .endpoint("https://" + aliOssProperties.getEndpoint())
                .region(aliOssProperties.getRegion())
                .credentialsProvider(new DefaultCredentialProvider(
                        aliOssProperties.getAccessKeyId(), aliOssProperties.getAccessKeySecret()))
                .clientConfiguration(config)
                .build();
    }

    /**
     * 允许应用提供自定义上传客户端，默认复用共享客户端。
     *
     * @param ossClient OSS 客户端
     * @param aliOssProperties 存储空间配置
     * @return 用于读写和删除文件的客户端
     */
    @Bean
    @ConditionalOnMissingBean
    AliOssClient aliOssClient(OSS ossClient, AliOssProperties aliOssProperties) {
        return new AliOssClient(ossClient, aliOssProperties.getBucketName());
    }
}
