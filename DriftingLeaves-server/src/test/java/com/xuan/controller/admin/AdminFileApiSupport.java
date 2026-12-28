package com.xuan.controller.admin;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.ArtworkFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本地和 OSS 文件库测试共用的内存表、终端登录及上传请求。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.sites.blog-base-url=https://blog.test", "app.sites.admin-base-url=https://admin.test",
        "app.registration-role-code=member", "app.database-zone=Asia/Shanghai", "spring.cache.type=redis",
        "spring.mail.host=localhost", "app.mail-from=no-reply@example.test",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=${TEST_REDIS_PORT}",
        "spring.data.redis.password=", "spring.data.redis.database=0",
        "spring.datasource.url=jdbc:h2:mem:files;MODE=MySQL", "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
        "alioss.endpoint=", "spring.datasource.druid.validation-query=SELECT 1"
})
abstract class AdminFileApiSupport {

    static final String ADMIN = "https://admin.test";
    static final String PHONE = "android";
    static final String BLOG = "https://blog.test";
    static final String COOKIE = "__Host-dl-admin-session=";
    static final String BLOG_COOKIE = "__Host-dl-blog-session=";
    static final String EXPECTED = "X-Expected-User-Id";
    static final String ROOT = "/admin/files";
    static final AtomicLong USERS = new AtomicLong(68000);
    static final String BOUNDARY = "FileTestBoundary";
    @TempDir static Path directory;

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired JsonMapper mapper;
    @MockitoBean JavaMailSender sender;
    final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    final long userId = USERS.incrementAndGet();

