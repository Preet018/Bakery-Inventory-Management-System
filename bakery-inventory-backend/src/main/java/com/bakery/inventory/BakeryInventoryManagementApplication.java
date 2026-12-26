package com.bakery.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Emails are sent with @Async, off the request thread
@SpringBootApplication
@org.springframework.scheduling.annotation.EnableAsync
public class BakeryInventoryManagementApplication {

	public static void main(String[] args) {
		SpringApplication.run(BakeryInventoryManagementApplication.class, args);
	}

}
