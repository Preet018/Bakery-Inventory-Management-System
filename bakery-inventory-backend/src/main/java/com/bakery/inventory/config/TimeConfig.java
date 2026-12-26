package com.bakery.inventory.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TimeConfig {

    /**
     * One clock for the app; tests can swap in a fixed one. Instants are the same everywhere (and stored in UTC);
     * the zone only decides which calendar day it is at the bakery, for expiry dates.
     */
    @Bean
    public Clock clock(@Value("${bakery.time-zone}") ZoneId zone) {
        return Clock.system(zone);
    }
}
