package com.xuan.dto.system;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台操作日志分页筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LogQueryDTO extends PageQueryDTO {

    /** 操作人账号 ID。 */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String userId;

    /** 单个操作目标的 ID。 */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String targetId;

    /** 操作类型，允许查询历史类型码。 */
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,32}")
    private String operationType;

    /** 操作目标，例如 sys:user。 */
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,100}")
    private String operationTarget;

    /** 执行结果，1 成功、0 失败。 */
    @Pattern(regexp = "[01]")
    private String result;

    /** 查询起点，包含该时刻。 */
    private LocalDateTime begin;

    /** 查询终点，不包含该时刻。 */
    private LocalDateTime end;
}
