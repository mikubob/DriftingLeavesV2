package com.xuan.controller.admin;

import cn.dev33.satoken.stp.StpUtil;
import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.GetObjectRequest;
import com.aliyun.oss.model.OSSObject;
import com.aliyun.oss.model.ObjectMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.http.HttpRequest;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
        AdminTestSession session = login(ADMIN);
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
     * OSS 只读取申请的字节，长度异常时关闭流，不能把整份内容发给客户端。
     */
    @Test
    void readsBoundedObject() throws Exception {
        AdminTestSession session = login(PHONE);
        JsonNode file = check(upload(session, "a.txt", new byte[]{65, 66, 67}, Map.of()), 201, "OK").path("data");
        String path = file.path("previewUrl").stringValue().substring(4);
        OSSObject object = new OSSObject();
        InputStream input = spy(new ByteArrayInputStream(new byte[]{66}));
        object.setObjectContent(input);
        object.getObjectMetadata().setContentLength(1);
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(object);
        assertThat(readFile(authenticated(session, path).header("Range", "bytes=1-1"), 206).body()).containsExactly(66);
        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(client).getObject(request.capture());
        assertThat(request.getValue().getRange()).containsExactly(1, 1);
        assertThat(request.getValue().getKey()).endsWith(file.path("storedName").stringValue());
        verify(input).close();
        InputStream shortStream = spy(new ByteArrayInputStream(new byte[]{65}));
        object.setObjectContent(shortStream);
        check(authenticated(session, path), 503);
        verify(shortStream).close();
    }

    /**
     * 对象长度声明正确但内容被截断时关闭流，不能把已缓冲的半份内容拼在错误响应前。
     */
    @Test
    void discardsTruncatedContent() throws Exception {
        AdminTestSession session = login(ADMIN);
        String id = check(upload(session, "a.txt", new byte[]{65, 66, 67}, Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        OSSObject object = new OSSObject();
        object.getObjectMetadata().setContentLength(3);
        InputStream input = spy(new ByteArrayInputStream(new byte[]{65}));
        object.setObjectContent(input);
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(object);
        check(authenticated(session, ROOT + "/" + id + "/content"), 503, "SERVICE_UNAVAILABLE");
        verify(input).close();
    }

    /**
     * 匿名 HEAD 直接探测当前桶，错误和其他桶的对象均不返回下载地址。
     */
    @Test
    void probesObjectWithoutDownloading() throws Exception {
        AdminTestSession session = login(ADMIN);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", image);
        JsonNode file = check(upload(session, "a.png", image.toByteArray(), Map.of("publicImage", "1")),
                201, "OK").path("data");
        String path = "/blog/display-images/" + file.path("fileId").stringValue();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(image.size());
        when(client.getObjectMetadata(eq("test-bucket"), anyString())).thenReturn(metadata);
        assertThat(readFile(builder(path).HEAD(), 200).body()).isEmpty();
        jdbc.update("UPDATE blog_file SET bucket='other'");
        check(builder(path), 503);
        verify(client, org.mockito.Mockito.never()).getObject(any(GetObjectRequest.class));
    }

    /**
     * 上传复用原表单解析，重新解析从 OSS 读取。云端失败不能覆盖旧结果。
     */
    @Test
    void reparsesStoredAudio() throws Exception {
        AdminTestSession session = login(PHONE);
        byte[] audio = taggedAudio("[{\"time\":0,\"text\":\"测试\"}]");
        String id = check(upload(session, "a.mp3", audio, Map.of()), 201, "OK").at("/data/fileId").stringValue();
        OSSObject object = new OSSObject();
        object.getObjectMetadata().setContentLength(audio.length);
        InputStream input = spy(new ByteArrayInputStream(audio));
        object.setObjectContent(input);
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(object).thenThrow(new ClientException("secret"));
        JsonNode result = check(reparse(session, id), 200, "OK").path("data");
        assertThat(result.path("lyricType").stringValue()).isEqualTo("json");
        verify(input).close();
        assertThat(check(reparse(session, id), 503, "SERVICE_UNAVAILABLE").toString()).doesNotContain("secret");
        assertThat(get(session, ROOT + "/" + id).path("metadata")).isEqualTo(result);
    }

    /**
     * OSS 删除失败时保留记录。重试前仍须核对上传者，不能跳过整批权限检查。
     */
    @Test
    void retriesDeletionWithCurrentPermissions() throws Exception {
        AdminTestSession session = login(PHONE);
        grantDelete(2);
        String id = uploadText(session);
        String key = jdbc.queryForObject("SELECT object_key FROM blog_file", String.class);
        when(client.deleteObject("test-bucket", key)).thenThrow(new ClientException("secret")).thenReturn(null);
        JsonNode result = check(deleteFiles(session, id), 200, "OK").at("/data/results/0");
        assertThat(result.path("httpStatus").asInt()).isEqualTo(503);
        assertThat(result.toString()).doesNotContain("secret", "test-bucket", key);
        check(authenticated(session, ROOT + "/" + id), 200);
        jdbc.update("UPDATE blog_file SET uploader_id=1 WHERE file_id=?", id);
        String next = uploadText(session);
        check(deleteFiles(session, next, id), 403);
        check(authenticated(session, ROOT + "/" + next), 200);
        jdbc.update("UPDATE sys_role SET data_scope='ALL'");
        assertThat(check(deleteFiles(session, id), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        check(authenticated(session, ROOT + "/" + id), 404);
        check(authenticated(session, ROOT + "/" + next), 200);
        verify(client, org.mockito.Mockito.times(2)).deleteObject("test-bucket", key);
    }

    /**
     * 第一项访问 OSS 时尚未删除数据库记录。此时撤销会话或权限，剩余项均停止。
     *
     * @param logout 是否注销会话
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void stopsAfterLostAccess(boolean logout) throws Exception {
        AdminTestSession session = login(ADMIN);
        grantDelete(1);
        String first = uploadText(session);
        String second = uploadText(session);
        String last = uploadText(session);
        doAnswer(invocation -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive()).isFalse();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file WHERE file_id=?", Integer.class, first))
                    .isEqualTo(1);
            if (logout) {
                StpUtil.logoutByTokenValue(session.getToken());
            } else {
                jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:file:delete'");
            }
            return null;
        }).when(client).deleteObject(eq("test-bucket"), anyString());
        JsonNode items = check(deleteFiles(session, first, second, last), 200, "OK").at("/data/results");
        assertThat(items.get(0).path("httpStatus").asInt()).isEqualTo(200);
        assertThat(items.get(1).path("httpStatus").asInt()).isEqualTo(logout ? 401 : 403);
        assertThat(items.get(2).path("code").stringValue()).isEqualTo(logout ? "UNAUTHORIZED" : "FORBIDDEN");
        assertThat(jdbc.queryForList("SELECT file_id FROM blog_file", Long.class))
                .containsExactlyInAnyOrder(Long.valueOf(second), Long.valueOf(last));
        verify(client).deleteObject(eq("test-bucket"), anyString());
    }

    /**
     * 派生封面上传中断只补偿这个键，原音频和有效歌词仍能入库。
     */
    @Test
    void compensatesOnlyFailedCover() throws Exception {
        AdminTestSession session = login(PHONE);
        when(client.putObject(eq("test-bucket"), org.mockito.ArgumentMatchers.startsWith("private/images/"),
                any(InputStream.class), any(ObjectMetadata.class))).thenThrow(new ClientException("secret"));
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        assertThat(metadata.path("parseStatus").stringValue()).isEqualTo("PARTIAL");
        assertThat(metadata.path("coverFileId").isNull()).isTrue();
        assertThat(metadata.path("lyricType").stringValue()).isEqualTo("txt");
        assertThat(metadata.toString()).doesNotContain("secret");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file", Integer.class)).isEqualTo(2);
        verify(client).deleteObject(eq("test-bucket"), org.mockito.ArgumentMatchers.startsWith("private/images/"));
    }

    /**
     * 服务端接收结果不明时清理本次随机键，响应不回显 SDK 异常。
     */
    @Test
    void cleansUpFailedWrite() throws Exception {
        AdminTestSession session = login(PHONE);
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
        AdminTestSession session = login(ADMIN);
        check(upload(session, "reject.txt", new byte[]{65}, Map.of()), 400);
        verifyCleanup(session);
    }

    /**
     * 核对失败后清理的对象键与本次上传一致。
     *
     * @param session 当前登录会话
     */
    private void verifyCleanup(AdminTestSession session) throws Exception {
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(client).putObject(eq("test-bucket"), key.capture(), any(InputStream.class), any(ObjectMetadata.class));
        assertThat(key.getValue()).matches("private/lyrics/[a-f0-9-]{36}\\.txt");
        verify(client).deleteObject("test-bucket", key.getValue());
        assertThat(get(session, ROOT).path("total").stringValue()).isEqualTo("0");
    }

    /**
     * 配置的 CDN 必须对应当前桶的可读音频，不能当作普通外链跳过文件核对。
     */
    @Test
    void musicCdn() throws Exception {
        // 1. 只登记一个可读音频，另一个地址在文件库中不存在。
        AdminTestSession session = login(PHONE);
        jdbc.update("""
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                WHERE permission_code='blog:music:create'
                """);
        jdbc.update("""
                INSERT INTO blog_file(file_id,uploader_id,storage_type,bucket,object_key,mime_type,upload_usage,size_bytes)
                VALUES(51,?,'oss','test-bucket','private/audio/track.mp3','audio/mpeg','SONG',512)
                """, userId);
        ObjectMetadata objectMetadata = new ObjectMetadata();
        objectMetadata.setContentLength(512);
        when(client.getObjectMetadata("test-bucket", "private/audio/track.mp3")).thenReturn(objectMetadata);

        // 2. 同一域名下，只有登记过的音频才能加入曲库。
        String musicForm = """
                {"title":"手填","overrideFields":["TITLE"],"audioUrl":"https://cdn.test/private/audio/track.mp3",
                 "status":1,"sortOrder":0}
                """;
        // 3. 其他上传者和其他桶中的同名对象都不可见，也不能发起存储探测。
        jdbc.update("""
                INSERT INTO blog_file(file_id,uploader_id,storage_type,bucket,object_key,mime_type,upload_usage,size_bytes)
                VALUES(52,41,'oss','test-bucket','private/audio/other.mp3','audio/mpeg','SONG',512),
                      (53,?,'oss','other-bucket','private/audio/wrong.mp3','audio/mpeg','SONG',512)
                """, userId);
        jdbc.update("""
                UPDATE sys_role_permission SET role_id=2 WHERE permission_id=(
                    SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:query')
                """);
        for (String audioName : new String[]{"track", "missing", "other", "wrong"}) {
            HttpRequest.Builder request = authenticated(session, "/admin/music")
                    .header(EXPECTED, session.getAccountId())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(musicForm.replace("track", audioName)));
            if ("track".equals(audioName)) {
                assertThat(check(request, 201, "OK").at("/data/audioFileId").stringValue()).isEqualTo("51");
            } else {
                check(request, 404);
            }
        }
        verify(client).getObjectMetadata("test-bucket", "private/audio/track.mp3");
        verifyNoMoreInteractions(client);
    }
}
