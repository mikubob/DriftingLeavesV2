package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 操作日志实体类 - 记录管理操作的执行人、目标、执行结果和发生时间。
 * 对应数据库表 {@code sys_operation_log}。通过本站用户 ID 和权限码关联操作记录。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_operation_log")
public class SysOperationLog implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，操作日志ID
     */
    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    /**
     * 操作人本站用户ID；账号物理清理后为NULL
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 操作类型，如create、update、delete、grant
     */
    @TableField("operation_type")
    private String operationType;

    /**
     * 目标模块或资源
     */
    @TableField("operation_target")
    private String operationTarget;

    /**
     * 目标资源ID；批量或无数字ID的操作可为空
     */
    @TableField("target_id")
    private Long targetId;

    /**
     * 本次检查的权限码快照，不授予权限
     */
    @TableField("permission_code")
    private String permissionCode;

    /**
     * 操作参数快照，批量目标按顺序保存字符串 ID，仅记录允许的业务字段
     */
    @TableField("operation_data")
    private String operationData;

    /**
     * 0失败 1成功
     */
    @TableField("result")
    private Integer result;

    /**
     * 脱敏错误摘要；不保存原始异常堆栈或SQL
     */
    @TableField("error_message")
    private String errorMessage;

    /**
     * 操作IP；仅从可信代理链提取
     */
    @TableField("ip_address")
    private String ipAddress;

    /**
     * 操作时间
     */
    @TableField("operation_time")
    private LocalDateTime operationTime;
}
