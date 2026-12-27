package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件库记录 Mapper，供文件查询、上传和头像引用核验使用。
 */
@Mapper
public interface FileMapper extends BaseMapper<BlogFile> {
}
