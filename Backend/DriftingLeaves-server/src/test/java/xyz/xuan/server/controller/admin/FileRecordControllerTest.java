package xyz.xuan.server.controller.admin;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.ObjectMetadata;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import xyz.xuan.pojo.entity.FileRecord;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.server.AuthorizationTestSupport;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.service.UserService;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 两端头像上传和后台文件管理测试
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
// 每个用例独享一个 H2 内存库，请求结束后可跨事务核对数据
@Sql(scripts = {"/authorization.sql", "/file-record.sql"}, statements = "SET DB_CLOSE_DELAY -1")
@Sql(statements = "SET DB_CLOSE_DELAY 0", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class FileRecordControllerTest extends AuthorizationTestSupport {

    private static final String FILES = "/admin/files";
    private static final String IMAGES = "/admin/users/images";
    private static final String AVATAR = "/me/avatar";
    private static final String BUCKET = "test-bucket";

    private final MockMvc mockMvc;
    private final FileRecordService fileRecordService;
    private final UserService userService;
    private final OperationLogService operationLogService;
    private final PlatformTransactionManager transactionManager;

    private String admin;
    private String reader;
    private MockMultipartFile image;

    /**
     * 准备独立会话、真实 PNG 和模拟签名地址
     *
     * @throws Exception 登录或创建图片失败
     */
    @BeforeEach
    void prepareUpload() throws Exception {
        admin = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "admin");
        reader = loginAndGetAuthorizationHeader(mockMvc, "/auth/login", "reader");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", output);
        image = new MockMultipartFile("file", "C:\\fakepath\\头像.PNG", "text/plain", output.toByteArray());
        when(ossClient.generatePresignedUrl(any(GeneratePresignedUrlRequest.class))).thenAnswer(invocation -> {
            GeneratePresignedUrlRequest request = invocation.getArgument(0);
            return URI.create("https://img.example.com/" + request.getKey()).toURL();
        });
    }

    /**
     * 验证后台只拥有新增权限时可上传，不改写账号
     *
     * @throws Exception 请求失败
     */
    @Test
    void uploadAdminAvatar() throws Exception {
        mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", admin).param("userId", "9"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.key").isNotEmpty())
                .andExpect(jsonPath("$.data.url").isNotEmpty());
        FileRecord uploaded = fileRecordService.lambdaQuery()
                .eq(FileRecord::getOriginalName, "头像.PNG")
                .one();
        assertThat(uploaded.getStoredName()).matches("[0-9a-f]{32}\\.png");
        assertThat(uploaded.getObjectKey()).isEqualTo("avatar/" + uploaded.getStoredName());
        assertThat(uploaded.getMimeType()).isEqualTo("image/png");
        assertThat(uploaded.getSizeBytes()).isEqualTo(image.getSize());
        assertThat(uploaded.getUploaderId()).isEqualTo(7L);
        assertThat(uploaded.getBusinessId()).isNull();
        assertThat(uploaded.getPurpose()).isEqualTo("USER_AVATAR");
        User account = userService.getById(9L);
        assertThat(account.getAvatar()).isEqualTo("avatar/a.png");
        ArgumentCaptor<ObjectMetadata> metadata = ArgumentCaptor.forClass(ObjectMetadata.class);
        verify(ossClient).putObject(eq(BUCKET), eq(uploaded.getObjectKey()), any(InputStream.class), metadata.capture());
        assertThat(metadata.getValue().getContentType()).isEqualTo("image/png");
        assertThat(metadata.getValue().getCacheControl()).isEqualTo("no-store");
        List<OperationLog> logs = operationLogService.list();
        assertThat(logs).extracting(OperationLog::getAction).containsExactly("上传");
    }

    /**
     * 验证编辑权限可以独立上传，文件管理的三项权限分别校验
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "INSERT INTO role_permission (role_id, permission_id) VALUES (2, 12), (2, 13)")
    void separateFilePermissions() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", author)).andExpect(status().isOk());
        mockMvc.perform(get(FILES).header("Authorization", author)).andExpect(status().isOk());
        mockMvc.perform(get(FILES + "/801/preview").header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(delete(FILES).header("Authorization", author)
                        .contentType("application/json").content("{\"ids\":[801]}"))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证博客头像归属取自会话，删除后原字段保留且不再签名
     *
     * @throws Exception 请求失败
     */
    @Test
    void changeAndDeleteOwnAvatar() throws Exception {
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader).param("userId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatar").isNotEmpty())
                .andExpect(jsonPath("$.data.key").doesNotExist());
        User account = userService.getById(9L);
        String key = account.getAvatar();
        assertThat(key).startsWith("avatar/").isNotEqualTo("avatar/a.png");
        FileRecord uploaded = fileRecordService.lambdaQuery()
                .eq(FileRecord::getObjectKey, key)
                .one();
        assertThat(uploaded.getBusinessId()).isEqualTo(9L);
        assertThat(uploaded.getUploaderId()).isEqualTo(9L);
        long count = fileRecordService.count();
        assertThat(count).isEqualTo(4);
        mockMvc.perform(get("/me").header("Authorization", reader))
                .andExpect(jsonPath("$.data.avatar").value("https://img.example.com/" + key));
        deleteFiles("[" + uploaded.getId() + "]").andExpect(status().isOk());
        verify(ossClient).deleteObject(BUCKET, key);
        User afterDelete = userService.getById(9L);
        assertThat(afterDelete.getAvatar()).isEqualTo(key);
        mockMvc.perform(get("/me").header("Authorization", reader)).andExpect(jsonPath("$.data.avatar").isEmpty());
        List<OperationLog> logs = operationLogService.list();
        assertThat(logs).extracting(OperationLog::getAction).containsExactly("删除");
    }

    /**
     * 验证会话隔离、上传权限和头像文件校验
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectInvalidUploads() throws Exception {
        String author = loginAndGetAuthorizationHeader(mockMvc, "/admin/auth/login", "author");
        mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", author)).andExpect(status().isForbidden());
        mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", reader)).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", admin)).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(AVATAR).header("Authorization", reader)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart(AVATAR).file("file", new byte[0]).header("Authorization", reader))
                .andExpect(status().isBadRequest());
        MockMultipartFile fake = new MockMultipartFile("file", "fake.jpg", "image/jpeg", image.getBytes());
        mockMvc.perform(multipart(IMAGES).file(fake).header("Authorization", admin)).andExpect(status().isBadRequest());
        verifyNoInteractions(ossClient);
    }

    /**
     * 验证只处理 file 字段中的第一张图片
     *
     * @throws Exception 请求失败
     */
    @Test
    void uploadFirstFileOnly() throws Exception {
        mockMvc.perform(multipart(AVATAR).file(image).file("file", new byte[0]).file("other", new byte[0])
                        .header("Authorization", reader))
                .andExpect(status().isOk());
        verify(ossClient).putObject(eq(BUCKET), anyString(), any(InputStream.class), any(ObjectMetadata.class));
        long count = fileRecordService.count();
        assertThat(count).isEqualTo(4);
    }

    /**
     * 验证同一 IP 的两端头像上传分别计数，超限请求不上传文件
     *
     * @throws Exception 请求失败
     */
    @Test
    void limitAvatarUploadsByEndpoint() throws Exception {
        Map<String, Long> countByKey = new HashMap<>();
        when(stringRedisTemplate.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq("60")))
                .thenAnswer(invocation -> {
                    List<String> keys = invocation.getArgument(1);
                    return countByKey.merge(keys.getFirst(), 1L, Long::sum);
                });

        for (int count = 0; count < 3; count++) {
            mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));

        for (int count = 0; count < 5; count++) {
            mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", admin))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart(IMAGES).file(image).header("Authorization", admin))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));
        verify(ossClient, times(8)).putObject(eq(BUCKET), anyString(), any(InputStream.class), any(ObjectMetadata.class));
    }

    /**
     * 验证上传失败保留原头像，不新增文件记录
     *
     * @throws Exception 请求失败
     */
    @Test
    void preserveAvatarOnUploadFailure() throws Exception {
        when(ossClient.putObject(eq(BUCKET), anyString(), any(InputStream.class), any(ObjectMetadata.class)))
                .thenThrow(new ClientException("上传异常"));
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                .andExpect(status().isInternalServerError());
        User account = userService.getById(9L);
        assertThat(account.getAvatar()).isEqualTo("avatar/a.png");
        long count = fileRecordService.count();
        assertThat(count).isEqualTo(3);
    }

    /**
     * 验证已停用账号在上传前被拒绝
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectDisabledAccount() throws Exception {
        disableReader();
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ossClient);
        User account = userService.getById(9L);
        assertThat(account.getAvatar()).isEqualTo("avatar/a.png");
    }

    /**
     * 验证上传期间账号被停用时，头像更新失败并回滚文件登记
     *
     * @throws Exception 请求失败
     */
    @Test
    void rollBackFileOnAvatarUpdateFailure() throws Exception {
        TransactionTemplate accountTransaction = new TransactionTemplate(transactionManager);
        accountTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        when(ossClient.putObject(eq(BUCKET), anyString(), any(InputStream.class), any(ObjectMetadata.class)))
                .thenAnswer(invocation -> {
                    accountTransaction.executeWithoutResult(status -> disableReader());
                    return null;
                });
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                .andExpect(status().isUnauthorized());
        User account = userService.getById(9L);
        assertThat(account.getStatus()).isZero();
        assertThat(account.getAvatar()).isEqualTo("avatar/a.png");
        verifyFileRollback();
    }

    /**
     * 停用当前博客测试账号
     */
    private void disableReader() {
        boolean disabled = userService.lambdaUpdate()
                .eq(User::getId, 9L)
                .set(User::getStatus, 0)
                .update();
        assertThat(disabled).isTrue();
    }

    /**
     * 验证文件登记失败后清理本次上传的对象
     *
     * @throws Exception 请求失败
     */
    @Test
    @Sql(statements = "ALTER TABLE `file` ADD CONSTRAINT reject_upload CHECK (original_name <> '头像.PNG')")
    void cleanUpOnRegistrationFailure() throws Exception {
        mockMvc.perform(multipart(AVATAR).file(image).header("Authorization", reader))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.msg").value("文件登记失败"));
        User account = userService.getById(9L);
        assertThat(account.getAvatar()).isEqualTo("avatar/a.png");
        verifyFileRollback();
    }

    /**
     * 验证业务事务结束后文件数量不变，且清理本次上传的对象
     */
    private void verifyFileRollback() {
        long fileCount = fileRecordService.count();
        assertThat(fileCount).isEqualTo(3);
        ArgumentCaptor<String> objectKey = ArgumentCaptor.forClass(String.class);
        verify(ossClient).putObject(eq(BUCKET), objectKey.capture(), any(InputStream.class), any(ObjectMetadata.class));
        verify(ossClient).deleteObject(BUCKET, objectKey.getValue());
    }

    /**
     * 验证文件名匹配、用途、同秒排序和分页
     *
     * @throws Exception 请求失败
     */
    @Test
    void queryFiles() throws Exception {
        mockMvc.perform(get(FILES).header("Authorization", admin).param("pageSize", "1")
                        .param("keyword", " ").param("purpose", " "))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.rows.length()").value(1))
                .andExpect(jsonPath("$.data.rows[0].sizeBytes").value(5000000000L))
                .andExpect(jsonPath("$.data.rows[0].objectKey").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].url").doesNotExist());
        mockMvc.perform(get(FILES).header("Authorization", admin).param("keyword", " river ")
                        .param("purpose", "USER_AVATAR").param("startTime", "2026-05-18 10:00:00")
                        .param("endTime", "2026-05-18 11:00:00"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.rows[0].id").value(802))
                .andExpect(jsonPath("$.data.rows[1].id").value(801));
        mockMvc.perform(get(FILES).header("Authorization", admin).param("keyword", "_"))
                .andExpect(jsonPath("$.data.total").value(1));
        verifyNoInteractions(ossClient);
    }

    /**
     * 验证未选时间时忽略筛选，起始时间包含边界，结束时间排除边界
     *
     * @throws Exception 请求失败
     */
    @Test
    void filterFilesByUploadTime() throws Exception {
        mockMvc.perform(get(FILES).header("Authorization", admin))
                .andExpect(jsonPath("$.data.total").value(3));
        mockMvc.perform(get(FILES).header("Authorization", admin)
                        .param("startTime", "").param("endTime", "  "))
                .andExpect(jsonPath("$.data.total").value(3));
        mockMvc.perform(get(FILES).header("Authorization", admin).param("startTime", "2026-05-18 11:00:00"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].id").value(803));
        mockMvc.perform(get(FILES).header("Authorization", admin).param("endTime", "2026-05-18 11:00:00"))
                .andExpect(jsonPath("$.data.total").value(2));
    }

    /**
     * 验证用途、分页、时间和文件 ID 参数校验
     *
     * @throws Exception 请求失败
     */
    @Test
    void rejectInvalidFileParameters() throws Exception {
        for (String query : List.of("purpose=INVALID", "pageSize=101", "keyword=" + "x".repeat(101),
                "startTime=2026-02-30 00:00:00", "endTime=2026-05-18T10:00:00", "endTime=2026-05-18 24:00:00",
                "startTime=2026-05-18 10:00:00&endTime=2026-05-18 10:00:00",
                "startTime=2026-05-18 11:00:00&endTime=2026-05-18 10:00:00")) {
            mockMvc.perform(get(FILES + "?" + query).header("Authorization", admin)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(get(FILES + "/0/preview").header("Authorization", admin)).andExpect(status().isBadRequest());
        for (String ids : List.of("[]", "[0]", "[null]", "[1," + "2,".repeat(99) + "3]")) {
            deleteFiles(ids).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(ossClient);
    }

    /**
     * 验证预览前检查记录和对象是否存在
     *
     * @throws Exception 请求失败
     */
    @Test
    void previewFile() throws Exception {
        when(ossClient.doesObjectExist(BUCKET, "avatar/a.png")).thenReturn(true);
        mockMvc.perform(get(FILES + "/801/preview").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.url").value("https://img.example.com/avatar/a.png"));
        mockMvc.perform(get(FILES + "/802/preview").header("Authorization", admin)).andExpect(status().isNotFound());
        mockMvc.perform(get(FILES + "/899/preview").header("Authorization", admin)).andExpect(status().isNotFound());
    }

    /**
     * 验证批量删除跳过缺失和重复项，失败后可用原列表重试
     *
     * @throws Exception 请求失败
     */
    @Test
    void retryPartialDeletion() throws Exception {
        when(ossClient.deleteObject(BUCKET, "avatar/river.png"))
                .thenThrow(new ClientException("删除异常"))
                .thenReturn(null);
        String ids = "[801,802,802,803,899]";
        deleteFiles(ids).andExpect(status().isInternalServerError());
        List<FileRecord> remaining = fileRecordService.list();
        assertThat(remaining).extracting(FileRecord::getId).containsExactly(802L);
        deleteFiles(ids).andExpect(status().isOk());
        long count = fileRecordService.count();
        assertThat(count).isZero();
        verify(ossClient).deleteObject(BUCKET, "avatar/a.png");
        verify(ossClient).deleteObject(BUCKET, "site/c.png");
        List<OperationLog> logs = operationLogService.lambdaQuery()
                .orderByAsc(OperationLog::getId)
                .list();
        assertThat(logs).extracting(OperationLog::getSuccess).containsExactly(0, 1);
    }

    /**
     * 提交文件删除请求
     *
     * @param ids 文件 ID 数组文本
     * @return 模拟请求结果
     * @throws Exception 请求失败
     */
    private ResultActions deleteFiles(String ids) throws Exception {
        return mockMvc.perform(delete(FILES).header("Authorization", admin)
                .contentType("application/json").content("{\"ids\":" + ids + "}"));
    }
}
