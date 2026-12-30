package com.storesync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class StoresyncWmsApplication {

	static {
		// Ensures @SpringBootTest and early JDBC connections use Asia/Kolkata instead of Windows' legacy Asia/Calcutta.
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
	}

	public static void main(String[] args) {
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
		SpringApplication.run(StoresyncWmsApplication.class, args);
	}
}