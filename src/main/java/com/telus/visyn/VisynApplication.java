package com.telus.visyn;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;


@MapperScan("com.telus.visyn.mapper")
@SpringBootApplication
@EnableAsync
public class VisynApplication {

    public static void main(String[] args) {
        SpringApplication.run(VisynApplication.class, args);
    }

}
