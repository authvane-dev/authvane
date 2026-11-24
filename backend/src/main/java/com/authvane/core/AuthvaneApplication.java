package com.authvane.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthvaneApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthvaneApplication.class, args);
    }
}
