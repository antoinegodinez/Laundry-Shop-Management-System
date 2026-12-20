package com.lsms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * Laundry Shop Management System - one deployable Spring Boot application (modular monolith).
 * Each top-level package (auth, customers, catalog, orders, payments, inventory, reports,
 * notifications, users) is a module with its own controller, service and Firestore repository code.
 */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class LsmsApplication {
    public static void main(String[] args) {
        SpringApplication.run(LsmsApplication.class, args);
    }
}
