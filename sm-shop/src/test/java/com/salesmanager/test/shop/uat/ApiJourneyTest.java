package com.salesmanager.test.shop.uat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.util.Map;
import java.util.UUID;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.SpringRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.constants.Constants;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.business.utils.CoreConfiguration;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.shop.model.order.ReadableOrderTotalSummary;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@RunWith(SpringRunner.class)
public class ApiJourneyTest extends ServicesTestSupport {

    @Autowired
    private CoreConfiguration coreConfiguration;

    @Autowired
    private MerchantStoreService merchantStoreService;

    @Autowired
    private MerchantConfigurationService merchantConfigurationService;

    @Test
    public void adminSignsInAndReadsStoreAdministration() {
        String path = "/api/v1/private/store/DEFAULT";
        assertDenied(path, HttpHeaders.EMPTY);
        JsonNode login = request(HttpMethod.POST, "/api/v1/private/login", HttpHeaders.EMPTY,
                Map.of("username", "admin@shopizer.com", "password", "password"), OK);
        JsonNode store = request(HttpMethod.GET, path, bearer(token(login)), null, OK);
        assertEquals("DEFAULT", store.path("code").asText());
    }

    @Test
    public void shopperRegistersSignsInAndReadsTheirProfile() {
        String path = "/api/v1/auth/customer/profile";
        String email = "shopper-" + UUID.randomUUID() + "@example.test";
        assertDenied(path, HttpHeaders.EMPTY);
        JsonNode registration = register(email);
        assertEquals(email, request(HttpMethod.GET, path, bearer(token(registration)), null, OK)
                .path("emailAddress").asText());
        JsonNode login = request(HttpMethod.POST, "/api/v1/customer/login", HttpHeaders.EMPTY,
                Map.of("username", email, "password", "checkout123"), OK);
        assertEquals(email, request(HttpMethod.GET, path, bearer(token(login)), null, OK)
                .path("emailAddress").asText());
    }

    @Test
    public void guestBrowsesCatalogAndUpdatesCart() {
        String sku = "uat-" + UUID.randomUUID();
        sampleProduct(sku);
        assertEquals("DEFAULT", publicGet("/api/v1/store/DEFAULT").path("code").asText());
        assertTrue(publicGet("/api/v1/category").path("categories").isArray());
        assertTrue(publicGet("/api/v2/products").path("products").isArray());
        assertEquals(sku, publicGet("/api/v2/product/" + sku).path("sku").asText());

        JsonNode cart = request(HttpMethod.POST, "/api/v1/cart", HttpHeaders.EMPTY,
                Map.of("product", sku, "quantity", 1), CREATED);
        String code = cart.path("code").asText();
        assertTrue(!code.isEmpty());
        assertEquals(1, cart.path("quantity").asInt());
        String cartPath = "/api/v1/cart/" + code;
        request(HttpMethod.PUT, cartPath, HttpHeaders.EMPTY, Map.of("product", sku, "quantity", 2), CREATED);
        JsonNode updated = publicGet(cartPath);
        assertEquals(code, updated.path("code").asText());
        assertEquals(2, updated.path("quantity").asInt());
    }

    @Test
    public void signedInShopperCanPlaceAndReadBackAnOrder() throws Exception {
        MerchantStore store = merchantStoreService.getByCode(Constants.DEFAULT_STORE);
        MerchantConfiguration previous = merchantConfigurationService.getMerchantConfiguration(
                Constants.PAYMENT_MODULES, store);
        try {
            placeAndReadBackAnOrder();
        } finally {
            if (previous != null) {
                merchantConfigurationService.saveOrUpdate(previous);
            } else {
                MerchantConfiguration created = merchantConfigurationService.getMerchantConfiguration(
                        Constants.PAYMENT_MODULES, store);
                if (created != null) {
                    merchantConfigurationService.delete(created);
                }
            }
        }
    }

