package com.melonhub.rbac;

import com.melonhub.mongo.MongoServerConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RbacApplication {
    public static void main(String[] args) {
        String storage = System.getenv().getOrDefault("MELONHUB_STORAGE", "mysql");
        Class<?> configuration = switch (storage) {
            case "mysql" -> RbacApplication.class;
            case "mongodb" -> MongoServerConfiguration.class;
            default -> throw new IllegalArgumentException("MELONHUB_STORAGE must be mysql or mongodb");
        };
        var application = new SpringApplication(configuration);
        if (configuration == MongoServerConfiguration.class) application.setAdditionalProfiles("mongodb");
        application.run(args);
    }
}
