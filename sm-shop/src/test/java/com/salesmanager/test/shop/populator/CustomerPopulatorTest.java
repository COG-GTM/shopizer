package com.salesmanager.test.shop.populator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.populator.customer.CustomerPopulator;

@RunWith(MockitoJUnitRunner.class)
public class CustomerPopulatorTest {

    @Mock
    private CountryService countryService;

    @Mock
    private ZoneService zoneService;

    @InjectMocks
    private CustomerPopulator populator;

    @Test
    public void requestUpdatesFieldsWithoutReplacingEntityIdentity() throws Exception {
        Customer existing = new Customer();
        existing.setId(17L);
        PersistableCustomer request = new PersistableCustomer();
        request.setId(42L);
        request.setEmailAddress("updated@example.test");

        Customer updated = populator.populate(request, existing, new MerchantStore(), new Language());

        assertEquals(Long.valueOf(17L), updated.getId());
        assertEquals(request.getEmailAddress(), updated.getEmailAddress());
    }

    @Test
    public void newEntityKeepsItsUnassignedIdentity() throws Exception {
        PersistableCustomer request = new PersistableCustomer();
        request.setId(42L);

        Customer created = populator.populate(request, new MerchantStore(), new Language());

        assertNull(created.getId());
    }
}
