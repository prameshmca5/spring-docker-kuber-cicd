package com.example.platform.config;

import com.example.platform.outbox.KafkaOutboxSender;
import com.example.platform.outbox.Outbox;
import com.example.platform.outbox.OutboxEvent;
import com.example.platform.outbox.OutboxRelay;
import com.example.platform.outbox.OutboxRepository;
import com.example.platform.outbox.OutboxSender;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Transactional outbox, on with platform.outbox.enabled=true (adds table outbox_event). */
@AutoConfiguration(before = HibernateJpaAutoConfiguration.class)
@ConditionalOnProperty(name = "platform.outbox.enabled", havingValue = "true")
@AutoConfigurationPackage(basePackageClasses = OutboxEvent.class)
@EnableScheduling
public class OutboxAutoConfiguration {

    @Bean
    Outbox outbox(OutboxRepository repository, ObjectMapper mapper, ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
        return new Outbox(repository, mapper, tracer, propagator);
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxSender outboxSender(KafkaProperties kafkaProperties) {
        return new KafkaOutboxSender(kafkaProperties);
    }

    @Bean
    OutboxRelay outboxRelay(OutboxRepository repository, OutboxSender sender) {
        return new OutboxRelay(repository, sender);
    }
}