    /**
     * 文件只写入本次测试的临时目录。
     *
     * @param registry 测试环境的动态配置
     */
    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) {
        registry.add("app.storage.local-root", () -> directory.toString());
    }

    /**
     * 复用初始化脚本中的授权种子，文件和解析记录只建在内存库。
     *
     * @param jdbc 当前存储实现单独使用的测试库
     */
    @BeforeAll
    static void createTables(@Autowired JdbcTemplate jdbc) throws Exception {
        AdminRoleApiTest.createTables(jdbc);
        jdbc.execute("""
                CREATE TABLE blog_file(file_id BIGINT AUTO_INCREMENT PRIMARY KEY, uploader_id BIGINT NOT NULL,
                    original_name VARCHAR(255), storage_type VARCHAR, bucket VARCHAR, object_key VARCHAR UNIQUE,
                    mime_type VARCHAR, upload_usage VARCHAR, size_bytes BIGINT, create_time TIMESTAMP(3),
                    CONSTRAINT reject_insert CHECK(original_name <> 'reject.txt'));
                CREATE TABLE blog_audio_metadata(audio_file_id BIGINT PRIMARY KEY, title VARCHAR, artist VARCHAR,
                    album VARCHAR, duration_ms BIGINT, cover_file_id BIGINT, lyric_file_id BIGINT, lyric_type VARCHAR,
                    parse_status VARCHAR, parser_version VARCHAR, error_code VARCHAR, parsed_at TIMESTAMP(3));
                CREATE TABLE blog_visitor(visitor_id BIGINT, is_blocked INT, blocked_ip_address VARCHAR,
                    blocked_until TIMESTAMP);
                CREATE TABLE blog_music(music_id BIGINT AUTO_INCREMENT PRIMARY KEY,audio_file_id BIGINT,
                    title VARCHAR,artist VARCHAR,album VARCHAR,duration_seconds BIGINT,audio_url VARCHAR,cover_url VARCHAR,
                    lyric_url VARCHAR,lyric_type VARCHAR,override_fields VARCHAR,status INT,sort_order INT,
                    create_time TIMESTAMP(3),update_time TIMESTAMP(3));
                CREATE TABLE blog_article(author_id BIGINT);
                CREATE TABLE blog_comment(user_id BIGINT);
                CREATE TABLE blog_message(user_id BIGINT);
                """);
    }

    /**
     * 每个场景分别登录，默认允许查看全部文件并以本人身份上传。
     */
    @BeforeEach
    void prepare() {
        redis.delete(redis.keys("drifting-leaves:rate-limit:*AuthController*"));
        redis.delete(redis.keys("drifting-leaves:rate-limit:auth:*"));
        jdbc.execute("""
                DELETE FROM blog_music; DELETE FROM blog_audio_metadata; DELETE FROM blog_file;
                DELETE FROM sys_user_role; DELETE FROM sys_role_permission; DELETE FROM sys_role;
                UPDATE sys_permission SET status=1;
                INSERT INTO sys_role(role_id,role_code,role_name,data_scope) VALUES
                    (1,'library','文件库','ALL'),(2,'self','本人','SELF');
                INSERT INTO sys_role_permission SELECT 1,permission_id FROM sys_permission
                    WHERE permission_code IN ('admin:access','blog:file:query') OR permission_code LIKE 'sys:%';
                INSERT INTO sys_role_permission SELECT 2,permission_id FROM sys_permission
                    WHERE permission_code='blog:file:upload';
                """);
        jdbc.update("INSERT INTO sys_user(user_id,username,nickname,password_hash,status) VALUES(?,?,?,?,1)",
                userId, "user" + userId, "文件管理", new BCryptPasswordEncoder(4).encode("test1234"));
        jdbc.update("INSERT INTO sys_user_role VALUES(?,1),(?,2)", userId, userId);
    }

    /**
     * 关闭当前测试使用的 HTTP 客户端。
     */
    @AfterEach
    void close() {
        http.close();
    }

    /**
     * 使用登录时的账号 ID 构造上传请求。
     *
     * @param session 当前登录会话
     * @param name 原始文件名
     * @param bytes 文件内容
     * @param fields 用途和公开标记等表单参数
     * @return 已携带预期账号的上传请求
     */
    HttpRequest.Builder upload(AdminTestSession session, String name, byte[] bytes, Map<String, String> fields) {
        return multipart(authenticated(session, ROOT).header(EXPECTED, session.getAccountId()), name, bytes, fields);
    }

    /**
     * 使用真实 multipart 请求，覆盖容器解析和 MVC 绑定。
     *
     * @param request 已设置请求头的请求
     * @param name 原始文件名
     * @param bytes 文件内容
     * @param fields 附加表单参数
     * @return 带有文件和表单参数的请求
     */
    HttpRequest.Builder multipart(HttpRequest.Builder request, String name, byte[] bytes, Map<String, String> fields) {
        StringBuilder form = new StringBuilder();
        fields.forEach((key, value) -> form.append("--").append(BOUNDARY)
                .append("\r\nContent-Disposition: form-data; name=\"").append(key).append("\"\r\n\r\n")
                .append(value).append("\r\n"));
        form.append("--").append(BOUNDARY).append("\r\nContent-Disposition: form-data; name=\"file\"; filename=\"")
                .append(name).append("\"\r\nContent-Type: application/octet-stream\r\n\r\n");
        return request.header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(form.toString()),
                        HttpRequest.BodyPublishers.ofByteArray(bytes),
                        HttpRequest.BodyPublishers.ofString("\r\n--" + BOUNDARY + "--\r\n")));
    }

    /**
     * 从独立 Redis 读取图形码答案，通过登录接口取得当前终端凭据。
     *
     * @param client 站点来源或移动端标记
     * @return 登录响应中的账号 ID 和会话凭据
     */
    AdminTestSession login(String client) throws Exception {
        String header = PHONE.equals(client) ? "X-Client" : "Origin";
        String id = check(builder("/auth/captcha?type=image").header(header, client), 200, "OK")
                .at("/data/captchaId").asString();
        String answer = redis.opsForValue().get("drifting-leaves:captcha:" + id);
        String body = mapper.writeValueAsString(Map.of("username", "user" + userId, "password", "test1234"));
        HttpRequest.Builder login = builder("/auth/login").header(header, client).header("X-Captcha-Id", id)
                .header("X-Captcha-Code", answer.substring(answer.lastIndexOf(':') + 1))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response = http.send(login.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode data = mapper.readTree(response.body()).path("data");
        String accountId = data.at("/account/user/userId").stringValue();
        assertThat(accountId).isEqualTo(String.valueOf(userId));
        if (PHONE.equals(client)) {
            assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
            return new AdminTestSession(client, data.path("token").stringValue(), accountId);
        }
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        String prefix = ADMIN.equals(client) ? COOKIE : BLOG_COOKIE;
        assertThat(cookie).startsWith(prefix);
        assertThat(data.has("token")).isFalse();
        return new AdminTestSession(client, cookie.substring(prefix.length(), cookie.indexOf(';')), accountId);
    }

    /**
     * 将请求发往当前测试启动的本地服务。
     *
     * @param path 不含统一前缀的接口路径
     * @return 使用测试端口的请求
     */
    HttpRequest.Builder builder(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path.replace(" ", "%20")));
    }

    /**
     * 网页只带来源和 Cookie，手机只带登录签发的 Bearer。
     *
     * @param session 当前登录会话
     * @param path 不含统一前缀的接口路径
     * @return 携带当前终端凭据的请求
     */
    HttpRequest.Builder authenticated(AdminTestSession session, String path) {
        HttpRequest.Builder request = builder(path);
        if (PHONE.equals(session.getClient())) {
            request.header("Authorization", "Bearer " + session.getToken());
        } else {
            String prefix = ADMIN.equals(session.getClient()) ? COOKIE : BLOG_COOKIE;
            request.header("Origin", session.getClient()).header("Cookie", prefix + session.getToken());
        }
        return request;
    }

    /**
     * 在静音样本的临时副本中写入测试标签，不使用外部音乐或图片。
     *
     * @param lyrics 内嵌测试文本
     * @return 带标签的 MP3
     */
    byte[] taggedAudio(String lyrics) throws Exception {
        Path path = Files.createTempFile(directory, "sample-", ".mp3");
        Path cover = Files.createTempFile(directory, "image-", ".png");
        try {
            ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", cover.toFile());
            Files.write(path, new ClassPathResource("media/silence.mp3").getContentAsByteArray());
            AudioFile audio = AudioFileIO.read(path.toFile());
            Tag tag = audio.getTagOrCreateAndSetDefault();
            tag.setField(FieldKey.TITLE, "静音测试");
            tag.setField(FieldKey.ARTIST, "测试作者");
            tag.setField(FieldKey.ALBUM, "测试专辑");
            tag.setField(FieldKey.LYRICS, lyrics);
            tag.setField(ArtworkFactory.createArtworkFromFile(cover.toFile()));
            audio.commit();
            return Files.readAllBytes(path);
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(cover);
        }
    }

    /**
     * 按当前终端的预期账号发起重解析。
     *
     * @param session 当前会话
     * @param id 原音频 ID
     * @return 重新解析请求
     */
    HttpRequest.Builder reparse(AdminTestSession session, String id) {
        return authenticated(session, ROOT + "/" + id + "/reparse").header(EXPECTED, session.getAccountId())
                .POST(HttpRequest.BodyPublishers.noBody());
    }

    /**
     * 给本次测试账号授予文件删除权限。
     *
     * @param roleId 1 表示全部范围，2 表示本人范围
     */
    void grantDelete(int roleId) {
        jdbc.update("""
                INSERT INTO sys_role_permission SELECT ?,permission_id FROM sys_permission
                WHERE permission_code='blog:file:delete'
                """, roleId);
    }

    /**
     * 上传一个可独立清理的文本附件。
     *
     * @param session 上传会话
     * @return 文件 ID 字符串
     */
    String uploadText(AdminTestSession session) throws Exception {
        return check(upload(session, "test.txt", new byte[]{65}, Map.of()), 201, "OK").at("/data/fileId").stringValue();
    }

    /**
     * 组装按原顺序删除的请求。
     *
     * @param session 当前会话
     * @param ids 文件 ID 列表
     * @return 带预期账号的请求
     */
    HttpRequest.Builder deleteFiles(AdminTestSession session, String... ids) {
        return authenticated(session, ROOT + "?ids=" + String.join(",", ids)).header(EXPECTED, session.getAccountId()).DELETE();
    }

    /**
     * 读取二进制响应，避免用字符串解码图片或音频。
     *
     * @param request 文件请求
     * @param status 预期 HTTP 状态
     * @return 原始响应头和字节
     */
    HttpResponse<byte[]> readFile(HttpRequest.Builder request, int status) throws Exception {
        HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).as("%s", response.uri()).isEqualTo(status);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        return response;
    }

    /**
     * 查询文件列表或详情，确认请求成功。
     *
     * @param session 当前登录会话
     * @param path 查询路径和参数
     * @return 响应中的业务数据
     */
    JsonNode get(AdminTestSession session, String path) throws Exception {
        return check(authenticated(session, path), 200, "OK").path("data");
    }

    /**
     * 仅核对响应结构和状态，允许不同的业务错误码。
     *
     * @param request 待发送请求
     * @param status 预期 HTTP 状态
     */
    void check(HttpRequest.Builder request, int status) throws Exception {
        check(request, status, null);
    }

    /**
     * 验证 HTTP 状态、统一响应结构和业务码。
     *
     * @param request 待发送请求
     * @param status 预期 HTTP 状态
     * @param code 预期业务码，为空时仅检查响应结构和状态
     * @return 完整响应体
     */
    JsonNode check(HttpRequest.Builder request, int status, String code) throws Exception {
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", response.request().method(), response.uri()).isEqualTo(status);
        JsonNode result = mapper.readTree(response.body());
        if (code != null) {
            assertThat(result.path("code").asString()).isEqualTo(code);
        }
        assertThat(result.path("errors").isArray()).isTrue();
        if (status == 200 || status == 201) {
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(response.headers().firstValue("Location")).isEmpty();
            assertThat(result.path("errors").isEmpty()).isTrue();
        } else {
            assertThat(result.path("data").isNull()).isTrue();
        }
        return result;
    }
}
