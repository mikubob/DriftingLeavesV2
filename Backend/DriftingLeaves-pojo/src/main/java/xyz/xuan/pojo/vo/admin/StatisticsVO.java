package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import xyz.xuan.pojo.enums.SiteEnum;

import java.time.LocalDate;
import java.util.List;

/**
 * 指定站点和时段的页面访问统计
 */
@Data
public class StatisticsVO {

    // 访问站点
    private SiteEnum site;

    // 页面访问次数
    private Long pv;

    // 整个区间内的独立访客数
    private Long uv;

    // 每日访问趋势
    private List<Daily> trend;

    // 访问地区分布
    private List<Region> regions;

    // 来源域名分布
    private List<Referrer> referrers;

    // 博客文章排行，其他站点为空数组
    private List<ArticleRank> articles = List.of();

    /**
     * 每日访问量
     */
    @Data
    public static class Daily {

        // 访问日期
        private LocalDate date;

        // 当日访问次数
        private Long pv;

        // 当日独立访客数
        private Long uv;
    }

    /**
     * 访问时的地区分布
     */
    @Data
    public static class Region {

        // 国家或地区
        private String country;

        // 省份
        private String province;

        // 城市
        private String city;

        // 地区访问次数
        private Long pv;

        // 地区独立访客数
        private Long uv;
    }

    /**
     * 来源域名分布
     */
    @Data
    public static class Referrer {

        // 来源域名，直接访问或未知时为空
        private String referrerHost;

        // 来源访问次数
        private Long pv;

        // 来源独立访客数
        private Long uv;
    }

    /**
     * 区间内文章阅读排行
     */
    @Data
    public static class ArticleRank {

        // 文章 ID
        private Long articleId;

        // 文章标题
        private String title;

        // 区间内打开次数
        private Long views;
    }
}
