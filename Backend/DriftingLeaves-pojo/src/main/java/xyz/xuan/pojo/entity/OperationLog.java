package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 后台写操作日志
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("operation_log")
public class OperationLog {

    // 操作日志 ID
    private Long id;

    // 后台操作人 ID
    private Long userId;

    // 操作名称
    private String action;

    // 操作对象类型，如文章、角色、IP 封禁规则
    private String targetType;

    // 目标 ID 或 IP，批量操作可为空
    private String targetId;

    // 操作结果，1 成功，0 失败
    private Integer success;

    // 业务失败原因原文，成功时为空
    private String failureReason;

    // 操作人 IP
    private String ipAddress;

    // 操作时间
    private LocalDateTime operationTime;
}
