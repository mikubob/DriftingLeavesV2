package com.xuan.validator.media;

import com.xuan.dto.media.FileUploadDTO;
import com.xuan.entity.media.BlogFile;
import com.xuan.properties.StorageProperties;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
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
    private static final int MAX_PIXELS = 24_000_000;

    private final StorageProperties storageProperties;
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
     * 通过校验的上传内容。音频保留原始文件流，只有压缩后更小的图片需要替换内容。
     */
    @Getter
    @AllArgsConstructor
    public static class ValidatedFile {

        /**
         * 原始上传文件
         */
        private final MultipartFile file;

        /**
         * 规范化扩展名
         */
        private final String extension;

        /**
         * 服务端确定的 MIME 类型
         */
        private final String mimeType;

        /**
         * 已核对的用途
         */
        private final String usage;

        /**
         * 存储目录
         */
        private final String directory;

        /**
         * 压缩图片，保留原文件时为空
         */
        private final byte[] compressed;

        /**
         * 计算文件入库时记录的大小。
         *
         * @return 实际需要存储的字节数
         */
        public long getSizeBytes() {
            return compressed == null ? file.getSize() : compressed.length;
        }

        /**
         * 优先读取压缩后的图片，其他文件读取原始内容。
         *
         * @return 可交给存储层的文件流，由调用方关闭
         * @throws IOException 无法重新打开上传文件
         */
        public InputStream openStream() throws IOException {
            return compressed == null ? file.getInputStream() : new ByteArrayInputStream(compressed);
        }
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
            limit = 10 * MIB;
            defaultUsage = "IMAGE";
        } else if (audio) {
            limit = 128 * MIB;
            defaultUsage = "SONG";
        } else {
            limit = MIB;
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
                byte[] compressed = checkImage(input, mime, file.getSize());
                String directory = display ? "public/images/" : "private/images/";
                return new ValidatedFile(file, extension, mime, usage, directory, compressed);
            }
            if (audio) {
                AudioFormatValidator.validate(input, extension, file.getSize());
            } else {
                checkLyric(input.readNBytes(MIB + 1), extension);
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
     * @param declared 文件分段声明的类型
     * @return 保存到文件库的标准类型
     */
    private String resolveMimeType(String extension, String declared) {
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
     * 依据内嵌封面的实际内容确定类型，复用上传图片的解码和大小限制。
     *
     * @param bytes 标签中的图片
     * @return 校验后的封面及写入格式
     * @throws IOException 图片无法解码
     */
    public Attachment cover(byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > 10 * MIB) {
            throw new IllegalArgumentException("封面大小不合法");
        }
        String extension = switch (bytes[0] & 255) {
            case 137 -> "png";
            case 255 -> "jpg";
            case 82 -> "webp";
            default -> throw new IllegalArgumentException("封面类型不支持");
        };
        String mime = resolveMimeType(extension, null);
        byte[] compressed = checkImage(new ByteArrayInputStream(bytes), mime, bytes.length);
        return new Attachment(extension, mime, compressed == null ? bytes : compressed);
    }

    /**
     * 内嵌歌词先识别时间轴和 JSON 行，再按对应上传格式检查。
     *
     * @param text 标签中的歌词
     * @return 可写入受限分区的 UTF-8 歌词
     * @throws IOException 歌词编码无效
     */
    public Attachment lyric(String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MIB) {
            throw new IllegalArgumentException("歌词过大");
        }
        String extension = "txt";
        if (TIMESTAMP.matcher(text).find()) {
            extension = "lrc";
        } else if (text.matches("(?s)\\s*\\[\\s*\\{.*")) {
            extension = "json";
        }
        checkLyric(bytes, extension);
        return new Attachment(extension, resolveMimeType(extension, null), bytes);
    }

    /**
     * 校验后的派生附件。
     */
    @Getter
    @AllArgsConstructor
    public static class Attachment {

        /**
         * 存储扩展名
         */
        private final String extension;

        /**
         * 校验后的媒体类型
         */
        private final String mimeType;

        /**
         * 实际写入内容
         */
        private final byte[] bytes;
    }

    /**
     * 先限制解码像素数，再完整读取图片。压缩不改变文件格式和尺寸。
     *
     * @param input 图片内容流
     * @param mime 预期图片类型
     * @param size 上传字节数
     * @return 更小的压缩版本，保留原图时为空
     * @throws IOException 图片无法读取
     */
    private byte[] checkImage(InputStream input, String mime, long size) throws IOException {
        try (MemoryCacheImageInputStream stream = new MemoryCacheImageInputStream(input)) {
            // 1. 先检查图片格式和像素总数，再分配解码所需的内存。
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("无法识别图片");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                String format = mime.substring("image/".length());
                if (!format.equalsIgnoreCase(reader.getFormatName())
                        || (long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new IllegalArgumentException("图片格式或尺寸不合法");
                }

                // 2. 解码器可能在数据损坏时只给出警告，这类图片也不能入库。
                reader.addIIOReadWarningListener((source, warning) -> {
                    throw new IllegalArgumentException("图片数据损坏");
                });
                BufferedImage image = reader.read(0);

                // 3. WebP 保留原文件，其他图片仅在压缩后更小时替换。
                if (storageProperties.isCompressImages() && !"webp".equals(format)) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    if (ImageIO.write(image, format, output) && output.size() < size) {
                        return output.toByteArray();
                    }
                }
                return null;
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("图片内容不合法");
        }
    }

    /**
     * 严格解码 UTF-8，按歌词格式核对时间轴和文本。
     *
     * @param bytes 歌词原文
     * @param extension 歌词扩展名
     * @throws IOException 不是合法的 UTF-8
     */
    private void checkLyric(byte[] bytes, String extension) throws IOException {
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
        if ("lrc".equals(extension) && !TIMESTAMP.matcher(text).find()) {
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
