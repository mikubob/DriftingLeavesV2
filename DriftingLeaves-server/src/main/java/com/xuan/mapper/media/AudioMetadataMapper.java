package com.xuan.mapper.media;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.media.BlogAudioMetadata;
import org.apache.ibatis.annotations.Mapper;

/**
 * 按原始音频文件 ID 读取最近一次解析结果。
 */
@Mapper
public interface AudioMetadataMapper extends BaseMapper<BlogAudioMetadata> {
}
