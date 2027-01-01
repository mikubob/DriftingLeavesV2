package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.dto.admin.PageViewQueryDTO;
import xyz.xuan.pojo.dto.admin.StatisticsQueryDTO;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.vo.admin.PageViewVO;
import xyz.xuan.pojo.vo.admin.StatisticsVO;

import java.time.LocalDateTime;

/**
 * 页面访问记录服务
 */
public interface PageViewService extends IService<PageView> {

    /**
     * 记录一次普通页面访问或文章阅读
     *
     * @param pageViewDTO 页面访问参数
     * @param articleId   服务端确认的文章 ID，普通页面为空
     */
    void recordPageView(PageViewDTO pageViewDTO, Long articleId);

    /**
     * 查询分站概览、趋势、分布和文章排行
     *
     * @param statisticsQueryDTO 站点和时间范围
     * @return 分站访问统计
     */
    StatisticsVO getStatistics(StatisticsQueryDTO statisticsQueryDTO);

    /**
     * 分页查询访问记录
     *
     * @param pageQuery        分页参数
     * @param pageViewQueryDTO 访问筛选条件
     * @return 访问明细分页结果
     */
    PageResult<PageViewVO> getPageViewPage(PageQuery pageQuery, PageViewQueryDTO pageViewQueryDTO);

    /**
     * 清理指定站点的历史访问明细
     *
     * @param site   访问站点
     * @param cutoff 截止时间，不包含
     */
    void clearPageViews(SiteEnum site, LocalDateTime cutoff);
}