    private void placeAndReadBackAnOrder() {
        String sku = "uat-" + UUID.randomUUID();
        sampleProduct(sku);
        HttpHeaders customer = bearer(token(register(UUID.randomUUID() + "@example.test")));
        request(HttpMethod.POST, "/api/v1/private/modules/payment", getHeader(),
                Map.of("code", "moneyorder", "active", true,
                        "integrationKeys", Map.of("address", "1 Test Street")), OK);

        String currency = publicGet("/api/v1/store/DEFAULT").path("currency").asText();
        JsonNode cart = request(HttpMethod.POST, "/api/v1/cart", HttpHeaders.EMPTY,
                Map.of("product", sku, "quantity", 1), CREATED);
        String code = cart.path("code").asText();
        ResponseEntity<ReadableOrderTotalSummary> total = testRestTemplate.getForEntity(
                "/api/v1/cart/" + code + "/total", ReadableOrderTotalSummary.class);
        assertEquals(OK, total.getStatusCode());
        String amount = total.getBody().getTotals().stream()
                .filter(line -> Constants.OT_TOTAL_MODULE_CODE.equals(line.getModule()))
                .findFirst().orElseThrow().getValue().toPlainString();
        JsonNode confirmation;
        Object previous = coreConfiguration.getProperties().setProperty("ORDER_EMAIL_API", "false");
        try {
            confirmation = request(HttpMethod.POST, "/api/v1/auth/cart/" + code + "/checkout", customer,
                    Map.of("currency", currency, "customerAgreement", true, "payment",
                            Map.of("amount", amount, "paymentType", "MONEYORDER", "paymentModule", "moneyorder",
                                    "transactionType", "AUTHORIZECAPTURE")), OK);
        } finally {
            if (previous == null) {
                coreConfiguration.getProperties().remove("ORDER_EMAIL_API");
            } else {
                coreConfiguration.getProperties().put("ORDER_EMAIL_API", previous);
            }
        }
        assertTrue(confirmation.path("id").isIntegralNumber());
        JsonNode order = request(HttpMethod.GET, "/api/v1/auth/orders/" + confirmation.path("id").asLong(),
                customer, null, OK);
        assertEquals(confirmation.path("id"), order.path("id"));
        assertEquals(sku, order.path("products").path(0).path("sku").asText());
    }

    @Test
    public void legacyServicesStillUseBasicAuthentication() {
        String path = "/services/private/system/optin";
        assertEquals(UNAUTHORIZED, testRestTemplate.withBasicAuth("admin@shopizer.com", "wrong-password")
                .postForEntity(path, "{}", String.class).getStatusCode());
        assertEquals(OK, testRestTemplate.withBasicAuth("admin@shopizer.com", "password")
                .postForEntity(path, "{}", String.class).getStatusCode());
    }

    @Test
    public void guestCanReadHealthAndSwaggerDocs() {
        assertEquals("UP", publicGet("/actuator/health").path("status").asText());
        JsonNode docs = publicGet("/v2/api-docs");
        assertEquals("2.0", docs.path("swagger").asText());
        assertTrue(docs.path("paths").has("/api/v1/customer/login"));
    }

    private void assertDenied(String path, HttpHeaders headers) {
        HttpStatus status = testRestTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers),
                String.class).getStatusCode();
        assertTrue(path + " returned " + status, status == UNAUTHORIZED || status == HttpStatus.FORBIDDEN);
    }

    private JsonNode publicGet(String path) {
        return request(HttpMethod.GET, path, HttpHeaders.EMPTY, null, OK);
    }

    private JsonNode register(String email) {
        return request(HttpMethod.POST, "/api/v1/customer/register", HttpHeaders.EMPTY,
                Map.of("emailAddress", email, "password", "checkout123", "language", "en", "gender", "M",
                        "storeCode", "DEFAULT", "billing", Map.of("firstName", "Test", "lastName", "Shopper",
                                "country", "BE", "address", "1 Test Street", "city", "Brussels",
                                "postalCode", "1000")), OK);
    }

    private JsonNode request(HttpMethod method, String path, HttpHeaders headers, Object body, HttpStatus expected) {
        ResponseEntity<JsonNode> response = testRestTemplate.exchange(path, method, new HttpEntity<>(body, headers),
                JsonNode.class);
        assertEquals(method + " " + path, expected, response.getStatusCode());
        return response.getBody();
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private static String token(JsonNode response) {
        assertTrue(response.path("id").isIntegralNumber());
        assertTrue(response.path("token").isTextual() && !response.path("token").asText().isEmpty());
        return response.path("token").asText();
    }
}
