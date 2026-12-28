package com.xuan.service.stats;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.stats.PageViewQueryDTO;
import com.xuan.vo.stats.ViewVO;

import java.util.List;

/**
 * 管理端浏览明细服务。
 */
public interface IPageViewService {

    /**
     * 按全站查询权限分页读取浏览明细。
     *
     * @param pageViewQueryDTO 浏览明细筛选和分页参数
     * @return 最新访问在前，无匹配时返回空页
     */
    IPage<ViewVO> pageViews(PageViewQueryDTO pageViewQueryDTO);

    /**
     * 删除整批浏览明细，不扣减文章阅读量。
     *
     * @param pageViewIds 互不重复的浏览明细 ID 列表
     */
    void batchDeletePageViews(List<Long> pageViewIds);
}
