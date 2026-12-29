package com.xuan.config;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSException;
import com.xuan.config.properties.AliOssProperties;
import com.xuan.integration.AliOssClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 使用测试配置和模拟客户端检查 OSS 装配和删除行为，不写入云端。
 */
class OssConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OssConfig.class)
            .withPropertyValues("alioss.endpoint=https://oss-cn-hangzhou.aliyuncs.com/",
                    "alioss.access-key-id=test-id", "alioss.access-key-secret=test-secret",
                    "alioss.bucket-name=test-bucket", "alioss.region=", "alioss.cdn-domain=");

    /**
     * 未配置端点时跳过 OSS，配置完整时复用同一个客户端。
     */
    @Test
    void createsSharedClientOnlyWhenConfigured() {
        runner.withPropertyValues("alioss.endpoint=").run(context ->
                assertThat(context).doesNotHaveBean(OSS.class).doesNotHaveBean(AliOssClient.class));
        runner.withPropertyValues("alioss.access-key-secret=").run(context -> assertThat(context).hasFailed());
        runner.run(context -> {
            assertThat(context).hasSingleBean(OSS.class).hasSingleBean(AliOssClient.class);
            AliOssProperties properties = context.getBean(AliOssProperties.class);
            assertThat(properties.getRegion()).isEqualTo("cn-hangzhou");
            assertThat(properties.toString()).doesNotContain("test-secret");
            assertThat(properties.publicBaseUrl()).isEqualTo("https://test-bucket.oss-cn-hangzhou.aliyuncs.com");
        });
    }

    /**
     * 目标对象已经不存在时允许继续清理数据库记录。
     */
    @Test
    void acceptsMissingObject() {
        OSS ossClient = mock(OSS.class);
        AliOssClient aliOssClient = new AliOssClient(ossClient, "test-bucket");
        String key = "private/audio/a.mp3";
        OSSException missing = mock(OSSException.class);
        when(missing.getErrorCode()).thenReturn("NoSuchKey");
        when(ossClient.deleteObject("test-bucket", key)).thenThrow(missing);
        aliOssClient.deleteFile(key);
        verify(ossClient).deleteObject("test-bucket", key);
    }

    /**
     * 存储桶不存在时保留原异常，防止配置错误导致文件记录被清空。
     */
    @Test
    void rejectsMissingBucket() {
        OSS ossClient = mock(OSS.class);
        AliOssClient aliOssClient = new AliOssClient(ossClient, "test-bucket");
        String key = "private/audio/a.mp3";
        OSSException missing = mock(OSSException.class);
        when(missing.getErrorCode()).thenReturn("NoSuchBucket");
        when(ossClient.deleteObject("test-bucket", key)).thenThrow(missing);
        assertThatThrownBy(() -> aliOssClient.deleteFile(key)).isSameAs(missing);
    }
}
