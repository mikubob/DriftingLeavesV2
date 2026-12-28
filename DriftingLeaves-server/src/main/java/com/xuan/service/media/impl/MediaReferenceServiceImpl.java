package com.xuan.service.media.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.media.BlogFile;
import com.xuan.mapper.media.FileMapper;
import com.xuan.properties.AliOssProperties;
import com.xuan.properties.SiteProperties;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IFileStorageService;
import com.xuan.service.media.IMediaReferenceService;
import com.xuan.utils.UrlUtil;
import com.xuan.validation.DecimalId;
import com.xuan.validator.media.FileUploadValidator;
import com.xuan.vo.article.ArticleDetailVO;
import lombok.RequiredArgsConstructor;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 根据保存地址定位本站文件，外链只校验格式，不请求外部主机。
 */
@Service
@RequiredArgsConstructor
public class MediaReferenceServiceImpl implements IMediaReferenceService {

    private static final Parser MARKDOWN_PARSER = Parser.builder().build();
    private static final HtmlRenderer HTML_RENDERER = HtmlRenderer.builder().build();
    private static final String ID_GROUP = "(" + DecimalId.REGEXP + ")";
    private static final Pattern ARTICLE_FILE_PATH = Pattern.compile(
            "/api/blog/articles/" + ID_GROUP + "/files/" + ID_GROUP + "/content");
    private static final Pattern MUSIC_FILE_PATH = Pattern.compile("/api/blog/music/files/" + ID_GROUP + "/content");
    private static final Pattern DISPLAY_IMAGE_PATH = Pattern.compile("/api/blog/display-images/" + ID_GROUP);

    private final SiteProperties siteProperties;
    private final ObjectProvider<AliOssProperties> aliOssPropertiesProvider;
    private final FileMapper fileMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileStorageService fileStorageService;

    /**
     * 解析渲染后的链接，代码示例和普通文字不能授予预览权。
     *
     * @param markdownContent 文章原文
     * @return 不重复的图片及链接地址
     */
    private Set<String> extractArticleUrls(String markdownContent) {
        Set<String> urls = new LinkedHashSet<>();
        for (Element element : Jsoup.parseBodyFragment(HTML_RENDERER.render(MARKDOWN_PARSER.parse(markdownContent)))
                .select("img[src], a[href]")) {
            String url = element.attr(element.normalName().equals("img") ? "src" : "href").strip();
            if (element.normalName().equals("img") || url.startsWith("//")
                    || url.contains(":") || url.contains("/api/")) {
                urls.add(url);
            }
        }
        return urls;
    }

    /**
     * 校验封面和正文的实际附件，首次创建时不能借用其他文章的路径。
     *
     * @param articleId 已保存的文章 ID，新建为空
     * @param coverUrl 封面地址
     * @param markdownContent 正文
     */
    @Override
    public void checkArticleFiles(Long articleId, String coverUrl, String markdownContent) {
        // 1. 封面和插图的用途不同，先按封面规则检查。
        if (coverUrl != null) {
            resolveMediaFile(coverUrl, articleId, "ARTICLE_COVER", null);
        }

        // 2. 只核对正文实际渲染出的链接，不把示例代码当成附件。
        for (String url : extractArticleUrls(markdownContent)) {
            resolveMediaFile(url, articleId, "ARTICLE_IMAGE", null);
        }
    }

    /**
     * 只核对本次预览的引用，其他图片已删除不妨碍打开仍有效的附件。
     *
     * @param article 按作者授权读取的文章
     * @param fileId 要预览的文件
     * @return 匹配用途且可查询的原文件
     */
    @Override
    public BlogFile getArticleFile(ArticleDetailVO article, Long fileId) {
        // 1. 文件必须在当前账号的查询范围内，封面单独核对用途。
        BlogFile file = getVisibleFile(fileId);
        if (matchesArticleFile(article.getCoverUrl(), article.getArticleId(), file)) {
            checkFileUsage(file, "ARTICLE_COVER", null);
            return file;
        }

        // 2. 只接受正文实际引用的附件，忽略代码块里的示例地址。
        for (String url : extractArticleUrls(article.getMarkdownContent())) {
            if (matchesArticleFile(url, article.getArticleId(), file)) {
                checkFileUsage(file, "ARTICLE_IMAGE", null);
                return file;
            }
        }
        throw fileNotFound();
    }

