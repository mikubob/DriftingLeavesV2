package com.xuan.service.media;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 按访问入口核验文件并输出获准读取的内容。
 */
public interface IFileReadService {

    /**
     * 按上传者范围预览原文件。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    void readOriginalFile(Long fileId, HttpServletRequest request, HttpServletResponse response);

    /**
     * 读取已公开的展示图，支持 HEAD 探测。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    void readDisplayImage(Long fileId, HttpServletRequest request, HttpServletResponse response);

    /**
     * 校验文章范围、文件范围和当前引用后才处理 Range。
     *
     * @param articleId 文章 ID
     * @param fileId 文件 ID
     * @param request 原始请求
     * @param response 文件响应
     */
    void readArticleFile(Long articleId, Long fileId, HttpServletRequest request, HttpServletResponse response);
}
