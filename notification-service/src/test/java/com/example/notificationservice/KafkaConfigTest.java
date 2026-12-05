package com.example.notificationservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The Kafka consumer names its message class in application.yml: it must exist (a moved class crashed startup). */
class KafkaConfigTest {
    @Test
    void consumerMessageTypeExists() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        String type = yaml.getObject().getProperty("spring.kafka.consumer.properties.spring.json.value.default.type");
        assertThat(type).isNotBlank();
        assertThatCode(() -> Class.forName(type)).doesNotThrowAnyException();
    }
}