    /**
     * 受限文件同时匹配文章和文件两个路径段，公开图也可按原展示地址核对。
     *
     * @param url 引用地址
     * @param articleId 当前文章
     * @param file 本次请求的文件
     * @return 是否为当前文章的实际引用
     */
    private boolean matchesArticleFile(String url, Long articleId, BlogFile file) {
        if (url == null) {
            return false;
        }
        // 1. 受限路径必须同时匹配文章 ID 和文件 ID。
        String path = "/api/blog/articles/" + articleId + "/files/" + file.getFileId() + "/content";
        String origin = UrlUtil.origin(siteProperties.getBlogBaseUrl());
        if (url.equals(path) || url.equals(origin + path)) {
            return true;
        }

        // 2. 只有公开图片可以用展示图地址或当前桶的直链。
        if (!FileUploadValidator.isDisplayImage(file)) {
            return false;
        }
        if (url.equals(origin + "/api/blog/display-images/" + file.getFileId())) {
            return true;
        }
        AliOssProperties aliOssProperties = aliOssPropertiesProvider.getIfAvailable();
        if (aliOssProperties == null || !"oss".equals(file.getStorageType())
                || !aliOssProperties.getBucketName().equals(file.getBucket())) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            return UrlUtil.isWebUrl(uri) && isStorageHost(uri, aliOssProperties) && uri.getPort() == -1
                    && uri.getQuery() == null && uri.getFragment() == null
                    && uri.getRawPath().equals("/" + file.getObjectKey());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 只按当前配置的直链域名定位对象。
     *
     * @param uri 已校验的绝对地址
     * @param aliOssProperties 当前桶的配置
     * @return 地址是否指向当前桶或其 CDN
     */
    private boolean isStorageHost(URI uri, AliOssProperties aliOssProperties) {
        String bucketHost = aliOssProperties.getBucketName() + "." + aliOssProperties.getEndpoint();
        return uri.getHost().equalsIgnoreCase(aliOssProperties.getCdnDomain())
                || uri.getHost().equalsIgnoreCase(bucketHost);
    }

    /**
     * 识别本站文章、曲目、展示图或配置桶的地址，核对存储对象。
     *
     * @param url 附件地址
     * @param articleId 文章 ID，音乐或新建文章为空
     * @param usage 表单位置要求的文件用途
     * @param lyricType 歌词格式，其他文件为空
     * @return 本站文件，普通外链返回空
     */
    @Override
    public BlogFile resolveMediaFile(String url, Long articleId, String usage, String lyricType) {
        // 1. 接口路径必须原样提交，拒绝预览地址和经解码后改变路径含义的写法。
        URI uri = URI.create(url);
        if (url.length() > 2048 || !uri.normalize().equals(uri) || uri.getPath() == null
                || (uri.isAbsolute() && !UrlUtil.isWebUrl(uri)) || (!uri.isAbsolute() && !url.startsWith("/api/"))) {
            throw new IllegalArgumentException("附件地址不合法");
        }
        String path = uri.getPath();
        AliOssProperties aliOssProperties = aliOssPropertiesProvider.getIfAvailable();
        boolean storageUrl = aliOssProperties != null && uri.isAbsolute() && isStorageHost(uri, aliOssProperties);
        if (!storageUrl && uri.isAbsolute() && !path.startsWith("/api/")) {
            if (path.contains("/../") || path.contains("/./") || path.contains("\\")) {
                throw new IllegalArgumentException("附件路径不合法");
            }
            return null;
        }
        if (!path.equals(uri.getRawPath()) || uri.getQuery() != null || uri.getFragment() != null
                || storageUrl && uri.getPort() != -1
                || (!storageUrl && uri.isAbsolute()
                && !UrlUtil.origin(uri).equals(UrlUtil.origin(siteProperties.getBlogBaseUrl())))) {
            throw new IllegalArgumentException("请使用标准附件地址");
        }

        // 2. 文章私有附件必须经过文章路径，不能把受限对象直链当展示图。
        boolean article = usage.startsWith("ARTICLE_");
        Matcher articleMatcher = ARTICLE_FILE_PATH.matcher(path);
        Matcher musicMatcher = MUSIC_FILE_PATH.matcher(path);
        Matcher displayImageMatcher = DISPLAY_IMAGE_PATH.matcher(path);
        Long fileId;
        boolean requiresDisplayImage = false;
        if (storageUrl && path.length() > 1) {
            BlogFile storedFile = fileMapper.selectOne(new LambdaQueryWrapper<BlogFile>()
                    .eq(BlogFile::getStorageType, "oss")
                    .eq(BlogFile::getBucket, aliOssProperties.getBucketName())
                    .eq(BlogFile::getObjectKey, path.substring(1)));
            if (storedFile == null || !storedFile.getObjectKey().equals(path.substring(1))) {
                throw fileNotFound();
            }
            requiresDisplayImage = article;
            fileId = storedFile.getFileId();
        } else if (displayImageMatcher.matches() && uri.isAbsolute()) {
            requiresDisplayImage = true;
            fileId = Long.valueOf(displayImageMatcher.group(1));
        } else if (article && articleMatcher.matches() && articleId != null
                && articleMatcher.group(1).equals(articleId.toString())) {
            fileId = Long.valueOf(articleMatcher.group(2));
        } else if (!article && musicMatcher.matches()) {
            fileId = Long.valueOf(musicMatcher.group(1));
        } else {
            throw new IllegalArgumentException("附件路径与用途或文章不符");
        }

        // 3. 通过范围和用途检查后才探测真实对象，外链不会走到这里。
        BlogFile file = getVisibleFile(fileId);
        checkFileUsage(file, usage, lyricType);
        if (requiresDisplayImage && !FileUploadValidator.isDisplayImage(file)) {
            throw fileNotFound();
        }
        try (InputStream ignored = fileStorageService.openFile(
                file, 0, file.getSizeBytes().longValueExact() - 1, true)) {
            return file;
        } catch (IOException | RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "附件存储暂不可用");
        }
    }

