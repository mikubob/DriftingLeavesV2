package com.xuan.handler;

import com.xuan.config.properties.StorageProperties;
import com.xuan.dto.FileUploadDTO;
import com.xuan.model.media.AudioAttachment;
import com.xuan.model.media.ValidatedFile;
import com.xuan.utils.AudioUtil;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 核对文件名、用途和内容，确定存储分区及实际保存的字节数。
 */
@Component
@RequiredArgsConstructor
public class FileUploadHandler {

    private static final Set<String> IMAGE_USAGES = Set.of("IMAGE", "ARTICLE_COVER", "ARTICLE_IMAGE",
            "MUSIC_COVER", "AVATAR", "LINK_AVATAR", "EXPERIENCE_LOGO", "ICON");
    private static final Pattern TIMESTAMP = Pattern.compile("(?m)^\\h*\\[[0-9]{1,6}:[0-5][0-9](?:\\.[0-9]{1,3})?]");
    private static final int MIB = 1024 * 1024;

    /**
     * 上传图片和音频封面的最大原始字节数。
     */
    private static final int MAX_IMAGE_BYTES = 10 * MIB;

    /**
     * 单个歌词文件或音频内嵌歌词的最大 UTF-8 字节数。
     */
    private static final int MAX_LYRIC_BYTES = MIB;

    private static final int MAX_PIXELS = 24_000_000;

    private final StorageProperties storageProperties;
    private final JsonMapper jsonMapper;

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
        boolean image = mime.startsWith("image/");
        boolean audio = mime.startsWith("audio/");
        boolean display = "1".equals(uploadDTO.getPublicImage());

        // 2. 按实际文件大小检查上限，再核对用途。头像等用途本身不授予公开权限。
        long limit = image ? MAX_IMAGE_BYTES : audio ? 128 * MIB : MAX_LYRIC_BYTES;
        String defaultUsage = image ? "IMAGE" : audio ? "SONG" : "LYRIC";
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
                byte[] compressed = validateAndCompress(input, mime, file.getSize());
                String directory = display ? "public/images/" : "private/images/";
                long sizeBytes = compressed == null ? file.getSize() : compressed.length;
                return new ValidatedFile(sizeBytes, extension, mime, usage, directory, compressed);
            }
            if (audio) {
                AudioUtil.checkFormat(input, extension, file.getSize());
            } else {
                ByteBuffer bytes = ByteBuffer.wrap(input.readNBytes(MAX_LYRIC_BYTES + 1));
                checkLyric(StandardCharsets.UTF_8.newDecoder().decode(bytes).toString(), extension);
            }
            String directory = audio ? "private/audio/" : "private/lyrics/";
            return new ValidatedFile(file.getSize(), extension, mime, usage, directory, null);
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
    private String resolveMimeType(String extension, String declared) {
        // 1. 首项为入库类型，后续是不同终端使用的别名。
        List<String> types = switch (extension) {
            case "jpg", "jpeg" -> List.of("image/jpeg", "image/jpg");
            case "png" -> List.of("image/png");
            case "webp" -> List.of("image/webp");
            case "mp3" -> List.of("audio/mpeg", "audio/mp3");
            case "wav" -> List.of("audio/wav", "audio/x-wav", "audio/wave");
            case "flac" -> List.of("audio/flac", "audio/x-flac");
            case "aac" -> List.of("audio/aac", "audio/x-aac");
            case "ogg", "opus" -> List.of("audio/ogg", "application/ogg", "audio/opus");
            case "m4a" -> List.of("audio/mp4", "audio/x-m4a", "audio/m4a");
            case "txt" -> List.of("text/plain");
            case "lrc" -> List.of("text/plain", "application/lrc", "text/lrc");
            case "json" -> List.of("application/json");
            default -> throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        };
        // 2. 未声明或只声明通用二进制类型时，以后续内容校验为准。
        if (declared != null && !declared.isBlank()) {
            String type = declared.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
            if (!types.contains(type) && !"application/octet-stream".equals(type)) {
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
            }
        }
        return types.getFirst();
    }

    /**
     * 上传按扩展名校验，内嵌歌词从内容判断格式。
     *
     * @param text 歌词原文
     * @param extension 上传扩展名，内嵌歌词传空
     * @return 校验后的歌词格式
     */
    private String checkLyric(String text, String extension) {
        // 1. 允许开头的字节顺序标记，拒绝非排版控制字符。
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        if (text.isBlank() || text.codePoints().anyMatch(c -> Character.isISOControl(c)
                && c != '\n' && c != '\r' && c != '\t')) {
            throw new IllegalArgumentException("歌词内容不合法");
        }

        // 2. 内嵌歌词优先识别时间轴，其次识别 JSON 数组。
        if ("lrc".equals(extension) && !TIMESTAMP.matcher(text).find()) {
            throw new IllegalArgumentException("缺少歌词时间轴");
        }
        if (extension == null) {
            if (TIMESTAMP.matcher(text).find()) {
                return "lrc";
            }
            extension = text.matches("(?s)\\s*\\[\\s*\\{.*") ? "json" : "txt";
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
        return extension;
    }

    /**
     * 依据内嵌封面的实际内容确定类型，复用上传图片的解码和大小限制。
     *
     * @param bytes 标签中的图片
     * @return 校验后的封面及写入格式
     * @throws IOException 图片无法解码
     */
    public AudioAttachment validateCover(byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("封面大小不合法");
        }
        String extension = switch (bytes[0] & 255) {
            case 137 -> "png";
            case 255 -> "jpg";
            case 82 -> "webp";
            default -> throw new IllegalArgumentException("封面类型不支持");
        };
        String mime = resolveMimeType(extension, null);
        byte[] compressed = validateAndCompress(new ByteArrayInputStream(bytes), mime, bytes.length);
        return new AudioAttachment(extension, mime, compressed == null ? bytes : compressed);
    }

    /**
     * 内嵌歌词先识别时间轴和 JSON 行，再按对应上传格式检查。
     *
     * @param text 标签中的歌词
     * @return 可写入受限分区的 UTF-8 歌词
     */
    public AudioAttachment validateLyric(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_LYRIC_BYTES) {
            throw new IllegalArgumentException("歌词过大");
        }
        String extension = checkLyric(text, null);
        return new AudioAttachment(extension, resolveMimeType(extension, null), bytes);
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
    private byte[] validateAndCompress(InputStream input, String mime, long size) throws IOException {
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
}
