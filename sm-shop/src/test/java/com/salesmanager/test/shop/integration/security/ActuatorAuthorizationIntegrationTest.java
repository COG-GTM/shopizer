package com.salesmanager.test.shop.integration.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.sql.Connection;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import javax.persistence.EntityManagerFactory;
import javax.sql.DataSource;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.PropertyPlaceholderConfigurer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@RunWith(SpringRunner.class)
@ContextConfiguration(initializers = ActuatorAuthorizationIntegrationTest.IsolateContext.class)
@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"management.endpoints.web.exposure.include=health,info",
                "management.endpoint.info.enabled=true"})
public class ActuatorAuthorizationIntegrationTest extends ServicesTestSupport {

    private static final String DATABASE_URL = "jdbc:h2:mem:SALESMANAGER-ACTUATOR-TEST";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    public static class IsolateContext implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            context.addBeanFactoryPostProcessor(factory -> {
                factory.getBeanDefinition("springCacheManager")
                        .getPropertyValues().add("cacheManagerName", "actuator-security-test");
                Properties database = new Properties();
                database.setProperty("db.jdbcUrl", DATABASE_URL
                        + ";AUTOCOMMIT=OFF;mv_store=false;INIT=CREATE SCHEMA IF NOT EXISTS SALESMANAGER");
                database.setProperty("db.driverClass", "org.h2.Driver");
                database.setProperty("hibernate.dialect", "org.hibernate.dialect.H2Dialect");
                for (String name : factory.getBeanNamesForType(PropertyPlaceholderConfigurer.class, true, false)) {
                    factory.getBeanDefinition(name).getPropertyValues()
                            .add("properties", database).add("localOverride", true);
                }
            });
        }
    }

    @Test
    public void deliberatelyExposedInfoRequiresAdminAuthentication() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals(DATABASE_URL, connection.getMetaData().getURL());
            assertEquals("H2 JDBC Driver", connection.getMetaData().getDriverName());
        }
        assertEquals("org.hibernate.dialect.H2Dialect", entityManagerFactory.getProperties().get("hibernate.dialect"));
        assertEquals(HttpStatus.UNAUTHORIZED,
                testRestTemplate.getForEntity("/actuator/info", String.class).getStatusCode());
        ResponseEntity<AuthenticationResponse> registration = testRestTemplate.postForEntity(
                "/api/v1/customer/register",
                Map.of("emailAddress", "actuator-" + UUID.randomUUID() + "@example.test",
                        "password", "customer123", "language", "en", "storeCode", "DEFAULT",
                        "billing", Map.of("firstName", "Test", "lastName", "Customer", "country", "BE")),
                AuthenticationResponse.class);
        assertEquals(HttpStatus.OK, registration.getStatusCode());
        assertNotNull(registration.getBody().getToken());
        HttpHeaders customer = new HttpHeaders();
        customer.setBearerAuth(registration.getBody().getToken());
        assertEquals(HttpStatus.UNAUTHORIZED, testRestTemplate.exchange("/actuator/info", HttpMethod.GET,
                new HttpEntity<>(customer), String.class).getStatusCode());

        ResponseEntity<JsonNode> authorized = testRestTemplate.exchange("/actuator/info", HttpMethod.GET,
                new HttpEntity<>(getHeader()), JsonNode.class);
        assertEquals(HttpStatus.OK, authorized.getStatusCode());
        assertTrue(authorized.getBody().isObject());
    }
}
