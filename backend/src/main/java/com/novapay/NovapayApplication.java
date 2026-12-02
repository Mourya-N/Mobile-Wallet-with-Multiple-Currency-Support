package com.novapay;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NovapayApplication {
    public static void main(String[] args) {
        SpringApplication.run(NovapayApplication.class, args);
    }
}
