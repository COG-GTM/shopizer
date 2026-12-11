package com.salesmanager.test.shop.integration.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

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

import com.salesmanager.core.business.constants.Constants;
import com.salesmanager.core.model.customer.CustomerGender;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.store.security.AuthenticationRequest;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import com.salesmanager.test.shop.common.ServicesTestSupport;

/**
 * A customer whose user name matches an administrator must not be able to use
 * its customer token on the admin api.
 */
@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@RunWith(SpringRunner.class)
public class CustomerTokenOnAdminApiIntegrationTest extends ServicesTestSupport {

	private static final String ADMIN_USER_NAME = "admin@shopizer.com";
	private static final String CUSTOMER_PASSWORD = "customerPassword123";

	@Test
	public void customerTokenRejectedOnPrivateApi() {
		final HttpHeaders customerHeaders = customerHeaders(ADMIN_USER_NAME);

		final ResponseEntity<String> adminCall = testRestTemplate.exchange("/api/v1/private/users",
				HttpMethod.GET, new HttpEntity<>(customerHeaders), String.class);
		assertFalse("customer token accepted on admin api: " + adminCall.getStatusCode(),
				adminCall.getStatusCode().is2xxSuccessful());

		final ResponseEntity<String> actuatorCall = testRestTemplate.exchange("/actuator",
				HttpMethod.GET, new HttpEntity<>(customerHeaders), String.class);
		assertFalse("customer token accepted on actuator: " + actuatorCall.getStatusCode(),
				actuatorCall.getStatusCode().is2xxSuccessful());

		final ResponseEntity<String> adminTokenCall = testRestTemplate.exchange("/api/v1/private/users",
				HttpMethod.GET, new HttpEntity<>(getHeader()), String.class);
		assertEquals(HttpStatus.OK, adminTokenCall.getStatusCode());

		final ResponseEntity<String> adminActuatorCall = testRestTemplate.exchange("/actuator",
				HttpMethod.GET, new HttpEntity<>(getHeader()), String.class);
		assertEquals(HttpStatus.OK, adminActuatorCall.getStatusCode());
	}

	@Test
	public void adminRefreshDoesNotRevealAdministratorsToCustomerTokens() {
		final ResponseEntity<String> adminSubject = testRestTemplate.exchange("/api/v1/auth/refresh",
				HttpMethod.GET, new HttpEntity<>(customerHeaders(ADMIN_USER_NAME)), String.class);
		final ResponseEntity<String> customerSubject = testRestTemplate.exchange("/api/v1/auth/refresh",
				HttpMethod.GET, new HttpEntity<>(customerHeaders("refresh.customer@example.com")), String.class);
		assertEquals(HttpStatus.BAD_REQUEST, adminSubject.getStatusCode());
		assertEquals(HttpStatus.BAD_REQUEST, customerSubject.getStatusCode());
	}

	private HttpHeaders customerHeaders(final String userName) {
		final PersistableCustomer customer = new PersistableCustomer();
		customer.setEmailAddress(userName);
		customer.setPassword(CUSTOMER_PASSWORD);
		customer.setGender(CustomerGender.M.name());
		customer.setLanguage("en");
		final Address billing = new Address();
		billing.setFirstName("customer");
		billing.setLastName("customer");
		billing.setCountry("BE");
		customer.setBilling(billing);
		customer.setStoreCode(Constants.DEFAULT_STORE);
		testRestTemplate.postForEntity("/api/v1/customer/register", new HttpEntity<>(customer, getHeader()), String.class);

		final ResponseEntity<AuthenticationResponse> login = testRestTemplate.postForEntity("/api/v1/customer/login",
				new HttpEntity<>(new AuthenticationRequest(userName, CUSTOMER_PASSWORD)), AuthenticationResponse.class);
		assertEquals(HttpStatus.OK, login.getStatusCode());

		final HttpHeaders headers = new HttpHeaders();
		headers.add("Authorization", "Bearer " + login.getBody().getToken());
		return headers;
	}

}
