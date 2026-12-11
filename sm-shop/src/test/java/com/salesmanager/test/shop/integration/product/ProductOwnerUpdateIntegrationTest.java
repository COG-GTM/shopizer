package com.salesmanager.test.shop.integration.product;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.UUID;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.SpringRunner;

import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.catalog.product.ReadableProduct;
import com.salesmanager.shop.model.catalog.product.product.PersistableProduct;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@RunWith(SpringRunner.class)
public class ProductOwnerUpdateIntegrationTest extends ServicesTestSupport {

    @Test
    public void owningStoreCanUpdateAndReadBackItsProduct() {
        String sku = "own" + UUID.randomUUID().toString().substring(0, 8);
        ReadableProduct existing = sampleProduct(sku);
        PersistableProduct update = product(sku);
        update.setId(existing.getId());
        update.setSku(sku);
        update.setAvailable(true);
        update.setPrice(existing.getPrice());
        update.setQuantity(existing.getQuantity());
        String name = sku + " updated";
        update.getDescriptions().get(0).setName(name);
        update.getDescriptions().get(0).setFriendlyUrl(sku + "-updated");

        ResponseEntity<Void> saved = testRestTemplate.exchange("/api/v1/private/product/{id}?store=DEFAULT",
                HttpMethod.PUT, new HttpEntity<>(update, getHeader()), Void.class, existing.getId());
        assertEquals(HttpStatus.OK, saved.getStatusCode());

        ResponseEntity<ReadableProduct> read = testRestTemplate.getForEntity("/api/v2/product/{sku}?store=DEFAULT",
                ReadableProduct.class, sku);
        assertEquals(HttpStatus.OK, read.getStatusCode());
        assertNotNull(read.getBody());
        assertEquals(existing.getId(), read.getBody().getId());
        assertEquals(name, read.getBody().getDescription().getName());
    }
}
