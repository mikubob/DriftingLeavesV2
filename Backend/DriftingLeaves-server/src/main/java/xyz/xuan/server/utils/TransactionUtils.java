package xyz.xuan.server.utils;

import lombok.experimental.UtilityClass;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 事务提交后的任务登记
 */
@UtilityClass
public class TransactionUtils {

    /**
     * 仅在当前事务成功提交后执行任务
     *
     * @param task 提交后执行的任务
     */
    public void afterCommit(Runnable task) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 执行已登记的任务
             */
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }
}
