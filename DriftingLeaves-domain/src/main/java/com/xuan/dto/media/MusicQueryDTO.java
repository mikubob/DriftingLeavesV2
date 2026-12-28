package com.xuan.dto.media;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按曲目 ID、标题、歌手、专辑或展示状态查曲库。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MusicQueryDTO extends KeywordPageQueryDTO {

    /**
     * 精确查询的曲目 ID
     */
    private Long id;

    /**
     * 展示状态，0 隐藏，1 展示
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
