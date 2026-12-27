package com.xuan.integration.oss;

import com.aliyun.oss.OSS;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.ObjectMetadata;
import lombok.Getter;
import org.springframework.web.util.UriUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 阿里云 OSS 上传客户端，按扩展名选择对象目录并生成访问地址。
 */
public final class AliOssClient {

    private final OSS client;

    /**
     * 当前客户端写入的存储桶名称，供文件库记录实际存储位置。
     */
    @Getter
    private final String bucketName;

    private final String baseUrl;

    /**
     * 初始化文件上传客户端。
     *
     * @param client 应用共享的 OSS 客户端
     * @param bucketName 存储空间名称
     * @param baseUrl 文件公开访问基址
     */
    public AliOssClient(OSS client, String bucketName, String baseUrl) {
        this.client = client;
        this.bucketName = bucketName;
        this.baseUrl = baseUrl;
    }

    /**
     * 上传文件并返回公开访问地址，调用方可使用 UUID 命名以避免同名覆盖。
     *
     * @param bytes 文件内容
     * @param extension 用于选择对象目录的扩展名
     * @param fileName 带后缀且不含路径的文件名
     * @return 通过 CDN 或 OSS 访问文件的完整地址
     * @throws IllegalArgumentException 文件名为空、含路径分隔符或控制字符
     */
    public String upload(byte[] bytes, String extension, String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.equals(".") || fileName.equals("..")
                || fileName.contains("/") || fileName.contains("\\")
                || fileName.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("请提供不含路径的有效文件名");
        }
        String directory = getFileCategory(extension) + "/";
        // OSS 对象键保留文件名原文，仅对访问地址中的文件名编码。上传失败时直接抛出 SDK 异常。
        client.putObject(bucketName, directory + fileName, new ByteArrayInputStream(bytes));
        return baseUrl + "/" + directory + UriUtils.encodePathSegment(fileName, StandardCharsets.UTF_8);
    }

    /**
     * 按文件库生成的分区键流式上传，受限对象显式设置为私有。
     *
     * @param key 服务端生成的对象键
     * @param input 文件内容流
     * @param size 实际文件大小
     * @param mimeType 校验后的媒体类型
     */
    public void putFile(String key, InputStream input, long size, String mimeType) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(size);
        metadata.setContentType(mimeType);
        metadata.setObjectAcl(key.startsWith("public/images/") && mimeType.startsWith("image/")
                ? CannedAccessControlList.PublicRead : CannedAccessControlList.Private);
        client.putObject(bucketName, key, input, metadata);
    }

    /**
     * 清理本次上传未入库的对象。
     *
     * @param key 本次生成的对象键
     */
    public void deleteFile(String key) {
        client.deleteObject(bucketName, key);
    }

    /**
     * 根据扩展名选择对象目录，忽略大小写和开头的点。未知类型归入 other。
     *
     * @param extension 文件扩展名，可包含开头的点
     * @return 文件对应的对象目录名
     */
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
