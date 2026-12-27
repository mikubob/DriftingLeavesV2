package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * <p>
 * 操作日志列表视图类 - 展示操作人、目标和执行结果，仅显示选中数量，不返回操作参数。
 * </p>
 */
@Data
public class LogVO {

    /**
     * 操作日志ID，关联sys_operation_log.log_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long logId;

    /**
     * 操作人账号ID，账号删除后为空
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long userId;

    /**
     * 操作类型码
     */
    private String operationType;

    /**
     * 操作目标
     */
    private String operationTarget;

    /**
     * 单个目标的ID，多目标时为空
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long targetId;

    /**
     * 操作时检查的权限码
     */
    private String permissionCode;

    /**
     * 本次选中的目标数量，没有选择记录时为空
     */
    private String selectedCount;

    /**
     * 执行结果，1成功、0失败
     */
    private Integer result;

    /**
     * 可展示的失败原因码
     */
    private String errorMessage;

    /**
     * 操作人 IP 地址
     */
    private String ipAddress;

    /**
     * 操作发生时间
     */
    private LocalDateTime operationTime;
}
