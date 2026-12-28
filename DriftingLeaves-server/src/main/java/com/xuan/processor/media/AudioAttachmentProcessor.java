package com.xuan.processor.media;

import com.xuan.model.media.AudioAttachment;
import com.xuan.validator.media.FileUploadValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 从音频标签生成封面和歌词附件，与直接上传的文件共用大小、格式和内容校验规则。
 */
@Component
@RequiredArgsConstructor
public class AudioAttachmentProcessor {

    private final ImageProcessor imageProcessor;
    private final FileUploadValidator fileUploadValidator;

    /**
     * 依据内嵌封面的实际内容确定类型，复用上传图片的解码和大小限制。
     *
     * @param bytes 标签中的图片
     * @return 校验后的封面及写入格式
     * @throws IOException 图片无法解码
     */
    public AudioAttachment cover(byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > FileUploadValidator.MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("封面大小不合法");
        }
        String extension = switch (bytes[0] & 255) {
            case 137 -> "png";
            case 255 -> "jpg";
            case 82 -> "webp";
            default -> throw new IllegalArgumentException("封面类型不支持");
        };
        String mime = fileUploadValidator.resolveMimeType(extension, null);
        byte[] compressed = imageProcessor.validateAndCompress(new ByteArrayInputStream(bytes), mime, bytes.length);
        return new AudioAttachment(extension, mime, compressed == null ? bytes : compressed);
    }

    /**
     * 内嵌歌词先识别时间轴和 JSON 行，再按对应上传格式检查。
     *
     * @param text 标签中的歌词
     * @return 可写入受限分区的 UTF-8 歌词
     * @throws IOException 歌词编码无效
     */
    public AudioAttachment lyric(String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > FileUploadValidator.MAX_LYRIC_BYTES) {
            throw new IllegalArgumentException("歌词过大");
        }
        String extension = "txt";
        if (fileUploadValidator.hasTimestamp(text)) {
            extension = "lrc";
        } else if (text.matches("(?s)\\s*\\[\\s*\\{.*")) {
            extension = "json";
        }
        fileUploadValidator.checkLyric(bytes, extension);
        return new AudioAttachment(extension, fileUploadValidator.resolveMimeType(extension, null), bytes);
    }
}
