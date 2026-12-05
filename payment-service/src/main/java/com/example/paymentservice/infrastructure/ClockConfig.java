package com.example.paymentservice.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {
    /** The clock that decides what is due (a fixed one in tests). */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
