package com.xuan.vo.media;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigInteger;
import java.time.LocalDateTime;

/**
 * <p>
 * 音频元数据视图类 - 返回音频文件最近一次解析得到的标签、时长和派生附件。
 * 对应 {@code BlogAudioMetadata}，仅返回当前账号可查看的封面和歌词信息。
 * </p>
 */
@Data
public class AudioMetadataVO {

    /**
     * 原始音频文件ID，关联blog_file.file_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long audioFileId;

    /**
     * 解析状态，READY成功、PARTIAL部分成功、EMPTY无标签、UNSUPPORTED不支持、FAILED失败
     */
    private String parseStatus;

    /**
     * 音频解析器及规则版本
     */
    private String parserVersion;

    /**
     * 最近一次音频解析时间
     */
    private LocalDateTime parsedAt;

    /**
     * 可安全展示的解析失败分类码
     */
    private String errorCode;

    /**
     * 内嵌曲目标题
     */
    private String title;

    /**
     * 内嵌歌手或作者
     */
    private String artist;

    /**
     * 内嵌专辑名称
     */
    private String album;

    /**
     * 音频时长，单位秒，由毫秒数换算后舍去不足一秒的部分
     */
    private BigInteger durationSeconds;

    /**
     * 音频时长，单位毫秒
     */
    private BigInteger durationMs;

    /**
     * 内嵌封面文件ID，关联blog_file.file_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long coverFileId;

    /**
     * 封面访问路径，读取时核验公开曲目引用
     */
    private String coverUrl;

    /**
     * 内嵌歌词文件ID，关联blog_file.file_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long lyricFileId;

    /**
     * 歌词访问路径，读取时核验公开曲目引用
     */
    private String lyricUrl;

    /**
     * 内嵌歌词格式，lrc、json或txt
     */
    private String lyricType;
}
