package com.salesmanager.test.shop.integration.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@RunWith(SpringRunner.class)
@ContextConfiguration(initializers = ActuatorAuthorizationIntegrationTest.IsolateCache.class)
@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"management.endpoints.web.exposure.include=health,info",
                "management.endpoint.info.enabled=true"})
public class ActuatorAuthorizationIntegrationTest extends ServicesTestSupport {

    public static class IsolateCache implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            context.addBeanFactoryPostProcessor(factory -> factory.getBeanDefinition("springCacheManager")
                    .getPropertyValues().add("cacheManagerName", "actuator-security-test"));
        }
    }

    @Test
    public void deliberatelyExposedInfoRequiresAdminAuthentication() {
        assertEquals(HttpStatus.UNAUTHORIZED,
                testRestTemplate.getForEntity("/actuator/info", String.class).getStatusCode());
        ResponseEntity<JsonNode> authorized = testRestTemplate.exchange("/actuator/info", HttpMethod.GET,
                new HttpEntity<>(getHeader()), JsonNode.class);
        assertEquals(HttpStatus.OK, authorized.getStatusCode());
        assertTrue(authorized.getBody().isObject());
    }
}
