package com.xuan;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.xuan.config.OssConfiguration;
import com.xuan.properties.AliOssProperties;
import com.xuan.utils.AliOssUtil;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 使用测试配置和模拟客户端检查 OSS 装配及上传行为，不写入云端。 */
class OssConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OssConfiguration.class)
            .withPropertyValues("alioss.endpoint=https://oss-cn-hangzhou.aliyuncs.com/",
                    "alioss.access-key-id=test-id", "alioss.access-key-secret=test-secret",
                    "alioss.bucket-name=test-bucket", "alioss.region=", "alioss.cdn-domain=");

    @Test
    void createsSharedClientOnlyWhenConfigured() {
        runner.withPropertyValues("alioss.endpoint=").run(context ->
                assertThat(context).doesNotHaveBean(OSS.class).doesNotHaveBean(AliOssUtil.class));
        runner.withPropertyValues("alioss.access-key-secret=").run(context -> assertThat(context).hasFailed());
        runner.run(context -> {
            assertThat(context).hasSingleBean(OSS.class).hasSingleBean(AliOssUtil.class);
            AliOssProperties properties = context.getBean(AliOssProperties.class);
            assertThat(properties.region()).isEqualTo("cn-hangzhou");
            assertThat(properties.toString()).doesNotContain("test-secret");
            assertThat(properties.publicBaseUrl()).isEqualTo("https://test-bucket.oss-cn-hangzhou.aliyuncs.com");
        });
    }

    @Test
    void uploadsOriginalNameAndEncodesCdnUrl() {
        OSS client = mock(OSS.class);
        runner.withBean(OSS.class, () -> client).withPropertyValues("alioss.cdn-domain=cdn.example.com")
                .run(context -> {
                    AliOssUtil util = context.getBean(AliOssUtil.class);
                    String url = util.upload(new byte[]{1}, ".PNG", "图 #1.png");
                    verify(client).putObject(eq("test-bucket"), eq("image/图 #1.png"), any(InputStream.class));
                    assertThat(url).isEqualTo("https://cdn.example.com/image/%E5%9B%BE%20%231.png");
                });
    }

    @Test
    void rejectsPathsAndPropagatesUploadFailure() {
        OSS client = mock(OSS.class);
        AliOssUtil util = new AliOssUtil(client, "test-bucket", "https://cdn.example.com");
        assertThatIllegalArgumentException().isThrownBy(() -> util.upload(new byte[0], "mp3", "../a.mp3"));
        verifyNoInteractions(client);
        when(client.putObject(eq("test-bucket"), eq("audio/a.mp3"), any(InputStream.class)))
                .thenThrow(new ClientException("upload failed"));
        assertThatThrownBy(() -> util.upload(new byte[0], "mp3", "a.mp3")).isInstanceOf(ClientException.class);
    }
}
