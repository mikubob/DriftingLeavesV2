package com.xuan.service.media.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.media.BlogFile;
import com.xuan.mapper.media.FileMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.article.IArticleService;
import com.xuan.service.media.IFileReadService;
import com.xuan.service.media.IFileStorageService;
import com.xuan.service.media.IMediaReferenceService;
import com.xuan.validator.media.FileUploadValidator;
import com.xuan.vo.article.ArticleDetailVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;

/**
 * 文件读取服务实现类，先核验访问范围，再处理字节区间。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileReadServiceImpl implements IFileReadService {

    private final FileMapper fileMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileStorageService fileStorageService;
    private final IArticleService articleService;
    private final IMediaReferenceService mediaReferenceService;

    /**
     * 校验文章范围、文件范围和当前引用后才处理 Range。
     *
     * @param articleId 文章 ID
     * @param fileId 文件 ID
     * @param request 原始请求
     * @param response 文件响应
     */
    @Override
    public void readArticleFile(
            Long articleId, Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        // 1. 分别核对作者、上传者和实际引用，避免跨文章预览附件。
        ArticleDetailVO article = articleService.getArticleById(articleId);
        BlogFile file = mediaReferenceService.getArticleFile(article, fileId);

        // 2. 授权通过后再处理 Range，避免向无权访问者透露文件长度。
        writeContent(file, request, response);
    }

    /**
     * 按上传者范围预览原文件。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    @Override
    public void readOriginalFile(Long fileId, HttpServletRequest request, HttpServletResponse response) {
        // 1. 按上传者范围查询，越权和文件缺失都返回 404。
        DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query");
        BlogFile file = fileMapper.selectOne(new LambdaQueryWrapper<BlogFile>()
                .eq(BlogFile::getFileId, fileId)
                .eq(scope == DataScope.SELF, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()));
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }

        // 2. 确认可以读取后再处理 Range，避免泄露文件长度。
        writeContent(file, request, response);
    }

    /**
     * 读取已公开的展示图，支持 HEAD 探测。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    @Override
    public void readDisplayImage(Long fileId, HttpServletRequest request, HttpServletResponse response) {
        BlogFile file = fileMapper.selectById(fileId);
        if (file == null || !FileUploadValidator.isDisplayImage(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        writeContent(file, request, response);
    }

    /**
     * 输出完整内容或单段内容，未获准读取的请求不能通过 416 探测文件大小。
     *
     * @param file 已授权的文件
     * @param request 原始请求
     * @param response 文件响应
     */
    private void writeContent(BlogFile file, HttpServletRequest request, HttpServletResponse response) {
        // 1. 重复请求头、多段和空区间都不读存储。
        response.setHeader(HttpHeaders.ACCEPT_RANGES, "bytes");
        long size = file.getSizeBytes().longValueExact();
        long start = 0;
        long end = size - 1;
        Enumeration<String> ranges = request.getHeaders(HttpHeaders.RANGE);
        boolean partial = ranges.hasMoreElements();
        if (partial) {
            try {
                String value = ranges.nextElement();
                if (ranges.hasMoreElements() || !value.matches("(?i)bytes=([0-9]+-[0-9]*|-[0-9]+)")) {
                    throw new IllegalArgumentException();
                }
                HttpRange range = HttpRange.parseRanges("bytes=" + value.substring(6)).getFirst();
                start = range.getRangeStart(size);
                end = range.getRangeEnd(size);
                if (start > end || start >= size) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException ex) {
                response.setStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes */" + size);
                response.setContentLengthLong(0);
                return;
            }
        }

        // 2. 确认可读后才写文件头，不把上传文件名或云端响应头带回浏览器。
        boolean head = "HEAD".equals(request.getMethod());
        try (InputStream input = fileStorageService.openFile(file, start, end, head)) {
            if (partial) {
                response.setStatus(HttpStatus.PARTIAL_CONTENT.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + size);
            }
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "inline");
            response.setContentType(file.getMimeType());
            response.setContentLengthLong(end - start + 1);

            // 3. 存储流已经定位，只复制约定的字节数。
            if (!head && StreamUtils.copyRange(input, response.getOutputStream(), 0, end - start) != end - start + 1) {
                throw new IOException("文件内容不完整");
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("文件读取中断，文件 ID={}，异常={}", file.getFileId(), ex.getClass().getSimpleName());
            // 已发送的文件不能再追加 JSON，客户端按 Content-Length 判断中断。
            if (!response.isCommitted()) {
                response.resetBuffer();
                response.setHeader(HttpHeaders.CONTENT_RANGE, null);
                response.setContentLengthLong(-1);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "文件存储暂不可用");
            }
        }
    }
}
