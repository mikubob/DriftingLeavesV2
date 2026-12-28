package com.xuan.controller.blog;

import com.xuan.service.media.IFileReadService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 读取已公开的展示图，支持 HEAD 探测
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class FileContentController {

    private final IFileReadService fileReadService;

    /**
     * 读取已公开的展示图，支持 HEAD 探测
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    @GetMapping("/blog/display-images/{fileId}")
    public void readDisplayImage(
            @PathVariable Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("读取公开展示图，文件 ID={}", fileId);
        fileReadService.readDisplayImage(fileId, request, response);
    }
}
