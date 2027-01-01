package xyz.xuan.server.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xyz.xuan.server.service.ArticleTrashService;

/**
 * 每日清理到期的回收站文章
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArticleTrashCleanupTask {

    private final ArticleTrashService articleTrashService;

    /**
     * 北京时间 03:20 逐批提交，任一批失败即结束本次任务
     */
    @Scheduled(cron = "0 20 3 * * *", zone = "Asia/Shanghai")
    public void cleanExpiredArticles() {
        long deletedCount = 0;
        int batchCount;
        do {
            batchCount = articleTrashService.purgeExpiredArticles();
            deletedCount += batchCount;
        } while (batchCount > 0);
        log.info("回收站清理完成，删除 {} 篇文章", deletedCount);
    }
}
