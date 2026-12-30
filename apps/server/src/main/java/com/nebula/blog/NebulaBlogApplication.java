package com.nebula.blog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class NebulaBlogApplication {

    public static void main(String[] args) {
        SpringApplication.run(NebulaBlogApplication.class, args);
    }
}
