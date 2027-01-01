package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

import java.time.LocalDateTime;

/**
 * 登录和操作日志共用的分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LogPageQuery extends PageQuery {

    // 事件起始时间，包含
    @NotNull
    private LocalDateTime startTime;

    // 事件结束时间，不包含
    @NotNull
    private LocalDateTime endTime;

    // 登录用户或后台操作人 ID
    @Positive
    private Long userId;

    // 执行结果，0 失败，1 成功
    @Min(0)
    @Max(1)
    private Integer success;

    /**
     * 校验日志查询时间范围
     *
     * @return 起止时间均已填写时，起始时间须早于结束时间
     */
    @AssertTrue
    public boolean isTimeRangeValid() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return startTime.isBefore(endTime);
    }
}
