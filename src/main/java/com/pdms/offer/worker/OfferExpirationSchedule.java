package com.pdms.offer.worker;

import com.pdms.offer.service.OfferService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.*;

@Configuration(proxyBeanMethods=false)
@EnableScheduling
@ConditionalOnProperty(name="app.offer-expiration.enabled", havingValue="true", matchIfMissing=true)
public class OfferExpirationSchedule {
    private final OfferService offers;

    private final int batchSize;

    public OfferExpirationSchedule(OfferService offers,
            @org.springframework.beans.factory.annotation.Value("${app.offer-expiration.batch-size}") int batchSize) {
        if (batchSize < 1) throw new IllegalStateException("Expiration batch size must be positive");
        this.batchSize = batchSize;
        this.offers = offers;
    }

    @Scheduled(fixedDelayString="${app.offer-expiration.delay-ms:30000}")
    public void expire() {
        // One transaction per offer. Multiple instances skip rows being handled elsewhere.
        for (int i=0; i<batchSize; i++) {
            if (!offers.expireNext()) break;
        }
    }
}
