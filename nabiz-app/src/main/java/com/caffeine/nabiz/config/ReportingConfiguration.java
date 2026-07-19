package com.caffeine.nabiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration(proxyBeanMethods = false)
public class ReportingConfiguration {

    @Bean(destroyMethod = "shutdown")
    ExecutorService reportVirtualThreadExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
