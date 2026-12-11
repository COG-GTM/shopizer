package com.salesmanager.test.shop.populator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.review.ProductReview;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.shop.model.catalog.product.ReadableProductReview;
import com.salesmanager.shop.populator.catalog.ReadableProductReviewPopulator;

public class ReadableProductReviewPopulatorTest {

    @Test
    public void reviewerWithoutSurnameUsesOnlyTrimmedGivenName() throws Exception {
        Billing billing = new Billing();
        billing.setFirstName("  Alex  ");
        billing.setLastName("   ");
        billing.setTelephone("555-0100");
        Customer customer = new Customer();
        customer.setId(17L);
        customer.setBilling(billing);
        customer.setEmailAddress("alex@example.test");
        ProductReview source = new ProductReview();
        source.setProduct(new Product());
        source.setCustomer(customer);

        ReadableProductReview review = new ReadableProductReviewPopulator()
                .populate(source, new ReadableProductReview(), null, null);
        JsonNode author = new ObjectMapper().valueToTree(review.getCustomer());

        assertEquals(2, author.size());
        assertTrue(author.path("id").isIntegralNumber());
        assertEquals(17L, author.path("id").longValue());
        assertEquals("Alex", author.path("displayName").textValue());
    }
}
