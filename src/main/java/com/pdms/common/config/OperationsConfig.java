package com.pdms.common.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.slf4j.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods=false)
public class OperationsConfig {
    private static final Logger log = LoggerFactory.getLogger(OperationsConfig.class);

    @Bean
    ThreadPoolTaskScheduler taskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("pdms-worker-");
        scheduler.setErrorHandler(e -> log.error("Worker iteration failed exceptionType={}",e.getClass().getSimpleName()));
        return scheduler;
    }

    @Bean
    MeterBinder queueMetrics(ObjectProvider<JdbcTemplate> db) {
        return registry -> {
            for (String status : new String[]{"PENDING","FAILED"}) {
                Gauge.builder("pdms.notifications", () -> db.getObject().queryForObject(
                        "SELECT count(*) FROM notifications WHERE status=?",Long.class,status))
                        .tag("status",status).register(registry);
            }
            Gauge.builder("pdms.offers.overdue", () -> db.getObject().queryForObject(
                    "SELECT count(*) FROM offers WHERE status='OFFERED' AND response_deadline<=statement_timestamp()",
                    Long.class)).register(registry);
        };
    }
}
