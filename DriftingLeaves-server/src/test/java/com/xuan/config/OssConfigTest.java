package com.xuan.config;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.xuan.integration.oss.AliOssClient;
import com.xuan.properties.AliOssProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 使用测试配置和模拟客户端检查 OSS 装配及上传行为，不写入云端。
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
     * 上传时保留原文件名，生成 CDN 地址时编码空格和特殊字符。
     */
    @Test
    void uploadsOriginalNameAndEncodesCdnUrl() {
        OSS client = mock(OSS.class);
        runner.withBean(OSS.class, () -> client).withPropertyValues("alioss.cdn-domain=cdn.example.com")
                .run(context -> {
                    AliOssClient uploader = context.getBean(AliOssClient.class);
                    String url = uploader.upload(new byte[]{1}, ".PNG", "图 #1.png");
                    verify(client).putObject(eq("test-bucket"), eq("image/图 #1.png"), any(InputStream.class));
                    assertThat(url).isEqualTo("https://cdn.example.com/image/%E5%9B%BE%20%231.png");
                });
    }

    /**
     * 拒绝带路径的文件名，上传异常应传给调用方。
     */
    @Test
    void rejectsPathsAndPropagatesUploadFailure() {
        OSS client = mock(OSS.class);
        AliOssClient uploader = new AliOssClient(client, "test-bucket", "https://cdn.example.com");
        assertThatIllegalArgumentException().isThrownBy(() -> uploader.upload(new byte[0], "mp3", "../a.mp3"));
        verifyNoInteractions(client);
        when(client.putObject(eq("test-bucket"), eq("audio/a.mp3"), any(InputStream.class)))
                .thenThrow(new ClientException("upload failed"));
        assertThatThrownBy(() -> uploader.upload(new byte[0], "mp3", "a.mp3")).isInstanceOf(ClientException.class);
    }
}
