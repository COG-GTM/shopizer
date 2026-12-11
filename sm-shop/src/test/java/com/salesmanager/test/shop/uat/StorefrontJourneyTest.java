package com.salesmanager.test.shop.uat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.UUID;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.SpringRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.catalog.product.PersistableProductReview;
import com.salesmanager.shop.model.catalog.product.ReadableProduct;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.model.order.transaction.PersistablePayment;
import com.salesmanager.shop.model.order.v1.PersistableOrder;
import com.salesmanager.shop.model.shoppingcart.PersistableShoppingCartItem;
import com.salesmanager.shop.model.system.IntegrationModuleConfiguration;
import com.salesmanager.shop.store.security.AuthenticationRequest;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@RunWith(SpringRunner.class)
public class StorefrontJourneyTest extends ServicesTestSupport {

    @Test
    public void adminJwtGrantsAccessToPrivateCatalog() {
        String path = "/api/v1/private/product/groups?store=DEFAULT";
        denied(testRestTemplate.getForEntity(path, String.class));
        HttpHeaders admin = login("/api/v1/private/login", "admin@shopizer.com", "password");
        assertEquals(HttpStatus.OK,
                testRestTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(admin), String.class).getStatusCode());
    }

    @Test
    public void customerBrowsesChecksOutAndPublishesAPublicReview() {
        String sku = "uat" + UUID.randomUUID().toString().substring(0, 8);
        ReadableProduct product = sampleProduct(sku);
        String email = sku + "@example.test";
        String password = "test-pass123";
        PersistableCustomer registration = new PersistableCustomer();
        registration.setEmailAddress(email);
        registration.setPassword(password);
        registration.setLanguage("en");
        registration.setStoreCode("DEFAULT");
        Address billing = new Address();
        billing.setFirstName("Taylor");
        billing.setLastName("Example");
        billing.setCountry("CA");
        billing.setAddress("120 Test Avenue");
        billing.setCity("Montreal");
        billing.setPostalCode("H2X 1Y4");
        registration.setBilling(billing);
        registration.setDelivery(billing);
        JsonNode registered = json(HttpMethod.POST, "/api/v1/customer/register", null, registration, HttpStatus.OK);
        HttpHeaders customer = login("/api/v1/customer/login", email, password);
        JsonNode profile = json(HttpMethod.GET, "/api/v1/auth/customer/profile", customer, null, HttpStatus.OK);
        long customerId = registered.path("id").longValue();
        assertTrue(customerId > 0);
        assertEquals(customerId, profile.path("id").longValue());
        assertEquals(email, profile.path("emailAddress").textValue());

        JsonNode store = get("/api/v1/store/DEFAULT");
        assertEquals("DEFAULT", store.path("code").textValue());
        assertTrue(get("/api/v1/category").path("categories").isArray());
        assertTrue(get("/api/v1/products").path("products").isArray());
        assertEquals(sku, get("/api/v2/product/" + sku).path("sku").textValue());

        PersistableShoppingCartItem item = new PersistableShoppingCartItem();
        item.setProduct(sku);
        item.setQuantity(1);
        JsonNode created = json(HttpMethod.POST, "/api/v1/cart", null, item, HttpStatus.CREATED);
        String code = created.path("code").textValue();
        assertNotNull(code);
        assertFalse(code.isEmpty());
        assertEquals(1, created.path("quantity").intValue());
        String cart = "/api/v1/cart/" + code;
        item.setQuantity(2);
        json(HttpMethod.PUT, cart, null, item, HttpStatus.CREATED);
        assertEquals(2, get(cart).path("quantity").intValue());

        JsonNode customerCart = json(HttpMethod.GET, "/api/v1/auth/customer/cart?cart=" + code, customer, null,
                HttpStatus.OK);
        assertEquals(2, customerCart.path("quantity").intValue());
        assertTrue(customerCart.path("total").isNumber());
        IntegrationModuleConfiguration moneyOrder = new IntegrationModuleConfiguration();
        moneyOrder.setCode("moneyorder");
        moneyOrder.setActive(true);
        moneyOrder.setIntegrationKeys(Collections.singletonMap("address", "120 Test Avenue"));
        HttpHeaders admin = login("/api/v1/private/login", "admin@shopizer.com", "password");
        assertEquals(HttpStatus.OK, testRestTemplate.exchange("/api/v1/private/modules/payment", HttpMethod.POST,
                new HttpEntity<>(moneyOrder, admin), Void.class).getStatusCode());

        PersistablePayment payment = new PersistablePayment();
        payment.setPaymentModule("moneyorder");
        payment.setPaymentType("MONEYORDER");
        payment.setTransactionType("AUTHORIZECAPTURE");
        payment.setAmount(customerCart.path("total").decimalValue().toPlainString());
        PersistableOrder order = new PersistableOrder();
        order.setCurrency(store.path("currency").textValue());
        order.setCustomerAgreement(true);
        order.setPayment(payment);
        JsonNode confirmation = json(HttpMethod.POST,
                "/api/v1/auth/cart/" + customerCart.path("code").textValue() + "/checkout", customer, order,
                HttpStatus.OK);
        long orderId = confirmation.path("id").longValue();
        assertTrue(orderId > 0);
        JsonNode savedOrder = json(HttpMethod.GET, "/api/v1/auth/orders/" + orderId, customer, null, HttpStatus.OK);
        assertEquals(orderId, savedOrder.path("id").longValue());
        assertEquals(customerId, savedOrder.path("customer").path("id").longValue());

        PersistableProductReview review = new PersistableProductReview();
        review.setCustomerId(customerId);
        review.setProductId(product.getId());
        review.setLanguage("en");
        review.setRating(4D);
        review.setDescription("Good product");
        review.setDate("2024-01-01");
        json(HttpMethod.POST, "/api/v1/auth/products/" + product.getId() + "/reviews", customer, review,
                HttpStatus.CREATED);
        JsonNode reviews = get("/api/v1/product/" + product.getId() + "/reviews");
        assertTrue(reviews.isArray());
        assertEquals(1, reviews.size());
        assertEquals("Good product", reviews.path(0).path("description").textValue());
        JsonNode author = reviews.path(0).path("customer");
        assertEquals(2, author.size());
        assertEquals(customerId, author.path("id").longValue());
        assertEquals("Taylor E.", author.path("displayName").textValue());
    }

    @Test
    public void servicesAuthenticateWithBasicCredentials() {
        String path = "/services/private/system/optin";
        assertEquals(HttpStatus.UNAUTHORIZED, testRestTemplate.withBasicAuth("admin@shopizer.com", "invalid")
                .postForEntity(path, "{}", String.class).getStatusCode());
        assertEquals(HttpStatus.OK, testRestTemplate.withBasicAuth("admin@shopizer.com", "password")
                .postForEntity(path, "{}", String.class).getStatusCode());
    }

    @Test
    public void healthAndSwaggerRespond() {
        assertEquals("UP", get("/actuator/health").path("status").textValue());
        assertEquals("2.0", get("/v2/api-docs").path("swagger").textValue());
    }

    private HttpHeaders login(String path, String username, String password) {
        ResponseEntity<AuthenticationResponse> reply = testRestTemplate.postForEntity(path,
                new AuthenticationRequest(username, password), AuthenticationResponse.class);
        assertEquals(path, HttpStatus.OK, reply.getStatusCode());
        assertNotNull(reply.getBody());
        String token = reply.getBody().getToken();
        assertNotNull(token);
        assertFalse(token.isEmpty());
        return bearer(token);
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private void denied(ResponseEntity<?> reply) {
        assertTrue("Expected 401 or 403, got " + reply.getStatusCode(),
                reply.getStatusCode() == HttpStatus.UNAUTHORIZED || reply.getStatusCode() == HttpStatus.FORBIDDEN);
    }

    private JsonNode get(String path) {
        return json(HttpMethod.GET, path, null, null, HttpStatus.OK);
    }

    private JsonNode json(HttpMethod method, String path, HttpHeaders headers, Object body, HttpStatus status) {
        ResponseEntity<JsonNode> reply = testRestTemplate.exchange(path, method, new HttpEntity<>(body, headers),
                JsonNode.class);
        assertEquals(method + " " + path + ": " + reply.getBody(), status, reply.getStatusCode());
        assertNotNull(path, reply.getBody());
        return reply.getBody();
    }
}
