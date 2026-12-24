package com.gnurt.erp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class GnurtErpApplication {

    public static void main(String[] args) {
        SpringApplication.run(GnurtErpApplication.class, args);
    }
}
