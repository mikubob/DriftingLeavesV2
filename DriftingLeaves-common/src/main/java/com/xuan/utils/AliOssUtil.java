package com.xuan.utils;

import com.aliyun.oss.OSS;
import org.springframework.web.util.UriUtils;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** 将文件按扩展名分类上传，上传成功后返回 CDN 或 OSS 地址。 */
public final class AliOssUtil {
    private final OSS client;
    private final String bucketName;
    private final String baseUrl;

    public AliOssUtil(OSS client, String bucketName, String baseUrl) {
        this.client = client;
        this.bucketName = bucketName;
        this.baseUrl = baseUrl;
    }

    /** fileName 为包含后缀的单个文件名，建议调用方使用 UUID 避免同名覆盖。 */
    public String upload(byte[] bytes, String extension, String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.equals(".") || fileName.equals("..")
                || fileName.contains("/") || fileName.contains("\\") || fileName.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("请提供不含路径的有效文件名");
        }
        String directory = getFileCategory(extension) + "/";
        // OSS 对象键保留文件名原文，仅对访问地址中的文件名编码。上传失败时直接抛出 SDK 异常。
        client.putObject(bucketName, directory + fileName, new ByteArrayInputStream(bytes));
        return baseUrl + "/" + directory + UriUtils.encodePathSegment(fileName, StandardCharsets.UTF_8);
    }

    /** 根据扩展名选择对象目录，忽略大小写和开头的点。未知类型归入 other。 */
    public String getFileCategory(String extension) {
        String suffix = extension == null ? "" : extension.strip().toLowerCase(Locale.ROOT);
        return switch (suffix.startsWith(".") ? suffix.substring(1) : suffix) {
            case "jpg", "png", "gif", "bmp", "webp", "jpeg", "svg", "ico", "tiff" -> "image";
            case "mp4", "avi", "mov", "mkv", "wmv", "flv", "webm", "m4v", "3gp" -> "video";
            case "mp3", "wav", "wma", "ogg", "aac", "flac", "m4a", "ape", "mid", "midi" -> "audio";
            case "lrc", "lrcx", "krc", "qrc", "trc", "ksc" -> "lyric";
            case "txt", "md", "rtf" -> "text";
            case "pdf" -> "pdf";
            case "doc", "docx", "dot", "dotx" -> "word";
            case "xls", "xlsx", "xlt", "xltx" -> "excel";
            case "zip", "rar", "7z", "tar", "gz", "bz2" -> "archive";
            case "ttf", "otf", "woff", "woff2", "eot" -> "font";
            default -> "other";
        };
    }
}
