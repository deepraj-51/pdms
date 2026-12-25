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

    public ApplicationEmailSchedule(ApplicationEmailWorker worker,
                                    @Value("${spring.mail.host}") String host,
                                    @Value("${spring.mail.username}") String username,
                                    @Value("${spring.mail.password}") String password,
                                    @Value("${app.invitation.from}") String from) {
        this.worker = worker;
        this.configured = !host.isBlank() && !username.isBlank() && !password.isBlank() && !from.isBlank();
    }

    @Scheduled(fixedDelayString = "${app.notifications.poll-delay-ms:10000}")
    public void deliver() {
        if (!configured) {
            return;
        }
        for (int i = 0; i < 20; i++) {
            if (!worker.processNext()) {
                break;
            }
        }
    }
}
