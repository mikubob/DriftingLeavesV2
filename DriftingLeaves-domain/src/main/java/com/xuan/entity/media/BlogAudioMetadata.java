package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigInteger;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 音频元数据实体类 - 保存音频文件最近一次解析得到的曲名、歌手和专辑等信息。
 * 对应数据库表 {@code blog_audio_metadata}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_audio_metadata")
public class BlogAudioMetadata implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，原始音频文件ID，关联blog_file.file_id
     */
    @TableId(value = "audio_file_id", type = IdType.INPUT)
    private Long audioFileId;

    /**
     * 内嵌曲目标题
     */
    @TableField("title")
    private String title;

    /**
     * 内嵌歌手或作者
     */
    @TableField("artist")
    private String artist;

    /**
     * 内嵌专辑名称
     */
    @TableField("album")
    private String album;

    /**
     * 解析得到的音频时长，单位毫秒
     */
    @TableField("duration_ms")
    private BigInteger durationMs;

    /**
     * 自动提取的内嵌封面文件ID，关联blog_file.file_id
     */
    @TableField("cover_file_id")
    private Long coverFileId;

    /**
     * 自动提取的内嵌歌词文件ID，关联blog_file.file_id
     */
    @TableField("lyric_file_id")
    private Long lyricFileId;

    /**
     * 内嵌歌词格式：lrc、json或txt
     */
    @TableField("lyric_type")
    private String lyricType;

    /**
     * 解析状态：READY/PARTIAL/EMPTY/UNSUPPORTED/FAILED
     */
    @TableField("parse_status")
    private String parseStatus;

    /**
     * 解析器及规则版本
     */
    @TableField("parser_version")
    private String parserVersion;

    /**
     * 可安全展示的解析失败分类码
     */
    @TableField("error_code")
    private String errorCode;

    /**
     * 最近解析时间（数据库本地时间）
     */
    @TableField("parsed_at")
    private LocalDateTime parsedAt;
}
