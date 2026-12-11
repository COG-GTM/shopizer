package com.salesmanager.test.shop.common;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Supplies a random per-run JWT signing key to integration tests when JWT_SECRET is not set,
 * since the application no longer ships a default secret.
 */
public class TestJwtSecretInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

	@Override
	public void initialize(ConfigurableApplicationContext applicationContext) {
		if (System.getenv("JWT_SECRET") == null && System.getProperty("JWT_SECRET") == null) {
			byte[] key = new byte[64];
			new SecureRandom().nextBytes(key);
			System.setProperty("JWT_SECRET", Base64.getEncoder().encodeToString(key));
		}
	}

}
