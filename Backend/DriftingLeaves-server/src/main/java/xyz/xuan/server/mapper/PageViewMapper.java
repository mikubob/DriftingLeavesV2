package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.PageViewQueryDTO;
import xyz.xuan.pojo.dto.admin.StatisticsQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleReader;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.pojo.vo.admin.PageViewVO;
import xyz.xuan.pojo.vo.admin.StatisticsVO;

import java.util.List;

/**
 * 页面访问记录与分站统计映射
 */
public interface PageViewMapper extends BaseMapper<PageView> {

    /**
     * 查询区间内的访问次数和独立访客数
     *
     * @param query 站点和时间范围
     * @return 区间总量
     */
    StatisticsVO selectTotals(@Param("query") StatisticsQueryDTO query);

    /**
     * 按访问日期统计访问量
     *
     * @param query 站点和时间范围
     * @return 每日趋势
     */
    List<StatisticsVO.Daily> selectTrend(@Param("query") StatisticsQueryDTO query);

    /**
     * 按访问时的地区统计访问量
     *
     * @param query 站点和时间范围
     * @return 地区分布
     */
    List<StatisticsVO.Region> selectRegions(@Param("query") StatisticsQueryDTO query);

    /**
     * 按来源域名统计访问量
     *
     * @param query 站点和时间范围
     * @return 来源分布
     */
    List<StatisticsVO.Referrer> selectReferrers(@Param("query") StatisticsQueryDTO query);

    /**
     * 按实际打开次数查询可见的文章排行
     *
     * @param query  站点和时间范围
     * @param reader 文章阅读范围
     * @return 文章排行
     */
    List<StatisticsVO.ArticleRank> selectArticleRanking(@Param("query") StatisticsQueryDTO query,
                                                       @Param("reader") ArticleReader reader);

    /**
     * 按访问时间和 ID 倒序查询，隐藏无权查看的文章关联
     *
     * @param page   分页参数
     * @param query  访问筛选条件
     * @param reader 文章阅读范围
     * @return 访问记录分页结果
     */
    Page<PageViewVO> selectPageViewPage(Page<PageViewVO> page, @Param("query") PageViewQueryDTO query,
                                        @Param("reader") ArticleReader reader);
}
