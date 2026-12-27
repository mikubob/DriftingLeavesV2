package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 背景音乐实体类 - 管理播放列表中的音频、封面、歌词和展示顺序。
 * 对应数据库表 {@code blog_music}。是否有歌词由lyric_url判断。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_music")
public class BlogMusic extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，音乐ID
     */
    @TableId(value = "music_id", type = IdType.AUTO)
    private Long musicId;

    /**
     * 音乐标题
     */
    @TableField("title")
    private String title;

    /**
     * 歌手或作者
     */
    @TableField("artist")
    private String artist;

    /**
     * 专辑名称
     */
    @TableField("album")
    private String album;

    /**
     * 时长，单位秒；未知为NULL
     */
    @TableField("duration_seconds")
    private Long durationSeconds;

    /**
     * 封面URL
     */
    @TableField("cover_url")
    private String coverUrl;

    /**
     * 音频URL；应用校验协议与文件访问权限
     */
    @TableField("audio_url")
    private String audioUrl;

    /**
     * 站内音频文件ID，外链为NULL
     */
    @TableField("audio_file_id")
    private Long audioFileId;

    /**
     * 歌词URL；无歌词为NULL
     */
    @TableField("lyric_url")
    private String lyricUrl;

    /**
     * lrc、json或txt；无歌词为NULL
     */
    @TableField("lyric_type")
    private String lyricType;

    /**
     * 人工覆盖或主动清空的字段白名单数组，如["TITLE","COVER"]
     */
    @TableField("override_fields")
    private String overrideFields;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    @TableField("status")
    private Integer status;
}
