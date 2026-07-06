package com.enterprise.security.application;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication
@EnableKafka
@EnableScheduling
@EnableTransactionManagement
public class GatewayManagementApplication {
    public static void main(String[] args) {
        SpringApplication.run(GatewayManagementApplication.class, args);
    }
}
