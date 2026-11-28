// backend/src/main/java/com/school/asset/config/AsyncSchedulingConfig.java
package com.school.asset.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables scheduled jobs (@Scheduled) and asynchronous execution (@Async)
 * with a safe uncaught exception handler so background mail errors never crash callers.
 */
@Slf4j
@Configuration
@EnableScheduling
@EnableAsync
public class AsyncSchedulingConfig implements AsyncConfigurer {

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (ex, method, params) -> log.error(
                "Unhandled async exception in {}.{}: {}",
                method.getDeclaringClass().getSimpleName(),
                method.getName(),
                ex.getMessage(),
                ex);
    }
}
