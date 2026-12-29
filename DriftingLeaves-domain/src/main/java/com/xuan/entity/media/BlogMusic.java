package com.xuan.entity.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 管理播放列表中的音频、封面、歌词和展示顺序。
 * 是否有歌词由lyric_url判断。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("blog_music")
public class BlogMusic extends BaseEntity {

    /**
     * 主键，音乐 ID
     */
    @TableId(value = "music_id", type = IdType.AUTO)
    private Long musicId;

    /**
     * 音乐标题
     */
    private String title;

    /**
     * 歌手或作者
     */
    private String artist;

    /**
     * 专辑名称
     */
    private String album;

    /**
     * 时长，单位秒；未知为NULL
     */
    private Long durationSeconds;

    /**
     * 封面URL
     */
    private String coverUrl;

    /**
     * 音频URL；应用校验协议与文件访问权限
     */
    private String audioUrl;

    /**
     * 站内音频文件 ID，外链为NULL
     */
    private Long audioFileId;

    /**
     * 歌词URL；无歌词为NULL
     */
    private String lyricUrl;

    /**
     * lrc、json或txt；无歌词为NULL
     */
    private String lyricType;

    /**
     * 人工覆盖或主动清空的字段白名单数组，如["TITLE","COVER"]
     */
    private String overrideFields;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    private Integer status;
}
