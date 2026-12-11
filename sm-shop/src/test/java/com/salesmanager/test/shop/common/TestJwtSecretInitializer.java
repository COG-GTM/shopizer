package com.salesmanager.test.shop.common;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Supplies a random per-run JWT signing key to integration tests when no jwt.secret / JWT_SECRET is configured,
 * since the application no longer ships a default secret.
 */
public class TestJwtSecretInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

	@Override
	public void initialize(ConfigurableApplicationContext applicationContext) {
		if (applicationContext.getEnvironment().getProperty("jwt.secret") == null) {
			byte[] key = new byte[64];
			new SecureRandom().nextBytes(key);
			System.setProperty("jwt.secret", Base64.getEncoder().encodeToString(key));
		}
	}

}
