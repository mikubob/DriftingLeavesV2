package com.xuan.vo.media;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 曲库保存的生效值和手动覆盖项。
 */
@Data
public class AdminTrackVO {

    /**
     * 曲目 ID
     */
    private Long musicId;

    /**
     * 关联的音频文件 ID，外链音频可为空
     */
    private Long audioFileId;

    /**
     * 生效曲名
     */
    private String title;

    /**
     * 歌手名称，未设置时为空
     */
    private String artist;

    /**
     * 专辑名称，未设置时为空
     */
    private String album;

    /**
     * 时长秒数，未知时为空
     */
    private Long durationSeconds;

    /**
     * 封面地址，未设置时为空
     */
    private String coverUrl;

    /**
     * 播放使用的音频地址
     */
    private String audioUrl;

    /**
     * 歌词地址，无歌词时为空
     */
    private String lyricUrl;

    /**
     * 歌词格式，支持 lrc、json、txt，无歌词时为空
     */
    private String lyricType;

    /**
     * 手动覆盖的元数据字段，无覆盖时返回空列表
     */
    private List<String> overrideFields;

    /**
     * 曲目展示顺序
     */
    private Integer sortOrder;

    /**
     * 显示状态，0 隐藏，1 展示
     */
    private Integer status;

    /**
     * 曲目创建时间
     */
    private LocalDateTime createTime;

    /**
     * 曲目最后更新时间
     */
    private LocalDateTime updateTime;
}
