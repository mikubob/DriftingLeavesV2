package com.xuan.validator.media;

import com.xuan.dto.media.FileUploadDTO;
import com.xuan.entity.media.BlogFile;
import com.xuan.model.media.ValidatedFile;
import com.xuan.processor.media.ImageProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 核对文件名、用途和内容，确定存储分区及实际保存的字节数。
 */
@Component
@RequiredArgsConstructor
public class FileUploadValidator {

    private static final Set<String> IMAGES = Set.of("image/png", "image/jpeg", "image/webp");
    private static final Set<String> IMAGE_USAGES = Set.of("IMAGE", "ARTICLE_COVER", "ARTICLE_IMAGE",
            "MUSIC_COVER", "AVATAR", "LINK_AVATAR", "EXPERIENCE_LOGO", "ICON");
    private static final Pattern TIMESTAMP = Pattern.compile("(?m)^\\h*\\[[0-9]{1,6}:[0-5][0-9](?:\\.[0-9]{1,3})?]");
    private static final int MIB = 1024 * 1024;

    /**
     * 上传图片和音频封面的最大原始字节数。
     */
    public static final int MAX_IMAGE_BYTES = 10 * MIB;

    /**
     * 单个歌词文件或音频内嵌歌词的最大 UTF-8 字节数。
     */
    public static final int MAX_LYRIC_BYTES = MIB;

    private final ImageProcessor imageProcessor;
    private final JsonMapper jsonMapper;

    /**
     * 文件库展示和头像校验使用同一公开分区规则，文件用途不能代替公开标记。
     *
     * @param file 数据库中的文件记录
     * @return 仅公开分区内的合规图片返回 true
     */
    public static boolean isDisplayImage(BlogFile file) {
        return file.getObjectKey().matches("public/images/[a-zA-Z0-9_-]+[.](png|jpe?g|webp)")
                && IMAGES.contains(file.getMimeType());
    }

