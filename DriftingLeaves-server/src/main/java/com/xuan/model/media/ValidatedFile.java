package com.xuan.model.media;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 通过校验的上传内容。音频保留原始文件流，只有压缩后更小的图片需要替换内容。
 */
@Getter
@AllArgsConstructor
public final class ValidatedFile {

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
