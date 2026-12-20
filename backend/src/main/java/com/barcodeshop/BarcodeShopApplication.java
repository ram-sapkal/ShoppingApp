package com.barcodeshop;

import com.barcodeshop.config.AppSecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppSecurityProperties.class)
public class BarcodeShopApplication {
    public static void main(String[] args) {
        SpringApplication.run(BarcodeShopApplication.class, args);
    }
}
