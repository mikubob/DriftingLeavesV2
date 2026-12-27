package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.service.media.IFileReadService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端原文件预览接口
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class AdminFileContentController {

    private final IFileReadService fileReadService;

    /**
     * 按上传者范围预览原文件
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    @GetMapping("/admin/files/{fileId}/content")
    @SaCheckPermission("blog:file:query")
    public void readOriginalFile(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("预览原文件，文件 ID={}", fileId);
        fileReadService.readOriginalFile(Long.valueOf(fileId), request, response);
    }
}
