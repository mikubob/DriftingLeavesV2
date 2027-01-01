package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import xyz.xuan.pojo.enums.SiteEnum;

import java.time.LocalDateTime;

/**
 * 分站统计与访问明细共用的查询范围
 */
@Data
public class StatisticsQueryDTO {

    // 访问站点
    @NotNull
    private SiteEnum site;

    // 起始时间，包含
    @NotNull
    private LocalDateTime startTime;

    // 结束时间，不包含
    @NotNull
    private LocalDateTime endTime;

    /**
     * 校验统计区间
     *
     * @return 起止时间均已填写时，结束时间须晚于起始时间
     */
    @AssertTrue
    public boolean isTimeRangeValid() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return startTime.isBefore(endTime);
    }
}
