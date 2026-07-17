package com.caffeine.nabiz.consumer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(NatsProperties.class)
public class NabizNatsConsumerApplication {

    public static void main(String[] args) {
        SpringApplication.run(NabizNatsConsumerApplication.class, args);
    }

}
