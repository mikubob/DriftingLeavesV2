package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigInteger;
import java.time.LocalDateTime;

/**
 * 保存音频文件最近一次解析得到的曲名、歌手和专辑等信息。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@TableName("blog_audio_metadata")
public class BlogAudioMetadata {

    /**
     * 主键，原始音频文件 ID，关联blog_file.file_id
     */
    @TableId(value = "audio_file_id", type = IdType.INPUT)
    private Long audioFileId;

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
     * 解析得到的音频时长，单位毫秒
     */
    private BigInteger durationMs;

    /**
     * 自动提取的内嵌封面文件 ID，关联blog_file.file_id
     */
    private Long coverFileId;

    /**
     * 自动提取的内嵌歌词文件 ID，关联blog_file.file_id
     */
    private Long lyricFileId;

    /**
     * 内嵌歌词格式：lrc、json或txt
     */
    private String lyricType;

    /**
     * 解析状态：READY/PARTIAL/EMPTY/UNSUPPORTED/FAILED
     */
    private String parseStatus;

    /**
     * 解析器及规则版本
     */
    private String parserVersion;

    /**
     * 可安全展示的解析失败分类码
     */
    private String errorCode;

    /**
     * 最近解析时间（数据库本地时间）
     */
    private LocalDateTime parsedAt;
}
