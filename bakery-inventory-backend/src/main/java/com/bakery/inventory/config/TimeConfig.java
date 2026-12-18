package com.bakery.inventory.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class TimeConfig {

    /** One clock for the app, in UTC; tests can swap in a fixed one. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
