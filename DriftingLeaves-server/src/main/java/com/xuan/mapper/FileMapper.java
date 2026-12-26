package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件元数据 Mapper，保存头像前核对站内展示图。
 */
@Mapper
public interface FileMapper extends BaseMapper<BlogFile> {
}
