package com.xuan.controller.admin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.RandomAccessFile;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 通过真实 HTTP 登录管理网页和 Android，验证文件库权限、上传和异步审计。
 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "[0-9]+")
class AdminFileApiTest extends AdminFileApiSupport {

    @Autowired private TransactionTemplate transaction;

    /**
     * 两端上传后均可查列表和详情，公开图片可直接用作本人头像。
     *
     * @param client 管理终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void uploadsAndReadsDisplayImage(String client) throws Exception {
        Session session = login(client);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", image);
        JsonNode file = check(upload(session, "portrait.PNG", image.toByteArray(),
                Map.of("publicImage", "1", "usage", "AVATAR")), 201, "OK").path("data");
        String id = file.path("fileId").stringValue();
        String name = file.path("storedName").stringValue();
        assertThat(name).matches("[a-f0-9-]{36}\\.png");
        assertThat(file.size()).isEqualTo(12);
        assertThat(file.path("originalName").stringValue()).isEqualTo("portrait.PNG");
        assertThat(file.path("uploaderId").stringValue()).isEqualTo(session.accountId());
        assertThat(file.path("mimeType").stringValue()).isEqualTo("image/png");
        assertThat(file.path("usage").stringValue()).isEqualTo("AVATAR");
        assertThat(file.path("publicImage").booleanValue()).isTrue();
        assertThat(file.path("storageType").stringValue()).isEqualTo("local");
        assertThat(file.path("sizeBytes").stringValue()).isEqualTo(String.valueOf(image.size()));
        assertThat(file.path("createTime").stringValue()).matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d");
        assertThat(file.path("previewUrl").stringValue()).isEqualTo("/api/admin/files/" + id + "/content");
        String url = BLOG + "/api/blog/display-images/" + id;
        assertThat(file.path("url").stringValue()).isEqualTo(url);
        assertThat(Files.readAllBytes(directory.resolve("public/images/" + name))).isEqualTo(image.toByteArray());
        assertThat(get(session, ROOT + "?keyword=" + name).at("/records/0")).isEqualTo(file);
        JsonNode detail = get(session, ROOT + "/" + id);
        assertThat(detail.size()).isEqualTo(13);
        assertThat(detail.path("metadata").isNull()).isTrue();
        check(authenticated(session, "/admin/users/" + userId).header(EXPECTED, session.accountId())
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"avatar\":\"" + url + "\"}")), 200);
        assertThat(jdbc.queryForObject("SELECT file_id FROM blog_file_reference WHERE source_type='USER_AVATAR'",
                Long.class)).isEqualTo(Long.valueOf(id));
    }

    /**
     * 受限图也属于上传者，不能借用公开图路径设置头像或直接删掉上传者。
     */
    @Test
    void protectsPrivateImageAndUploader() throws Exception {
        Session session = login(PHONE);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", image);
        JsonNode file = check(upload(session, "private.png", image.toByteArray(), Map.of("usage", "AVATAR")),
                201, "OK").path("data");
        assertThat(file.path("url").isNull()).isTrue();
        String url = BLOG + "/api/blog/display-images/" + file.path("fileId").stringValue();
        check(authenticated(session, "/admin/users/" + userId).header(EXPECTED, session.accountId())
                .header("Content-Type", "application/json").method("PATCH",
                        HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(Map.of("avatar", url)))), 404);
        check(authenticated(session, "/admin/users?ids=" + userId).header(EXPECTED, session.accountId()).DELETE(),
                409, "CONFLICT");
        assertThat(get(session, ROOT).at("/records/0")).isEqualTo(file);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file_reference", Integer.class)).isZero();
    }

    /**
     * 同一毫秒用 ID 决定顺序，字面匹配通配符，指定他人 ID 也不能扩大本人范围。
     */
    @Test
    void filtersWithinUploaderScope() throws Exception {
        Session session = login(PHONE);
        jdbc.update("""
                INSERT INTO blog_file VALUES
                (7,?,'a%_b.txt','local','','private/lyrics/a.txt','text/plain','LYRIC',1,'2026-12-27 10:20:30'),
                (8,?,'another.txt','local','','private/lyrics/b.txt','text/plain','LYRIC',2,'2026-12-27 10:20:30'),
                (9,1,'a%_b.txt','oss','hidden','private/lyrics/c.txt','text/plain','LYRIC',3,'2026-12-27 10:20:30')
                """, userId, userId);
        String filter = "?keyword=%25_&mimeType=text/plain&uploaderId=1";
        assertThat(get(session, ROOT + filter).at("/records/0/fileId").stringValue()).isEqualTo("9");
        assertThat(get(session, ROOT + "/9").path("url").isNull()).isTrue();
        jdbc.update("UPDATE sys_role SET data_scope='SELF' WHERE role_id=1");
        assertThat(get(session, ROOT + filter).path("total").stringValue()).isEqualTo("0");
        check(authenticated(session, ROOT + "/9"), 404);
        check(authenticated(session, ROOT + "/99"), 404);
        JsonNode page = get(session, ROOT + "?pageSize=1");
        assertThat(page.path("totalPages").stringValue()).isEqualTo("2");
        assertThat(page.at("/records/0/fileId").stringValue()).isEqualTo("8");
        assertThat(get(session, ROOT + "?pageSize=1&page=3").path("records").isEmpty()).isTrue();
        assertThat(get(session, ROOT + "?keyword=%25_").path("total").stringValue()).isEqualTo("1");
        assertThat(get(session, ROOT + "?mimeType=image/png").path("records").isEmpty()).isTrue();
    }

    /**
     * 不触发解析，按大 ID 读取最近一次结果，范围外派生文件不输出 ID 和链接。
     */
    @Test
    void readsExistingMetadata() throws Exception {
        Session session = login(ADMIN);
        String id = "9007199254740993";
        jdbc.update("""
                INSERT INTO blog_file VALUES
                (9007199254740993,?,'song.mp3','oss','hidden','private/audio/song.mp3','audio/mpeg','SONG',20,NOW()),
                (21,?,'cover.png','local','','private/images/cover.png','image/png','MUSIC_COVER',25,NOW()),
                (22,1,'lines.lrc','local','','private/lyrics/lines.lrc','text/plain','LYRIC',12,NOW())
                """, userId, userId);
        String path = ROOT + "/" + id;
        assertThat(get(session, path).path("metadata").isNull()).isTrue();
        jdbc.execute("""
                INSERT INTO blog_audio_metadata VALUES
                (9007199254740993,'曲名','歌手','专辑',12999,21,22,'lrc','PARTIAL','v1','BAD_FRAME','2026-12-27 01:02:03')
                """);
        JsonNode detail = get(session, path);
        assertThat(detail.path("fileId").stringValue()).isEqualTo(id);
        assertThat(detail.toString()).doesNotContain("private/", "hidden", "objectKey");
        assertThat(detail.path("metadata")).isEqualTo(mapper.readTree("""
                {"audioFileId":"9007199254740993","title":"曲名","artist":"歌手","album":"专辑",
                 "durationSeconds":12,"durationMs":12999,"coverFileId":"21","lyricFileId":"22","lyricType":"lrc",
                 "coverUrl":"/api/blog/music/files/21/content","lyricUrl":"/api/blog/music/files/22/content",
                 "parseStatus":"PARTIAL","parserVersion":"v1","errorCode":"BAD_FRAME","parsedAt":"2026-12-27 01:02"}
                """));
        jdbc.update("""
                UPDATE sys_role_permission SET role_id=2 WHERE permission_id=(
                    SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:query')
                """);
        JsonNode metadata = get(session, path).path("metadata");
        assertThat(metadata.path("coverFileId").stringValue()).isEqualTo("21");
        assertThat(metadata.path("lyricFileId").isNull()).isTrue();
        assertThat(metadata.path("lyricUrl").isNull()).isTrue();
        assertThat(metadata.path("lyricType").isNull()).isTrue();
    }

    /**
     * 入口、上传和查询分别撤权，写入还需校验预期账号。
     *
     * @param client 管理终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void separatesPermissions(String client) throws Exception {
        Session session = login(client);
        byte[] body = {65};
        check(multipart(authenticated(session, ROOT), "a.txt", body, Map.of()), 400);
        check(upload(session, "a.txt", body, Map.of()).setHeader(EXPECTED, "1"), 409, "SESSION_ACCOUNT_CHANGED");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:file:upload'");
        get(session, ROOT);
        check(upload(session, "a.txt", body, Map.of()), 403);
        for (String permission : List.of("admin:access", "blog:file:query")) {
            jdbc.update("UPDATE sys_permission SET status=CASE WHEN permission_code=? THEN 0 ELSE 1 END", permission);
            check(authenticated(session, ROOT), 403);
            check(authenticated(session, ROOT + "/1"), 403);
            check(upload(session, "a.txt", body, Map.of()), permission.equals("admin:access") ? 403 : 201);
        }
    }

    /**
     * 匿名、博客和混用凭据均不能操作文件库。
     */
    @Test
    void isolatesSessions() throws Exception {
        Session web = login(ADMIN);
        Session mobile = login(PHONE);
        Session blog = login(BLOG);
        for (String path : List.of(ROOT, ROOT + "/1")) {
            check(builder(path), 401);
            check(authenticated(blog, path), 403);
            check(authenticated(web, path).header("Authorization", "Bearer " + mobile.token()), 403);
        }
        check(multipart(builder(ROOT), "a.txt", new byte[]{65}, Map.of()), 401);
        check(upload(blog, "a.txt", new byte[]{65}, Map.of()), 403);
        check(upload(web, "a.txt", new byte[]{65}, Map.of()).header("Authorization", "Bearer " + mobile.token()), 403);
    }

    /**
     * 校验路径、分页、单文件表单和大小上限，错误请求不写记录。
     */
    @Test
    void validatesRequest() throws Exception {
        Session session = login(ADMIN);
        for (String suffix : List.of("?page=0", "?pageSize=101", "?uploaderId=01", "?keyword=%20",
                "?mimeType=bad", "/01", "/0", "/9223372036854775808")) {
            check(authenticated(session, ROOT + suffix), 400);
        }
        check(authenticated(session, ROOT).header(EXPECTED, session.accountId())
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")), 415);
        check(upload(session, "a.txt", new byte[0], Map.of()), 400);
        check(upload(session, "a.txt", new byte[]{65}, Map.of("publicImage", "true")), 400);
        check(upload(session, "a.exe", new byte[]{65}, Map.of()), 415);
        check(upload(session, "a.txt", new byte[1024 * 1024 + 1], Map.of()), 413);
        String extra = "\r\n--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"b.txt\"\r\n\r\nb";
        check(upload(session, "a.txt", extra.getBytes(StandardCharsets.UTF_8), Map.of()), 400);
        assertThat(get(session, ROOT).path("total").stringValue()).isEqualTo("0");
    }

    /**
     * 通过实际容器发送 128 MiB WAV，完整请求超出 129 MiB 时必须返回 413。
     */
    @Test
    void enforcesMultipartLimits() throws Exception {
        Session session = login(PHONE);
        Path sample = directory.resolve("boundary.wav");
        int size = 128 * 1024 * 1024;
        try (RandomAccessFile file = new RandomAccessFile(sample.toFile(), "rw")) {
            file.write(new ClassPathResource("media/silence.wav").getContentAsByteArray());
            file.setLength(size);
            file.seek(4);
            file.writeInt(Integer.reverseBytes(size - 8));
            file.seek(40);
            file.writeInt(Integer.reverseBytes(size - 44));
        }
        String prefix = "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"test.wav\"\r\n\r\n";
        String suffix = "\r\n--" + BOUNDARY + "--\r\n";
        for (int extra : List.of(0, 1024 * 1024)) {
            HttpRequest.Builder request = authenticated(session, ROOT).header(EXPECTED, session.accountId())
                    .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                    .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(prefix),
                            HttpRequest.BodyPublishers.ofFile(sample), HttpRequest.BodyPublishers.ofByteArray(new byte[extra]),
                            HttpRequest.BodyPublishers.ofString(suffix)));
            check(request, extra == 0 ? 201 : 413);
        }
        JsonNode page = get(session, ROOT);
        assertThat(page.path("total").stringValue()).isEqualTo("1");
        assertThat(page.at("/records/0/sizeBytes").stringValue()).isEqualTo(Integer.toString(size));
        assertThat(page.at("/records/0/usage").stringValue()).isEqualTo("SONG");
        String id = page.at("/records/0/fileId").stringValue();
        assertThat(get(session, ROOT + "/" + id).path("metadata").isNull()).isTrue();
    }

    /**
     * 成功和失败均异步留痕，受限歌词不暴露直链、参数原文或内容。
     */
    @Test
    void auditsUploadWithoutContent() throws Exception {
        Session session = login(PHONE);
        byte[] bytes = "[00:01.20]测试行".getBytes(StandardCharsets.UTF_8);
        JsonNode file = check(upload(session, "lines.lrc", bytes, Map.of()), 201, "OK").path("data");
        assertThat(file.path("usage").stringValue()).isEqualTo("LYRIC");
        assertThat(file.path("publicImage").booleanValue()).isFalse();
        assertThat(file.path("url").isNull()).isTrue();
        assertThat(file.toString()).doesNotContain("测试行", "bucket", "objectKey", "private/");
        check(upload(session, "lines.lrc", bytes, Map.of("publicImage", "1")), 400);
        await().untilAsserted(() -> {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT target_id,operation_data,result,error_message FROM sys_operation_log WHERE user_id=?
                    AND operation_type='create' AND permission_code='blog:file:upload' AND operation_target='blog:file'
                    ORDER BY result DESC
                    """, userId);
            assertThat(rows).hasSize(2);
            assertThat(rows.getFirst().get("TARGET_ID").toString()).isEqualTo(file.path("fileId").stringValue());
            assertThat(rows.getLast().get("ERROR_MESSAGE")).isEqualTo("VALIDATION_ERROR");
            assertThat(rows).allSatisfy(row -> assertThat(row.get("OPERATION_DATA")).isEqualTo("{}"));
        });
    }

    /**
     * 数据库拒绝插入时删除刚写入的对象，保留同目录下其他文件。
     */
    @Test
    void cleansUpAfterDatabaseFailure() throws Exception {
        Session session = login(ADMIN);
        check(upload(session, "ok.txt", new byte[]{65}, Map.of()), 201);
        List<Path> before = storedFiles();
        check(upload(session, "reject.txt", new byte[]{65}, Map.of()), 400);
        assertThat(storedFiles()).containsExactlyInAnyOrderElementsOf(before);
        assertThat(get(session, ROOT).path("total").stringValue()).isEqualTo("1");
    }

    /**
     * 等待授权锁时撤权或等待账号锁时删号，均须拒绝登记并清理已经写入的文件。
     *
     * @param deleteUser 为 true 时模拟删号提交，否则撤回上传权限
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void checksGrantsAfterStorage(boolean deleteUser) throws Exception {
        Session session = login(ADMIN);
        List<Path> before = storedFiles();
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> pending = transaction.execute(status -> {
                if (deleteUser) {
                    jdbc.update("DELETE FROM sys_user WHERE user_id=?", userId);
                } else {
                    jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:file:upload'");
                    jdbc.queryForList("SELECT permission_id FROM sys_permission WHERE permission_code='admin:access' FOR UPDATE");
                }
                Future<?> future = executor.submit(() ->
                        check(upload(session, "a.txt", new byte[]{65}, Map.of()), 403, "FORBIDDEN"));
                await().pollInSameThread().atMost(3, TimeUnit.SECONDS).until(() -> jdbc.queryForObject(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL", Integer.class) > 0);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(storedFiles()).containsExactlyInAnyOrderElementsOf(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file", Integer.class)).isZero();
    }

    /**
     * 检查当前测试目录下实际保留的文件，忽略空目录。
     *
     * @return 已落盘的文件路径
     */
    private List<Path> storedFiles() throws Exception {
        try (java.util.stream.Stream<Path> files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }

}
