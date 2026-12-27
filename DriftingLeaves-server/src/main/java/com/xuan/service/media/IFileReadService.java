package com.xuan.service.media;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.media.BlogFile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 按访问入口核验文件并输出获准读取的内容。
 */
public interface IFileReadService extends IService<BlogFile> {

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
}
