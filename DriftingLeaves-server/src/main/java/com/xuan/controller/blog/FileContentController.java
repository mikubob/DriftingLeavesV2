package com.xuan.controller.blog;

import com.xuan.service.media.IFileReadService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 读取已公开的展示图，支持 HEAD 探测
 */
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
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String fileId,
            HttpServletRequest request, HttpServletResponse response) {
        fileReadService.readDisplayImage(Long.valueOf(fileId), request, response);
    }
}
