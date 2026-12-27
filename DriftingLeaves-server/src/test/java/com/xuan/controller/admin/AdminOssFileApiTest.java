package com.xuan.controller.admin;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.ObjectMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 复用真实上传接口，以 SDK 替身核对 OSS 权限、CDN 地址和失败补偿。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:ossfiles;MODE=MySQL", "alioss.endpoint=oss.test",
        "alioss.region=cn-test", "alioss.bucket-name=test-bucket", "alioss.access-key-id=test-id",
        "alioss.access-key-secret=test-secret", "alioss.cdn-domain=cdn.test"
})
class AdminOssFileApiTest extends AdminFileApiSupport {

    @MockitoBean private OSS client;

    /**
     * 同一张图分别上传到公开和受限分区，只有公开图返回 CDN 直链。
     */
    @Test
    void separatesPublicObjects() throws Exception {
        Session session = login(ADMIN);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", image);
        for (boolean display : new boolean[]{true, false}) {
            JsonNode file = check(upload(session, "test.png", image.toByteArray(),
                    Map.of("publicImage", display ? "1" : "0")), 201, "OK").path("data");
            String key = (display ? "public/images/" : "private/images/") + file.path("storedName").stringValue();
            assertThat(file.path("storageType").stringValue()).isEqualTo("oss");
            assertThat(file.toString()).doesNotContain("test-bucket", "test-secret", "oss.test", "private/");
            if (display) {
                assertThat(file.path("url").stringValue()).isEqualTo("https://cdn.test/" + key);
            } else {
                assertThat(file.path("url").isNull()).isTrue();
            }
            ArgumentCaptor<ObjectMetadata> metadata = ArgumentCaptor.forClass(ObjectMetadata.class);
            verify(client).putObject(eq("test-bucket"), eq(key), any(InputStream.class), metadata.capture());
            assertThat(metadata.getValue().getContentLength()).isEqualTo(image.size());
            assertThat(metadata.getValue().getContentType()).isEqualTo("image/png");
            assertThat(metadata.getValue().getRawMetadata().get("x-oss-object-acl").toString())
                    .isEqualTo(display ? "public-read" : "private");
        }
    }

    /**
     * 服务端接收结果不明时清理本次随机键，响应不回显 SDK 异常。
     */
    @Test
    void cleansUpFailedWrite() throws Exception {
        Session session = login(PHONE);
        when(client.putObject(anyString(), anyString(), any(InputStream.class), any(ObjectMetadata.class)))
                .thenThrow(new ClientException("test-secret"));
        JsonNode result = check(upload(session, "a.txt", new byte[]{65}, Map.of()), 503, "SERVICE_UNAVAILABLE");
        assertThat(result.toString()).doesNotContain("test-secret", "test-bucket");
        verifyCleanup(session);
    }

    /**
     * 云端写入成功而数据库失败时同样回收对象。
     */
    @Test
    void cleansUpFailedInsert() throws Exception {
        Session session = login(ADMIN);
        check(upload(session, "reject.txt", new byte[]{65}, Map.of()), 400);
        verifyCleanup(session);
    }

    /**
     * 核对失败后清理的对象键与本次上传一致。
     *
     * @param session 当前登录会话
     */
    private void verifyCleanup(Session session) throws Exception {
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(client).putObject(eq("test-bucket"), key.capture(), any(InputStream.class), any(ObjectMetadata.class));
        assertThat(key.getValue()).matches("private/lyrics/[a-f0-9-]{36}\\.txt");
        verify(client).deleteObject("test-bucket", key.getValue());
        assertThat(get(session, ROOT).path("total").stringValue()).isEqualTo("0");
    }
}
