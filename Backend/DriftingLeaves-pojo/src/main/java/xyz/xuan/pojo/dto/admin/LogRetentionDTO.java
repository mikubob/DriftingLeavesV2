package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 登录和操作日志保留设置
 */
@Data
public class LogRetentionDTO {

    // 登录日志保留天数，0 关闭自动清理
    @NotNull
    @Min(0)
    @Max(65535)
    private Integer loginLogRetentionDays;

    // 操作日志保留天数，0 关闭自动清理
    @NotNull
    @Min(0)
    @Max(65535)
    private Integer operationLogRetentionDays;
}
