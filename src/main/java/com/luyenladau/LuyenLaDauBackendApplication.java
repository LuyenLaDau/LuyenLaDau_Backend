package com.luyenladau;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class LuyenLaDauBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(LuyenLaDauBackendApplication.class, args);
    }


}