    /**
     * 按上传者范围查询，越权时不暴露文件属性。
     *
     * @param fileId 本站文件 ID
     * @return 当前账号可用的文件
     */
    private BlogFile getVisibleFile(Long fileId) {
        DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:file:query");
        BlogFile file = fileMapper.selectOne(new LambdaQueryWrapper<BlogFile>()
                .eq(BlogFile::getFileId, fileId)
                .eq(scope == DataScope.SELF, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()));
        if (file == null) {
            throw fileNotFound();
        }
        return file;
    }

    /**
     * 通用图可以作封面或插图，专用文件还须匹配使用位置。
     *
     * @param file 已核对范围的文件
     * @param usage 使用位置
     * @param lyricType 歌词格式
     */
    private void checkFileUsage(BlogFile file, String usage, String lyricType) {
        boolean valid = switch (usage) {
            case "SONG" -> usage.equals(file.getUploadUsage()) && file.getMimeType().startsWith("audio/");
            case "LYRIC" -> usage.equals(file.getUploadUsage()) && file.getObjectKey().endsWith("." + lyricType)
                    && ("json".equals(lyricType) ? "application/json" : "text/plain").equals(file.getMimeType());
            default -> (usage.equals(file.getUploadUsage()) || "IMAGE".equals(file.getUploadUsage()))
                    && Set.of("image/png", "image/jpeg", "image/webp").contains(file.getMimeType());
        };
        if (!valid) {
            throw fileNotFound();
        }
    }

    /**
     * 对不可见或用途不符的文件统一隐藏其存在性。
     *
     * @return 附件不可用异常
     */
    private ResponseStatusException fileNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "附件不存在或不可用");
    }
}