    /**
     * 校验单个上传文件，不信任客户端声明的类型和用途。
     *
     * @param file 原始文件
     * @param uploadDTO 上传选项
     * @return 可写入存储的文件信息
     */
    public ValidatedFile validate(MultipartFile file, FileUploadDTO uploadDTO) {
        // 1. 原名仅用于展示，拒绝路径、控制字符和空文件。
        String name = file.getOriginalFilename();
        if (file.isEmpty() || name == null || name.length() > 255 || !name.equals(name.strip())
                || name.lastIndexOf('.') <= 0 || name.contains("/") || name.contains("\\") || name.contains(":")
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("文件或文件名不合法");
        }
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String mime = resolveMimeType(extension, file.getContentType());
        boolean image = IMAGES.contains(mime);
        boolean audio = mime.startsWith("audio/");
        boolean display = "1".equals(uploadDTO.getPublicImage());

        // 2. 按实际文件大小检查上限，再核对用途。头像等用途本身不授予公开权限。
        long limit;
        String defaultUsage;
        if (image) {
            limit = MAX_IMAGE_BYTES;
            defaultUsage = "IMAGE";
        } else if (audio) {
            limit = 128 * MIB;
            defaultUsage = "SONG";
        } else {
            limit = MAX_LYRIC_BYTES;
            defaultUsage = "LYRIC";
        }
        if (file.getSize() > limit) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "文件超过大小限制");
        }
        String usage = uploadDTO.getUsage() == null ? defaultUsage : uploadDTO.getUsage();
        boolean validUsage = image ? IMAGE_USAGES.contains(usage) : defaultUsage.equals(usage);
        if (!validUsage || (display && !image)) {
            throw new IllegalArgumentException("文件用途或公开标记不匹配");
        }

        // 3. 内容校验通过后才能交给存储层。音频只检查容器和帧，不提取标签。
        try (InputStream input = file.getInputStream()) {
            if (image) {
                byte[] compressed = imageProcessor.validateAndCompress(input, mime, file.getSize());
                String directory = display ? "public/images/" : "private/images/";
                return new ValidatedFile(file, extension, mime, usage, directory, compressed);
            }
            if (audio) {
                AudioFormatValidator.validate(input, extension, file.getSize());
            } else {
                checkLyric(input.readNBytes(MAX_LYRIC_BYTES + 1), extension);
            }
            String directory = audio ? "private/audio/" : "private/lyrics/";
            return new ValidatedFile(file, extension, mime, usage, directory, null);
        } catch (IOException | JacksonException ex) {
            throw new IllegalArgumentException("文件内容不合法");
        }
    }

    /**
     * 按扩展名确定标准类型，允许终端未指定类型、通用二进制和常见别名。
     *
     * @param extension 小写扩展名
     * @param declared 文件分段声明的类型，未指定或读取内嵌附件时可为空
     * @return 保存到文件库的标准类型
     */
    public String resolveMimeType(String extension, String declared) {
        // 1. 根据扩展名确定入库类型，拒绝不支持的文件格式。
        String mime = switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "flac" -> "audio/flac";
            case "aac" -> "audio/aac";
            case "ogg", "opus" -> "audio/ogg";
            case "m4a" -> "audio/mp4";
            case "txt", "lrc" -> "text/plain";
            case "json" -> "application/json";
            default -> throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        };

        // 2. 部分终端只提供通用类型，有明确声明时再核对类型和别名。
        if (declared == null || declared.isBlank()) {
            return mime;
        }
        String type = declared.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        boolean alias = switch (extension) {
            case "jpg", "jpeg" -> "image/jpg".equals(type);
            case "mp3" -> "audio/mp3".equals(type);
            case "wav" -> "audio/x-wav".equals(type) || "audio/wave".equals(type);
            case "flac" -> "audio/x-flac".equals(type);
            case "aac" -> "audio/x-aac".equals(type);
            case "ogg", "opus" -> "application/ogg".equals(type) || "audio/opus".equals(type);
            case "m4a" -> "audio/x-m4a".equals(type) || "audio/m4a".equals(type);
            case "lrc" -> "application/lrc".equals(type) || "text/lrc".equals(type);
            default -> false;
        };
        if (!mime.equals(type) && !"application/octet-stream".equals(type) && !alias) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        }
        return mime;
    }

    /**
     * 使用与上传 LRC 文件相同的规则识别音频内嵌歌词时间轴。
     *
     * @param text 歌词原文
     * @return 是否存在格式正确的行首时间戳
     */
    public boolean hasTimestamp(String text) {
        return TIMESTAMP.matcher(text).find();
    }

    /**
     * 严格解码 UTF-8，按歌词格式核对时间轴和文本。
     *
     * @param bytes 歌词原文
     * @param extension 歌词扩展名
     * @throws IOException 不是合法的 UTF-8
     */
    public void checkLyric(byte[] bytes, String extension) throws IOException {
        // 1. 允许开头的字节顺序标记，拒绝非法编码和非排版控制字符。
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        if (text.isBlank() || text.codePoints().anyMatch(c -> Character.isISOControl(c)
                && c != '\n' && c != '\r' && c != '\t')) {
            throw new IllegalArgumentException("歌词内容不合法");
        }

        // 2. 纯文本不要求时间轴，LRC 和 JSON 分别检查时间标记和歌词行。
        if ("lrc".equals(extension) && !hasTimestamp(text)) {
            throw new IllegalArgumentException("缺少歌词时间轴");
        }
        if ("json".equals(extension)) {
            JsonNode lines = jsonMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(text);
            if (!lines.isArray() || lines.isEmpty()) {
                throw new IllegalArgumentException("歌词列表不能为空");
            }
            for (JsonNode line : lines) {
                JsonNode time = line.path("time");
                if (!time.isNumber() || !Double.isFinite(time.asDouble()) || time.asDouble() < 0
                        || !line.path("text").isString()) {
                    throw new IllegalArgumentException("歌词行不合法");
                }
            }
        }
    }
}
