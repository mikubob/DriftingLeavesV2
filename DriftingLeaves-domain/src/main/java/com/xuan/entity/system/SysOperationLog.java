package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/**
 * 记录管理操作的执行人、目标、执行结果和发生时间。
 * 通过本站用户 ID 和权限码关联操作记录。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@TableName("sys_operation_log")
public class SysOperationLog {

    /**
     * 主键，操作日志 ID
     */
    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    /**
     * 操作人本站用户 ID；账号物理清理后为NULL
     */
    private Long userId;

    /**
     * 操作类型，如create、update、delete、grant
     */
    private String operationType;

    /**
     * 目标模块或资源
     */
    private String operationTarget;

    /**
     * 目标资源 ID；批量或无数字 ID 的操作可为空
     */
    private Long targetId;

    /**
     * 本次检查的权限码快照，不授予权限
     */
    private String permissionCode;

    /**
     * 操作参数快照，批量目标按顺序保存字符串 ID，仅记录允许的业务字段
     */
    private String operationData;

    /**
     * 0失败 1成功
     */
    private Integer result;

    /**
     * 脱敏错误摘要；不保存原始异常堆栈或SQL
     */
    private String errorMessage;

    /**
     * 操作IP；仅从可信代理链提取
     */
    private String ipAddress;

    /**
     * 操作时间
     */
    private LocalDateTime operationTime;
}
