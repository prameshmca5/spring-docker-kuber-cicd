package com.example.platform.config;

import com.example.platform.idempotency.Idempotency;
import com.example.platform.idempotency.IdempotencyRecord;
import com.example.platform.idempotency.IdempotencyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

/** Idempotency-Key support, on with platform.idempotency.enabled=true (adds table idempotency_record). */
@AutoConfiguration(before = HibernateJpaAutoConfiguration.class)
@ConditionalOnProperty(name = "platform.idempotency.enabled", havingValue = "true")
@AutoConfigurationPackage(basePackageClasses = IdempotencyRecord.class)
@EnableScheduling
public class IdempotencyAutoConfiguration {

    @Bean
    Idempotency idempotency(IdempotencyRepository repository, ObjectMapper mapper, PlatformTransactionManager tm) {
        return new Idempotency(repository, mapper, tm);
    }
}
