package com.xuan.handler;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.xuan.exception.AuthException;
import com.xuan.exception.BaseException;
import com.xuan.exception.RateLimitException;
import com.xuan.result.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.sql.SQLIntegrityConstraintViolationException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通过独立 MockMvc 验证异常映射，不依赖数据库和业务接口。
 */
class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Probe())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    /**
     * 框架异常转换为统一响应后仍保留原状态码和必要响应头。
     */
    @Test
    void preservesMvcStatusAndHeaders() throws Exception {
        mvc.perform(get("/missing").accept(MediaType.TEXT_HTML)).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(delete("/probe")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mvc.perform(get("/probe").param("page", "1").accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotAcceptable()).andExpect(jsonPath("$.code").value("NOT_ACCEPTABLE"));
        mvc.perform(post("/probe").contentType(MediaType.TEXT_PLAIN).content("test"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    /**
     * 请求体或查询参数不合法时返回统一的校验错误。
     */
    @Test
    void formatsInvalidInput() throws Exception {
        mvc.perform(get("/probe")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.msg").value("缺少必要参数：page"));
        mvc.perform(get("/probe").param("page", "x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("参数类型错误：page"));
        mvc.perform(get("/probe").param("page", "0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("page"));
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.msg").value("请求体格式错误"));
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("名称不能为空"));
    }

    /**
     * 未登录和权限不足分别返回对应的 HTTP 状态。
     */
    @Test
    void mapsAuthenticationErrorsToHttpStatus() throws Exception {
        mvc.perform(get("/failure/auth")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_FAILED"));
        mvc.perform(get("/failure/account")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_ACCOUNT_CHANGED"));
        mvc.perform(get("/failure/mail")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }

    /**
     * 业务异常和服务器异常只返回可公开的提示，不暴露内部细节。
     */
    @Test
    void handlesExceptionsWithoutExposingInternals() throws Exception {
        mvc.perform(get("/failure/rate-limit")).andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        mvc.perform(get("/failure/business")).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));
        mvc.perform(get("/failure/login").accept(MediaType.TEXT_HTML)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/failure/permission")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/failure/upload")).andExpect(status().is(413))
                .andExpect(jsonPath("$.msg").value("上传文件大小超过限制"));
        mvc.perform(get("/failure/sql")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("数据已存在"));
        mvc.perform(get("/failure/unknown")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(content().string(not(containsString("internal details"))));
    }

    /**
     * 重复值即使包含另一个索引名，也只按数据库报告的冲突字段返回提示。
     */
    @Test
    void reportsOnlyTheConflictingField() throws Exception {
        mvc.perform(get("/failure/duplicate")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UNIQUE_CONFLICT"))
                .andExpect(jsonPath("$.errors[0].field").value("slug"))
                .andExpect(content().string(not(containsString("uk_"))));
        mvc.perform(get("/failure/internal-key")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("数据已存在"))
                .andExpect(content().string(not(containsString("uk_"))));
    }

    /**
     * 用于验证请求体必填约束的测试参数。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    static class Input {

        @NotBlank(message = "名称不能为空")
        private String name;
    }

    /**
     * 仅供测试使用，按请求路径触发指定异常。
     */
    @TestComponent
    @RestController
    static class Probe {
        /**
         * 使用带最小值约束的页码触发方法参数校验。
         *
         * @param page 请求页码
         * @return 通过校验的页码
         */
        @GetMapping("/probe")
        public Result<Integer> query(@RequestParam @Min(1) int page) {
            return Result.ok(page);
        }

        /**
         * 使用请求体中的必填字段触发对象校验。
         *
         * @param input 待校验的表单
         * @return 通过校验的表单
         */
        @PostMapping("/probe")
        public Result<Input> submit(@Valid @RequestBody Input input) {
            return Result.ok(input);
        }

        /**
         * 按测试类型抛出异常，核对统一处理器返回的状态和提示。
         *
         * @param type 要触发的异常类型
         */
        @GetMapping("/failure/{type}")
        public void fail(@PathVariable String type) {
            throw switch (type) {
                case "auth" -> AuthException.failed();
                case "account" -> AuthException.accountChanged();
                case "mail" -> AuthException.mailUnavailable();
                case "rate-limit" -> RateLimitException.unavailable();
                case "business" -> new BaseException("测试提示");
                case "login" -> new NotLoginException("test", "login", "internal details");
                case "permission" -> new NotPermissionException("test");
                case "upload" -> new MaxUploadSizeExceededException(1024);
                case "duplicate" -> new DuplicateKeyException(
                        "Duplicate entry 'uk_user_email' for key 'blog_article.uk_article_slug'");
                case "internal-key" -> new DuplicateKeyException(
                        "Duplicate entry 'uk_user_email' for key 'uk_file_storage'");
                case "sql" -> new RuntimeException(new SQLIntegrityConstraintViolationException("internal details", "23000", 1062));
                default -> new IllegalStateException("internal details");
            };
        }
    }
}
