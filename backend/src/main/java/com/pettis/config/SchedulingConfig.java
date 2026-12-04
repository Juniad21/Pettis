package com.pettis.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled jobs (daily vaccination reminder check) without touching PettisApplication. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
