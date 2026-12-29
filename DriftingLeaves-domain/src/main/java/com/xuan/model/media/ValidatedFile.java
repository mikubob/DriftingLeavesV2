package com.xuan.model.media;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 上传校验结果，原始文件由上传服务按需打开，只有压缩后更小的图片才携带替换内容。
 */
@Getter
@AllArgsConstructor
public final class ValidatedFile {

    /**
     * 实际需要存储的字节数
     */
    private final long sizeBytes;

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
}
