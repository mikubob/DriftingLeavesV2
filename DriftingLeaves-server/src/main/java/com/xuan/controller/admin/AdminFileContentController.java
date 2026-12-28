package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.service.media.IFileReadService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
            @PathVariable Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("预览原文件，文件 ID={}", fileId);
        fileReadService.readOriginalFile(fileId, request, response);
    }

    /**
     * 预览文章实际引用的附件
     *
     * @param articleId 文章 ID
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的请求
     * @param response 文件流或区间错误
     */
    @GetMapping("/admin/articles/{articleId}/files/{fileId}/content")
    @SaCheckPermission({"blog:article:query", "blog:file:query"})
    public void readArticleFile(
            @PathVariable Long articleId,
            @PathVariable Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("预览文章附件，文章 ID={}，文件 ID={}", articleId, fileId);
        fileReadService.readArticleFile(articleId, fileId, request, response);
    }
}
