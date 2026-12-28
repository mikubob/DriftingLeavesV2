package com.xuan.mapper.media;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.media.BlogMusic;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 曲目 Mapper。
 */
@Mapper
public interface MusicMapper extends BaseMapper<BlogMusic> {

    /**
     * 按提交顺序一次更新全部曲目。
     *
     * @param musicIds 校验后的完整 ID 列表
     */
    void updateMusicOrder(@Param("musicIds") List<Long> musicIds);
}
