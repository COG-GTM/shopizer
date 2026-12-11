package com.salesmanager.test.shop.integration.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import javax.inject.Inject;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.SpringRunner;

import com.salesmanager.shop.application.ShopApplication;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@RunWith(SpringRunner.class)
public class ActuatorTest {

	@Inject
	private TestRestTemplate testRestTemplate;

	@Test
	public void testHealthIsPublicWithoutDetails() throws Exception {
		final ResponseEntity<String> response = testRestTemplate.getForEntity("/actuator/health", String.class);
		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertEquals("{\"status\":\"UP\"}", response.getBody());

		final ResponseEntity<String> component = testRestTemplate.getForEntity("/actuator/health/ping", String.class);
		assertFalse("health components are exposed", component.getStatusCode().is2xxSuccessful());
	}

	@Test
	public void testSensitiveEndpointsNotAccessibleAnonymously() throws Exception {
		for (String endpoint : new String[] { "/actuator", "/actuator/heapdump", "/actuator/env", "/actuator/configprops",
				"/actuator/beans", "/actuator/mappings", "/actuator/threaddump", "/actuator/metrics", "/actuator/loggers" }) {
			final ResponseEntity<String> response = testRestTemplate.getForEntity(endpoint, String.class);
			assertFalse(endpoint + " is accessible anonymously: " + response.getStatusCode(),
					response.getStatusCode().is2xxSuccessful());
		}

		final ResponseEntity<String> loggers = testRestTemplate.exchange("/actuator/loggers/ROOT", HttpMethod.POST,
				new HttpEntity<>("{\"configuredLevel\":\"TRACE\"}"), String.class);
		assertFalse("/actuator/loggers is writable anonymously", loggers.getStatusCode().is2xxSuccessful());
	}

}
