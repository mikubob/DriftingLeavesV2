package com.xuan.vo.system;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 展示操作人、目标和执行结果，仅显示选中数量，不返回操作参数。
 */
@Data
public class LogVO {

    /**
     * 操作日志 ID，关联sys_operation_log.log_id
     */
    private Long logId;

    /**
     * 操作人账号 ID，账号删除后为空
     */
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
     * 单个目标的 ID，多目标时为空
     */
    private Long targetId;

    /**
     * 操作时检查的权限码
     */
    private String permissionCode;

    /**
     * 本次选中的目标数量，没有选择记录时为空
     */
    private Long selectedCount;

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
