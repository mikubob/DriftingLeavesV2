package com.xuan.mapper.stats;

import com.xuan.model.stats.StatsRange;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.TrendVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 跨表汇总访问、访客和内容数据。
 */
@Mapper
public interface StatisticsMapper {

    /**
     * 只筛选访问指标，文章、评论和留言始终按全站统计。
     *
     * @param range 选区和站点
     * @return 全站内容和所选范围的访问计数
     */
    OverviewVO selectOverview(@Param("range") StatsRange range);

    /**
     * 逐个 UTC 周期统计浏览量、去重访客和新增访客，累计数由服务层按时间顺序计算。
     *
     * @param range 选区和站点
     * @param periods 按时间升序且裁剪到选区的非空周期列表
     * @return 按时间升序补齐的周期列表
     */
    List<TrendVO> selectTrends(@Param("range") StatsRange range,
                               @Param("periods") List<StatsRange> periods);

    /**
     * 按区间内到访的访客去重，每位访客只计入最近记录的省份。
     *
     * @param range 选区和站点
     * @return 按访客数降序排列的省份
     */
    List<ProvinceVO> selectProvinces(@Param("range") StatsRange range);

    /**
     * 按区间明细排行，不读取文章累计阅读量。
     *
     * @param range 选区和站点
     * @param limit 最多返回的条数
     * @return 区间内浏览量最高的文章
     */
    List<ArticleMetricVO> selectArticles(@Param("range") StatsRange range, @Param("limit") Integer limit);

    /**
     * 按来源统计浏览量，同一访客在同一来源只计一次。
     *
     * @param range 选区和站点
     * @param limit 最多返回的条数
     * @return 各来源浏览量和去重访客数
     */
    List<RefererMetricVO> selectReferers(@Param("range") StatsRange range, @Param("limit") Integer limit);
}
