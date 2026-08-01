package com.winston.ailegaladvisor;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.winston.ailegaladvisor.modules")
public class AiLegalAdvisorApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiLegalAdvisorApplication.class, args);
    }

}
