package xyz.xuan.server.task;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.service.SiteSettingService;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 定时清理超过站点保留期限的登录和操作日志
 */
@Component
@RequiredArgsConstructor
public class LogCleanupTask {

    private static final int BATCH_SIZE = 500;

    private final SiteSettingService siteSettingService;
    private final LoginLogService loginLogService;
    private final OperationLogService operationLogService;
    private final Clock clock;

    /**
     * 每天按同一截止时间分别清理两类日志，未配置或关闭清理时跳过
     */
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Shanghai")
    public void cleanExpiredLogs() {
        Integer retentionDays = siteSettingService.getLogRetentionDays();
        if (retentionDays == null || retentionDays <= 0) {
            return;
        }

        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(retentionDays);
        int deletedLoginLogs;
        do {
            deletedLoginLogs = loginLogService.deleteExpiredLoginLogs(cutoff, BATCH_SIZE);
        } while (deletedLoginLogs == BATCH_SIZE);

        int deletedOperationLogs;
        do {
            deletedOperationLogs = operationLogService.deleteExpiredOperationLogs(cutoff, BATCH_SIZE);
        } while (deletedOperationLogs == BATCH_SIZE);
    }
}
