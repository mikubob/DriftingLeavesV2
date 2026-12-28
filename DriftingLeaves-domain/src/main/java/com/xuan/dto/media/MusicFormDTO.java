package com.xuan.dto.media;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 曲目表单保留实际出现的字段，便于区分未修改和主动清空。
 */
@Getter
public class MusicFormDTO {

    private static final Set<String> OVERRIDE_FIELDS = Set.of("TITLE", "ARTIST", "ALBUM", "DURATION", "COVER", "LYRIC");

    /**
     * 只在对应 setter 被调用时登记字段名，显式传入 null 也算提交。
     */
    @JsonIgnore
    private final Set<String> suppliedFields = new HashSet<>();

    /**
     * 曲名，合并元数据后必须非空
     */
    @Size(max = 200)
    private String title;

    /**
     * 歌手名称，手动覆盖时可清空
     */
    @Size(max = 200)
    private String artist;

    /**
     * 专辑名称，手动覆盖时可清空
     */
    @Size(max = 200)
    private String album;

    /**
     * 时长秒数，未知时可为空
     */
    @Min(0)
    @Max(4294967295L)
    private Long durationSeconds;

    /**
     * 封面地址，可手动清空
     */
    @Size(max = 2048)
    private String coverUrl;

    /**
     * 本次保存的音频地址
     */
    @NotBlank
    @Size(max = 2048)
    @Setter
    private String audioUrl;

    /**
     * 歌词地址，和歌词格式一起提交或省略
     */
    @Size(max = 2048)
    private String lyricUrl;

    /**
     * 歌词格式，支持 lrc、json、txt
     */
    @Pattern(regexp = "lrc|json|txt")
    private String lyricType;

    /**
     * 手动覆盖的字段，编辑时省略沿用原列表，空数组取消覆盖
     */
    @Size(max = 6)
    private List<String> overrideFields;

    /**
     * 曲目展示顺序
     */
    @NotNull
    @Setter
    private Integer sortOrder;

    /**
     * 展示状态，0 隐藏，1 展示
     */
    @NotNull
    @Min(0)
    @Max(1)
    @Setter
    private Integer status;

    /**
     * 记录提交的曲名，合并音频默认值后再检查最终曲名是否为空。
     *
     * @param title 曲名
     */
    public void setTitle(String title) {
        this.title = title;
        suppliedFields.add("title");
    }

    /**
     * 修改手填歌手，省略时沿用原值。
     *
     * @param artist 歌手
     */
    public void setArtist(String artist) {
        this.artist = artist;
        suppliedFields.add("artist");
    }

    /**
     * 修改手填专辑，允许传 null 清空。
     *
     * @param album 专辑
     */
    public void setAlbum(String album) {
        this.album = album;
        suppliedFields.add("album");
    }

    /**
     * 记录提交的时长，区分清空时长和设置为 0 秒。
     *
     * @param durationSeconds 时长秒数
     */
    public void setDurationSeconds(Long durationSeconds) {
        this.durationSeconds = durationSeconds;
        suppliedFields.add("durationSeconds");
    }

    /**
     * 记录手动封面，空值与省略字段分别处理。
     *
     * @param coverUrl 封面地址
     */
    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
        suppliedFields.add("coverUrl");
    }

    /**
     * 记录歌词地址，保存时检查是否也提交了歌词格式。
     *
     * @param lyricUrl 歌词地址
     */
    public void setLyricUrl(String lyricUrl) {
        this.lyricUrl = lyricUrl;
        suppliedFields.add("lyricUrl");
    }

    /**
     * 记录歌词格式，清空时必须同时清空地址。
     *
     * @param lyricType 歌词格式
     */
    public void setLyricType(String lyricType) {
        this.lyricType = lyricType;
        suppliedFields.add("lyricType");
    }

    /**
     * 校验手动覆盖的字段名，空数组表示恢复本站音频的默认值。
     *
     * @param overrideFields 手动覆盖字段
     */
    public void setOverrideFields(List<String> overrideFields) {
        if (overrideFields == null || overrideFields.contains(null)
                || new HashSet<>(overrideFields).size() != overrideFields.size()
                || !OVERRIDE_FIELDS.containsAll(overrideFields)) {
            throw new IllegalArgumentException("请提交有效的手动覆盖字段");
        }
        this.overrideFields = List.copyOf(overrideFields);
    }
}
