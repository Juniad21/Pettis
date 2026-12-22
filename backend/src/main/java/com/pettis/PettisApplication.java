package com.pettis;

import com.pettis.common.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class PettisApplication {
    public static void main(String[] args) {
        SpringApplication.run(PettisApplication.class, args);
    }
}
