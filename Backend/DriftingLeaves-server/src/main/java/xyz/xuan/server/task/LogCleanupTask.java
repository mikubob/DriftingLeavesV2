package xyz.xuan.server.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.service.OperationLogService;
import xyz.xuan.server.service.SiteSettingService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;

/**
 * 定时清理超过站点保留期限的登录和操作日志
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogCleanupTask {

    private static final int BATCH_SIZE = 500;

    private final SiteSettingService siteSettingService;
    private final LoginLogService loginLogService;
    private final OperationLogService operationLogService;
    private final Clock clock;

    /**
     * 每天北京时间 03:00 清理过期登录日志
     */
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Shanghai")
    public void cleanExpiredLoginLogs() {
        cleanExpiredLogs("登录日志", siteSettingService::getLoginLogRetentionDays,
                loginLogService::deleteExpiredLoginLogs);
    }

    /**
     * 每天北京时间 03:10 清理过期操作日志
     */
    @Scheduled(cron = "0 10 3 * * *", zone = "Asia/Shanghai")
    public void cleanExpiredOperationLogs() {
        cleanExpiredLogs("操作日志", siteSettingService::getOperationLogRetentionDays,
                operationLogService::deleteExpiredOperationLogs);
    }

    /**
     * 按本次执行时的保留天数计算截止时间，分批清理并记录执行结果
     *
     * @param logType               日志类型
     * @param retentionDaysSupplier 读取当前保留天数
     * @param deleteBatch           按截止时间和单批上限删除，返回实际删除条数
     */
    private void cleanExpiredLogs(String logType, Supplier<Integer> retentionDaysSupplier,
                                  ToIntBiFunction<LocalDateTime, Integer> deleteBatch) {
        long startTime = System.nanoTime();
        long deletedCount = 0;
        try {
            Integer retentionDays = retentionDaysSupplier.get();
            if (retentionDays == null) {
                log.warn("跳过{}清理，未配置保留天数", logType);
                return;
            }
            if (retentionDays <= 0) {
                log.info("跳过{}清理，已关闭自动清理", logType);
                return;
            }

            LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(retentionDays);
            log.info("开始清理{}，保留 {} 天，截止时间 {}", logType, retentionDays, cutoff);
            int batchCount;
            do {
                batchCount = deleteBatch.applyAsInt(cutoff, BATCH_SIZE);
                deletedCount += batchCount;
            } while (batchCount == BATCH_SIZE);
        } catch (RuntimeException exception) {
            log.error("{}清理失败，已删除 {} 条，异常类型 {}", logType, deletedCount, exception.getClass().getSimpleName());
            throw exception;
        }

        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
        log.info("{}清理完成，删除 {} 条，耗时 {} 毫秒", logType, deletedCount, elapsedMillis);
    }
}
