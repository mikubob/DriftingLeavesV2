package com.xuan.model.media;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 校验后的派生附件。
 */
@Getter
@AllArgsConstructor
public final class AudioAttachment {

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
