package com.resqnet.cloud;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ResQNetCloudApplication {
    public static void main(String[] args) {
        SpringApplication.run(ResQNetCloudApplication.class, args);
    }
}
