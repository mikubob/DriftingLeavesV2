package com.xuan.dto.system;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * <p>
 * 操作日志查询参数类 - 按操作人、操作目标、执行结果和时间范围分页筛选日志。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LogQueryDTO extends PageQueryDTO {

    /**
     * 操作人账号ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String userId;

    /**
     * 单个操作目标的ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String targetId;

    /**
     * 操作类型，允许查询历史类型码
     */
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,32}")
    private String operationType;

    /**
     * 操作目标，例如 sys:user
     */
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,100}")
    private String operationTarget;

    /**
     * 执行结果，1成功、0失败
     */
    @Pattern(regexp = "[01]")
    private String result;

    /**
     * 查询开始时间，包含该时刻
     */
    private LocalDateTime begin;

    /**
     * 查询结束时间，不包含该时刻
     */
    private LocalDateTime end;
}
