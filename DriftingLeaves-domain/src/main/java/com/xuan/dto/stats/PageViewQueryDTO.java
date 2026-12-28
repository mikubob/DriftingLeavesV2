package com.xuan.dto.stats;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 按访问时刻和保留的关联筛选浏览明细。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PageViewQueryDTO extends PageQueryDTO {

    /**
     * 精确匹配的访客 ID
     */
    private Long visitorId;

    /**
     * 访问账号 ID
     */
    private Long userId;

    /**
     * 被浏览的文章 ID
     */
    private Long articleId;

    /**
     * 限定访问站点，省略时查询全部站点
     */
    @Pattern(regexp = "blog|home|cv")
    private String siteCode;

    /**
     * 访问页面路径筛选条件
     */
    @Size(max = 2048)
    private String pagePath;

    /**
     * 来源地址筛选条件
     */
    @Size(max = 2048)
    private String referer;

    /**
     * 访问时间起点，包含该时刻
     */
    private LocalDateTime begin;

    /**
     * 访问时间终点，不含该时刻
     */
    private LocalDateTime end;
}
