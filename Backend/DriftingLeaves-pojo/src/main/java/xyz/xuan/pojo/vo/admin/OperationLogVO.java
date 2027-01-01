package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志列表项和详情
 */
@Data
public class OperationLogVO {

    // 操作日志 ID
    private Long id;

    // 后台操作人 ID
    private Long userId;

    // 操作名称
    private String action;

    // 操作对象类型，如文章、角色、IP 封禁规则
    private String targetType;

    // 目标业务 ID 或 IP，无单个目标时为空
    private String targetId;

    // 操作结果，1 成功，0 失败
    private Integer success;

    // 业务异常的提示信息，成功或发生非业务异常时为空
    private String failureReason;

    // 操作人 IP
    private String ipAddress;

    // 操作时间
    private LocalDateTime operationTime;
}
