package com.ridemitra.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RidemitraBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(RidemitraBackendApplication.class, args);
    }
}
