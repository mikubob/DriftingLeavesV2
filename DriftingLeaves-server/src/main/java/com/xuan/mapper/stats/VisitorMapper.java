package com.xuan.mapper.stats;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.stats.VisitorQueryDTO;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.vo.stats.VisitorVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客 Mapper。
 */
@Mapper
public interface VisitorMapper extends BaseMapper<BlogVisitor> {

    /**
     * 按指纹新增或更新访客，保留首次访问时间及原封禁地址。
     *
     * @param visitor 本次访问资料
     */
    void saveVisit(BlogVisitor visitor);

    /**
     * 按同一时刻筛选有效封禁，统计每位访客仍保留的明细数。
     *
     * @param page 分页参数
     * @param visitorQueryDTO 访客及地域筛选条件
     * @param now 判断是否到期的本地时间
     * @return 当前页访客
     */
    List<VisitorVO> selectVisitors(Page<VisitorVO> page,
                                   @Param("visitorQueryDTO") VisitorQueryDTO visitorQueryDTO,
                                   @Param("now") LocalDateTime now);
}
