package com.xuan.model.media;

import com.xuan.entity.media.BlogAudioMetadata;
import com.xuan.entity.media.BlogFile;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 待登记的解析结果，事务失败时由调用方回收新文件。
 */
@Getter
@AllArgsConstructor
public final class ParsedAudio {

    /**
     * 最近解析得到的默认值
     */
    private final BlogAudioMetadata metadata;

    /**
     * 本次已写入存储的封面和歌词
     */
    private final List<BlogFile> attachments;
}
