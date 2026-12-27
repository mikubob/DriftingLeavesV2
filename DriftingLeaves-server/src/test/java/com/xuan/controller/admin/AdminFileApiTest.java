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
import java.net.http.HttpResponse;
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
        // 删除已用作头像的文件，只移除文件本身，账号资料保留原地址。
        grantDelete(1);
        assertThat(check(deleteFiles(session, id), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT avatar FROM sys_user WHERE user_id=?", String.class, userId))
                .isEqualTo(url);
        assertThat(directory.resolve("public/images/" + name)).doesNotExist();
        check(builder("/blog/display-images/" + id), 404);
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
        assertThat(jdbc.queryForObject("SELECT avatar FROM sys_user WHERE user_id=?", String.class, userId)).isNull();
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
        assertThat(get(session, ROOT + "/" + id).at("/metadata/parseStatus").stringValue()).isEqualTo("EMPTY");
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
     * 直接跟随上传返回的预览路径，按两端凭据验证完整内容及单段边界。
     *
     * @param client 管理终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void readsOriginalRanges(String client) throws Exception {
        Session session = login(client);
        byte[] bytes = "abcdef".getBytes(StandardCharsets.UTF_8);
        JsonNode file = check(upload(session, "test.txt", bytes, Map.of()), 201, "OK").path("data");
        String path = file.path("previewUrl").stringValue().substring(4);
        HttpResponse<byte[]> full = readFile(authenticated(session, path), 200);
        assertThat(full.body()).containsExactly(bytes);
        assertThat(full.headers().firstValue("Content-Length")).contains("6");
        assertThat(full.headers().firstValue("Accept-Ranges")).contains("bytes");
        assertThat(full.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(full.headers().firstValue("Content-Disposition")).contains("inline");
        for (String range : List.of("bytes=2-5", "bytes=2-", "bytes=-4", "bytes=2-999")) {
            HttpResponse<byte[]> part = readFile(authenticated(session, path).header("Range", range), 206);
            assertThat(part.body()).containsExactly("cdef".getBytes(StandardCharsets.UTF_8));
            assertThat(part.headers().firstValue("Content-Range")).contains("bytes 2-5/6");
        }
        for (String range : List.of("bytes=6-", "bytes=-0", "bytes=2-1", "bytes=0-1,3-4", "bytes=1-2,", "other")) {
            HttpResponse<byte[]> invalid = readFile(authenticated(session, path).header("Range", range), 416);
            assertThat(invalid.body()).isEmpty();
            assertThat(invalid.headers().firstValue("Content-Range")).contains("bytes */6");
        }
    }

    /**
     * 公开图允许匿名 GET、跨域 HEAD 和单段，改为非图片后即使区间越界也返回 404。
     */
    @Test
    void checksDisplayImageBeforeRange() throws Exception {
        Session session = login(ADMIN);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", image);
        JsonNode file = check(upload(session, "a.png", image.toByteArray(), Map.of("publicImage", "1")),
                201, "OK").path("data");
        String path = file.path("url").stringValue().substring((BLOG + "/api").length());
        assertThat(readFile(builder(path), 200).body()).isEqualTo(image.toByteArray());
        HttpResponse<byte[]> head = readFile(builder(path).header("Origin", BLOG).HEAD(), 200);
        assertThat(head.body()).isEmpty();
        assertThat(head.headers().firstValue("Content-Length")).contains(String.valueOf(image.size()));
        assertThat(head.headers().firstValue("Content-Type")).contains("image/png");
        assertThat(readFile(builder(path).header("Range", "bytes=0-0"), 206).body()).containsExactly(137);
        jdbc.update("UPDATE blog_file SET mime_type='audio/ogg'");
        assertThat(readFile(builder(path).header("Range", "bytes=999-"), 404)
                .headers().firstValue("Content-Range")).isEmpty();
        assertThat(readFile(builder(path).HEAD(), 404).body()).isEmpty();
    }

    /**
     * 私有图片不能通过公开地址读取，后台缺少入口、权限或归属时也不泄露大小。
     */
    @Test
    void hidesPrivateContentAndSize() throws Exception {
        Session session = login(PHONE);
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 4, BufferedImage.TYPE_INT_RGB), "png", image);
        String id = check(upload(session, "b.png", image.toByteArray(), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        String path = ROOT + "/" + id + "/content";
        check(builder("/blog/display-images/" + id).header("Range", "bytes=999-"), 404);
        check(builder(path), 401);
        jdbc.update("UPDATE blog_file SET uploader_id=0");
        readFile(authenticated(session, path), 200);
        jdbc.update("UPDATE sys_role SET data_scope='SELF'");
        assertThat(readFile(authenticated(session, path).header("Range", "bytes=999-"), 404)
                .headers().firstValue("Content-Range")).isEmpty();
        for (String permission : List.of("blog:file:query", "admin:access")) {
            jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code=?", permission);
            check(authenticated(session, path).header("Range", "bytes=999-"), 403);
            jdbc.update("UPDATE sys_permission SET status=1 WHERE permission_code=?", permission);
        }
    }

    /**
     * 展示图遵守公开站点的封禁规则，跨域预检仅放行指定来源和分段头。
     */
    @Test
    void checksImageAccessAndCors() throws Exception {
        String path = "/blog/display-images/7";
        HttpResponse<byte[]> preflight = http.send(builder(path).header("Origin", BLOG)
                .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "Range")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(preflight.statusCode()).isEqualTo(200);
        assertThat(preflight.headers().firstValue("Access-Control-Allow-Headers")).contains("Range");
        check(builder(path).header("Origin", "https://unknown.test"), 403);
        jdbc.update("INSERT INTO blog_visitor(visitor_id, is_blocked, blocked_ip_address) VALUES(1,1,'127.0.0.1')");
        try {
            check(builder(path), 403);
            assertThat(readFile(builder(path).HEAD(), 403).body()).isEmpty();
        } finally {
            jdbc.update("DELETE FROM blog_visitor");
        }
    }

    /**
     * 存储文件缺失时返回可重试错误，不泄露本地路径。
     */
    @Test
    void hidesMissingLocalPath() throws Exception {
        Session session = login(ADMIN);
        JsonNode file = check(upload(session, "a.txt", new byte[]{65}, Map.of()), 201, "OK").path("data");
        Files.delete(directory.resolve("private/lyrics/" + file.path("storedName").stringValue()));
        JsonNode error = check(authenticated(session, file.path("previewUrl").stringValue().substring(4)),
                503, "SERVICE_UNAVAILABLE");
        assertThat(error.toString()).doesNotContain("private", file.path("storedName").stringValue());
    }

    /**
     * 逐个上传静音样本，无有效标签保留时长，Opus 即使用 ogg 扩展名也标记为不支持。
     *
     * @param extension 音频样本扩展名
     */
    @ParameterizedTest
    @ValueSource(strings = {"mp3", "flac", "wav", "ogg", "m4a", "aac", "opus", "ogg-opus"})
    void recordsSilentAudio(String extension) throws Exception {
        Session session = login(PHONE);
        boolean oggOpus = "ogg-opus".equals(extension);
        String name = "silence." + (oggOpus ? "ogg" : extension);
        byte[] sample = new ClassPathResource("media/" + (oggOpus ? "silence.opus" : name)).getContentAsByteArray();
        String id = check(upload(session, name, sample, Map.of()), 201, "OK").at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        if (oggOpus || "opus".equals(extension) || "aac".equals(extension)) {
            assertThat(metadata.path("parseStatus").stringValue()).isEqualTo("UNSUPPORTED");
        } else {
            assertThat(metadata.path("parseStatus").stringValue()).as("%s %s", name, metadata).isEqualTo("EMPTY");
            assertThat(metadata.path("durationMs").asLong()).isPositive();
            assertThat(metadata.path("durationSeconds").asLong()).isEqualTo(metadata.path("durationMs").asLong() / 1000);
        }
    }

    /**
     * 150 毫秒单声道静音用 Ogg 封装 FLAC，标签在第二页，采样数由最后一页给出。
     */
    @Test
    void extractsOggFlacTags() throws Exception {
        Session session = login(ADMIN);
        byte[] sample = new ClassPathResource("media/silence-flac.ogg").getContentAsByteArray();
        String id = check(upload(session, "test.ogg", sample, Map.of()), 201, "OK").at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        assertThat(metadata.path("parseStatus").stringValue()).as("%s", metadata).isEqualTo("READY");
        assertThat(metadata.path("title").stringValue()).isEqualTo("Silence");
        assertThat(metadata.path("artist").stringValue()).isEqualTo("Test");
        assertThat(metadata.path("album").stringValue()).isEqualTo("Sample");
        assertThat(metadata.path("durationMs").asLong()).isEqualTo(150);
        assertThat(readFile(authenticated(session, ROOT + "/" + id + "/content"), 200).body()).isEqualTo(sample);
    }

    /**
     * 两端重解析只更新默认值，保留旧附件和已保存曲目的手填标题。
     *
     * @param client 管理终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void replacesAudioDefaults(String client) throws Exception {
        Session session = login(client);
        byte[] audio = taggedAudio("[00:00.01]测试行");
        String id = check(upload(session, "a.mp3", audio, Map.of()), 201, "OK").at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        assertThat(metadata.path("parseStatus").stringValue()).as("%s", metadata).isEqualTo("READY");
        assertThat(metadata.path("title").stringValue()).isEqualTo("静音测试");
        assertThat(metadata.path("artist").stringValue()).isEqualTo("测试作者");
        assertThat(metadata.path("album").stringValue()).isEqualTo("测试专辑");
        assertThat(metadata.path("lyricType").stringValue()).isEqualTo("lrc");
        String cover = metadata.path("coverFileId").stringValue();
        String lyric = metadata.path("lyricFileId").stringValue();
        check(builder("/blog/display-images/" + cover), 404);
        assertThat(get(session, ROOT + "/" + cover).path("usage").stringValue()).isEqualTo("MUSIC_COVER");
        assertThat(readFile(authenticated(session, ROOT + "/" + lyric + "/content"), 200).body())
                .isEqualTo("[00:00.01]测试行".getBytes(StandardCharsets.UTF_8));
        jdbc.update("INSERT INTO blog_music VALUES(1,?,'手填','[\"TITLE\"]',0)", id);
        jdbc.update("UPDATE blog_audio_metadata SET title='旧值'");
        JsonNode result = check(reparse(session, id), 200, "OK").path("data");
        assertThat(result).isEqualTo(get(session, ROOT + "/" + id).path("metadata"));
        assertThat(result.path("title").stringValue()).isEqualTo("静音测试");
        assertThat(result.path("coverFileId").stringValue()).isNotEqualTo(cover);
        assertThat(result.path("lyricFileId").stringValue()).isNotEqualTo(lyric);
        readFile(authenticated(session, ROOT + "/" + cover + "/content"), 200);
        readFile(authenticated(session, ROOT + "/" + lyric + "/content"), 200);
        assertThat(jdbc.queryForObject("SELECT title FROM blog_music WHERE override_fields='[\"TITLE\"]'",
                String.class)).isEqualTo("手填");
        assertThat(readFile(authenticated(session, ROOT + "/" + id + "/content"), 200).body()).isEqualTo(audio);
        await().atMost(4, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT operation_data FROM sys_operation_log WHERE user_id=? AND operation_type='update'
                    AND permission_code='blog:file:upload' AND target_id=?
                """, String.class, userId, id)).doesNotContain("测试行", "静音测试", session.token()));
    }

    /**
     * 单个坏标签不丢掉其他字段，写入重解析结果失败时保留旧结果并回收新对象。
     */
    @Test
    void rollsBackDerivedFiles() throws Exception {
        Session session = login(ADMIN);
        String id = check(upload(session, "a.mp3", taggedAudio("[{bad}]"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        JsonNode before = get(session, ROOT + "/" + id).path("metadata");
        assertThat(before.path("parseStatus").stringValue()).isEqualTo("PARTIAL");
        assertThat(before.path("lyricFileId").isNull()).isTrue();
        assertThat(before.path("coverFileId").isString()).isTrue();
        List<Path> files = storedFiles();
        jdbc.execute("ALTER TABLE blog_audio_metadata ADD CONSTRAINT reject_parse CHECK(cover_file_id IS NULL) NOCHECK");
        try {
            check(reparse(session, id), 400);
        } finally {
            jdbc.execute("ALTER TABLE blog_audio_metadata DROP CONSTRAINT reject_parse");
        }
        assertThat(storedFiles()).containsExactlyInAnyOrderElementsOf(files);
        assertThat(get(session, ROOT + "/" + id).path("metadata")).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT file_id FROM blog_file", Long.class))
                .containsExactlyInAnyOrder(Long.valueOf(id), before.path("coverFileId").asLong());
    }

    /**
     * 写请求校验预期账号，查询和上传范围取交集。撤销任一权限都拒绝解析。
     */
    @Test
    void checksReparseScope() throws Exception {
        Session session = login(PHONE);
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        String path = ROOT + "/" + id + "/reparse";
        check(authenticated(session, path).POST(HttpRequest.BodyPublishers.noBody()), 400);
        check(reparse(session, id).setHeader(EXPECTED, "1"), 409, "SESSION_ACCOUNT_CHANGED");
        jdbc.update("UPDATE blog_file SET uploader_id=1 WHERE file_id=?", id);
        check(reparse(session, id), 404);
        jdbc.update("UPDATE sys_role SET data_scope='ALL'");
        check(reparse(session, id), 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_file WHERE uploader_id=1", Integer.class)).isEqualTo(3);
        jdbc.update("UPDATE sys_role_permission SET role_id=2 WHERE permission_id IN "
                + "(SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:query')");
        jdbc.update("UPDATE sys_role_permission SET role_id=1 WHERE permission_id IN "
                + "(SELECT permission_id FROM sys_permission WHERE permission_code='blog:file:upload')");
        jdbc.update("UPDATE sys_role SET data_scope='SELF' WHERE role_id=2");
        check(reparse(session, id), 404);
        for (String code : List.of("blog:file:query", "blog:file:upload")) {
            jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code=?", code);
            check(reparse(session, id), 403);
            jdbc.update("UPDATE sys_permission SET status=1 WHERE permission_code=?", code);
        }
    }

    /**
     * 单帧静音通过上传的帧校验，标签库无法识别时保留原文件和安全的失败分类。
     */
    @Test
    void keepsAudioWhenParserFails() throws Exception {
        Session session = login(ADMIN);
        byte[] frame = new byte[417];
        frame[0] = (byte) 0xff;
        frame[1] = (byte) 0xfb;
        frame[2] = (byte) 0x90;
        String id = check(upload(session, "a.mp3", frame, Map.of()), 201, "OK").at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        assertThat(metadata.path("parseStatus").stringValue()).isEqualTo("FAILED");
        assertThat(metadata.path("errorCode").stringValue()).isEqualTo("TAG_READ_FAILED");
        assertThat(readFile(authenticated(session, ROOT + "/" + id + "/content"), 200).body()).isEqualTo(frame);
    }

    /**
     * 新附件写好后若撤回查询权限，重解析必须放弃写入并只清理新对象。
     */
    @Test
    void rechecksReparseGrantsAfterWaiting() throws Exception {
        Session session = login(ADMIN);
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        List<Path> files = storedFiles();
        String query = "SELECT * FROM blog_audio_metadata WHERE audio_file_id=?";
        Map<String, Object> before = jdbc.queryForMap(query, id);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> pending = transaction.execute(status -> {
                jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:file:query'");
                jdbc.queryForList("SELECT permission_id FROM sys_permission WHERE permission_code='admin:access' FOR UPDATE");
                Future<?> future = executor.submit(() -> check(reparse(session, id), 403, "FORBIDDEN"));
                await().pollInSameThread().atMost(5, TimeUnit.SECONDS).until(() -> jdbc.queryForObject(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL", Integer.class) > 0);
                return future;
            });
            pending.get(5, TimeUnit.SECONDS);
        }
        assertThat(storedFiles()).containsExactlyInAnyOrderElementsOf(files);
        check(authenticated(session, ROOT + "/" + id), 403, "FORBIDDEN");
        assertThat(jdbc.queryForMap(query, id)).isEqualTo(before);
    }

    /**
     * 两端按请求顺序得到结果，已删除和不存在的文件不影响后续项，审计标明部分失败。
     *
     * @param client 管理终端
     */
    @ParameterizedTest
    @ValueSource(strings = {ADMIN, PHONE})
    void deletesIndependently(String client) throws Exception {
        grantDelete(2);
        Session session = login(client);
        String first = uploadText(session);
        String second = uploadText(session);
        String last = uploadText(session);
        assertThat(check(deleteFiles(session, second), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        JsonNode items = check(deleteFiles(session, last, second, "999999", first), 200, "OK").at("/data/results");
        assertThat(items).isEqualTo(mapper.readTree("""
                [{"id":"%s","httpStatus":200,"code":"OK","msg":"已删除"},
                 {"id":"%s","httpStatus":404,"code":"NOT_FOUND","msg":"文件不存在"},
                 {"id":"999999","httpStatus":404,"code":"NOT_FOUND","msg":"文件不存在"},
                 {"id":"%s","httpStatus":200,"code":"OK","msg":"已删除"}]
                """.formatted(last, second, first)));
        check(authenticated(session, ROOT + "/" + first), 404);
        check(authenticated(session, ROOT + "/" + second), 404);
        assertThat(get(session, ROOT).path("total").asLong()).isZero();
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> {
            String data = jdbc.queryForObject("""
                    SELECT operation_data FROM sys_operation_log WHERE user_id=? AND permission_code='blog:file:delete'
                        AND operation_type='batch-delete' AND result=0 AND error_message='HTTP_404'
                    """, String.class, userId);
            assertThat(data).contains("[200,404,404,200]").doesNotContain("test.txt", session.token(), "private/");
        });
    }

    /**
     * 缺权限、换号、重复和越界的 ID、混入他人上传项均在执行前拒绝整批。
     */
    @Test
    void rejectsInvalidBatchBeforeDeleting() throws Exception {
        Session session = login(ADMIN);
        String first = uploadText(session);
        String other = uploadText(session);
        check(deleteFiles(session, first), 403);
        grantDelete(2);
        check(builder(ROOT + "?ids=" + first).DELETE(), 401);
        check(authenticated(session, ROOT + "?ids=" + first).DELETE(), 400);
        check(deleteFiles(session, first).setHeader(EXPECTED, "1"), 409);
        for (String bad : List.of("0", "", first, "-1", "9223372036854775808", "x")) {
            check(deleteFiles(session, first, bad), 400);
        }
        String[] tooMany = java.util.stream.IntStream.rangeClosed(1, 101).mapToObj(String::valueOf).toArray(String[]::new);
        check(deleteFiles(session, tooMany), 400);
        jdbc.update("UPDATE blog_file SET uploader_id=1 WHERE file_id=?", other);
        check(deleteFiles(session, first, other), 403);
        assertThat(get(session, ROOT).path("total").asLong()).isEqualTo(2);
        jdbc.update("UPDATE sys_role SET data_scope='ALL'");
        jdbc.update("UPDATE sys_permission SET status=0 WHERE permission_code='blog:file:query'");
        assertThat(check(deleteFiles(session, other), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
    }

    /**
     * 封面和歌词可以独立删除，音频详情不再提供失效附件，重新解析后可以再次提取。
     */
    @Test
    void hidesDeletedAudioAttachments() throws Exception {
        Session session = login(PHONE);
        grantDelete(1);
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        String cover = metadata.path("coverFileId").stringValue();
        String lyric = metadata.path("lyricFileId").stringValue();
        JsonNode items = check(deleteFiles(session, cover, lyric), 200, "OK").at("/data/results");
        assertThat(items.size()).isEqualTo(2);
        for (JsonNode item : items) {
            assertThat(item.path("httpStatus").asInt()).isEqualTo(200);
        }
        JsonNode current = get(session, ROOT + "/" + id).path("metadata");
        for (String field : List.of("coverFileId", "coverUrl", "lyricFileId", "lyricUrl", "lyricType")) {
            assertThat(current.path(field).isNull()).as(field).isTrue();
        }
        JsonNode parsed = check(reparse(session, id), 200, "OK").path("data");
        assertThat(parsed.path("coverFileId").stringValue()).isNotNull().isNotEqualTo(cover);
        assertThat(parsed.path("lyricFileId").stringValue()).isNotNull().isNotEqualTo(lyric);
    }

    /**
     * 删除隐藏曲目使用的原音频时只删除解析记录，保留曲目、封面和歌词。
     */
    @Test
    void deletesAudioWithoutChangingMusicOrAttachments() throws Exception {
        grantDelete(1);
        Session session = login(ADMIN);
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        JsonNode metadata = get(session, ROOT + "/" + id).path("metadata");
        String cover = metadata.path("coverFileId").stringValue();
        String lyric = metadata.path("lyricFileId").stringValue();
        jdbc.update("INSERT INTO blog_music VALUES(1,?,'隐藏','[]',0)", id);
        assertThat(check(deleteFiles(session, id), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_audio_metadata", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT audio_file_id FROM blog_music", Long.class)).isEqualTo(Long.valueOf(id));
        readFile(authenticated(session, ROOT + "/" + cover + "/content"), 200);
        readFile(authenticated(session, ROOT + "/" + lyric + "/content"), 200);
    }

    /**
     * 本地路径暂时不可删除时保留记录，排除故障后可以按原 ID 重试。
     */
    @Test
    void retriesLocalDeletionAfterStorageFailure() throws Exception {
        grantDelete(1);
        Session session = login(ADMIN);
        String id = uploadText(session);
        JsonNode before = get(session, ROOT + "/" + id);
        Path path = directory.resolve("private/lyrics/" + before.path("storedName").stringValue());
        Path backup = Files.move(path, path.resolveSibling(path.getFileName() + ".bak"));
        Files.createDirectory(path);
        Path child = Files.createFile(path.resolve("keep.txt"));
        JsonNode item = check(deleteFiles(session, id), 200, "OK").at("/data/results/0");
        assertThat(item.path("httpStatus").asInt()).isEqualTo(503);
        assertThat(item.toString()).doesNotContain("private/", "keep.txt");
        assertThat(get(session, ROOT + "/" + id)).isEqualTo(before);
        Files.delete(child);
        Files.delete(path);
        Files.move(backup, path);
        assertThat(check(deleteFiles(session, id), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        assertThat(path).doesNotExist();
    }

    /**
     * 解析记录删除失败时回滚数据库，已删的实际文件无需恢复，按原 ID 重试即可。
     */
    @Test
    void rollsBackOneDeletion() throws Exception {
        grantDelete(1);
        Session session = login(PHONE);
        String id = check(upload(session, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        String next = uploadText(session);
        JsonNode before = get(session, ROOT + "/" + id);
        jdbc.execute("CREATE TABLE held_file(id BIGINT REFERENCES blog_audio_metadata(audio_file_id))");
        try {
            jdbc.update("INSERT INTO held_file VALUES(?)", id);
            JsonNode items = check(deleteFiles(session, id, next), 200, "OK").at("/data/results");
            assertThat(items.get(0).path("httpStatus").asInt()).isEqualTo(500);
            assertThat(items.get(1).path("httpStatus").asInt()).isEqualTo(200);
        } finally {
            jdbc.execute("DROP TABLE held_file");
        }
        assertThat(get(session, ROOT + "/" + id)).isEqualTo(before);
        assertThat(directory.resolve("private/audio/" + before.path("storedName").stringValue())).doesNotExist();
        check(authenticated(session, ROOT + "/" + id + "/content"), 503, "SERVICE_UNAVAILABLE");
        assertThat(check(deleteFiles(session, id), 200, "OK").at("/data/results/0/httpStatus").asInt()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_audio_metadata", Integer.class)).isZero();
        check(authenticated(session, ROOT + "/" + id), 404);
    }

    /**
     * 两端同时解析同一音频，最终的封面、歌词必须来自同一轮解析。
     */
    @Test
    void serializesAudioReplacement() throws Exception {
        Session admin = login(ADMIN);
        Session phone = login(PHONE);
        String id = check(upload(admin, "a.mp3", taggedAudio("测试"), Map.of()), 201, "OK")
                .at("/data/fileId").stringValue();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<JsonNode>> pending = transaction.execute(status -> {
                jdbc.queryForList("SELECT file_id FROM blog_file WHERE file_id=? FOR UPDATE", id);
                List<Future<JsonNode>> requests = List.of(
                        executor.submit(() -> check(reparse(admin, id), 200, "OK").path("data")),
                        executor.submit(() -> check(reparse(phone, id), 200, "OK").path("data")));
                await().pollInSameThread().atMost(5, TimeUnit.SECONDS).until(() -> jdbc.queryForObject(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL", Integer.class) >= 2);
                return requests;
            });
            JsonNode first = pending.getFirst().get(5, TimeUnit.SECONDS);
            JsonNode second = pending.getLast().get(5, TimeUnit.SECONDS);
            JsonNode current = get(admin, ROOT + "/" + id).path("metadata");
            assertThat(first).isNotEqualTo(second);
            assertThat(current).isIn(first, second);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM blog_audio_metadata", Integer.class)).isEqualTo(1);
        }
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
