package xyz.xuan.server.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.boot.task.ThreadPoolTaskExecutorCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务与定时任务配置
 */
@Slf4j
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig implements AsyncConfigurer {

    /**
     * 配置异步线程池的任务拒绝策略
     *
     * @return 线程池定制器
     */
    @Bean
    public static ThreadPoolTaskExecutorCustomizer taskExecutorCustomizer() {
        // 线程数达到上限且队列已满时，由提交线程执行任务
        return executor -> executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
    }

    /**
     * 处理无返回值的异步任务异常
     *
     * @return 异步异常处理器
     */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (exception, method, methodArguments) ->
                log.error("异步任务 {} 执行失败 {}", method.getName(), exception.getClass().getSimpleName());
    }
}
