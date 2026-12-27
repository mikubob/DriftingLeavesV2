package com.xuan.vo.media;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 文件详情视图类 - 返回文件基本信息和最近一次音频解析结果。
 * 在 {@code FileVO} 的基础上补充音频信息，查询详情时不触发解析。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FileDetailVO extends FileVO {

    /**
     * 最近一次音频解析结果，非音频文件或尚未解析时为空
     */
    private AudioMetadataVO metadata;
}
