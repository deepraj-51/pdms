package com.pdms.notification.worker;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.notifications.enabled", havingValue = "true")
public class ApplicationEmailSchedule {
    private final ApplicationEmailWorker worker;
    private final boolean configured;
    private final int batchSize;

    public ApplicationEmailSchedule(ApplicationEmailWorker worker,
                                    @Value("${app.notifications.batch-size}") int batchSize,
                                    @Value("${spring.mail.host}") String host,
                                    @Value("${spring.mail.username}") String username,
                                    @Value("${spring.mail.password}") String password,
                                    @Value("${app.invitation.from}") String from) {
        this.worker = worker;
        if (batchSize < 1) throw new IllegalStateException("Email batch size must be positive");
        this.batchSize = batchSize;
        this.configured = !host.isBlank() && !username.isBlank() && !password.isBlank() && !from.isBlank();
        if (!configured) org.slf4j.LoggerFactory.getLogger(ApplicationEmailSchedule.class)
                .warn("Notification delivery paused because SMTP is incomplete");
    }

    @Scheduled(fixedDelayString = "${app.notifications.poll-delay-ms:10000}")
    public void deliver() {
        if (!configured) {
            return;
        }
        for (int i = 0; i < batchSize; i++) {
            if (!worker.processNext()) {
                break;
            }
        }
    }
}
