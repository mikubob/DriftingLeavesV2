package com.xuan.model.media;

import com.xuan.entity.media.BlogAudioMetadata;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 音频标签读取结果，内嵌附件通过校验后才能存入文件库。
 */
@Getter
@RequiredArgsConstructor
public final class AudioTags {

    /** 曲目信息、时长和解析状态，读取失败时仅包含状态和错误分类。 */
    private final BlogAudioMetadata metadata;

    /** 标签中的原始封面，未提供或读取失败时为空。 */
    private final byte[] cover;

    /** 未校验格式的内嵌歌词，未提供或读取失败时为空。 */
    private final String lyric;
}
