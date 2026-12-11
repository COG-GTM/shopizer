package com.salesmanager.test.shop.integration.security;

import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsNot.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.constants.Constants;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.catalog.product.PersistableProductReview;
import com.salesmanager.shop.model.catalog.product.ProductDescription;
import com.salesmanager.shop.model.catalog.product.ReadableImage;
import com.salesmanager.shop.model.catalog.product.ReadableProduct;
import com.salesmanager.shop.model.catalog.product.product.PersistableProduct;
import com.salesmanager.shop.model.catalog.product.group.ProductGroup;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.model.references.PersistableAddress;
import com.salesmanager.shop.model.store.PersistableMerchantStore;
import com.salesmanager.shop.populator.customer.CustomerPopulator;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import com.salesmanager.test.shop.common.ServicesTestSupport;

/**
 * Regression tests: ids taken from the request body or path must not let a caller act on
 * another store's (or another customer's) data, and public reviews must not expose reviewer PII.
 */
@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@RunWith(SpringRunner.class)
public class StoreOwnershipIntegrationTest extends ServicesTestSupport {

	@Inject
	private CustomerPopulator customerPopulator;

	@Inject
	private MerchantStoreService merchantStoreService;

	@Inject
	private LanguageService languageService;

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static String unique(String prefix) {
		return prefix + Long.toString(System.nanoTime() % 1000000000L, 36);
	}

	private AuthenticationResponse register(String email, String firstName, String lastName, Long bodyId) {
		PersistableCustomer customer = new PersistableCustomer();
		customer.setId(bodyId);
		customer.setEmailAddress(email);
		customer.setPassword("clear123");
		customer.setLanguage("en");
		Address billing = new Address();
		billing.setFirstName(firstName);
		billing.setLastName(lastName);
		billing.setCountry("CA");
		customer.setBilling(billing);
		customer.setStoreCode(Constants.DEFAULT_STORE);
		ResponseEntity<AuthenticationResponse> response = testRestTemplate.postForEntity("/api/v1/customer/register",
				new HttpEntity<>(customer, getHeader()), AuthenticationResponse.class);
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		return response.getBody();
	}

	private HttpHeaders bearer(String token) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.add("Authorization", "Bearer " + token);
		return headers;
	}

	private String createStore() {
		String code = unique("st");
		PersistableAddress address = new PersistableAddress();
		address.setAddress("1 Test street");
		address.setPostalCode("12345");
		address.setCountry("US");
		address.setCity("Test city");
		address.setStateProvince("FL");
		PersistableMerchantStore store = new PersistableMerchantStore();
		store.setCode(code);
		store.setCurrency("CAD");
		store.setDefaultLanguage("en");
		store.setEmail("store@test.com");
		store.setName(code);
		store.setPhone("000-000-0000");
		store.setSupportedLanguages(Arrays.asList("en"));
		store.setAddress(address);
		ResponseEntity<Void> response = testRestTemplate.exchange("/api/v1/private/store/", HttpMethod.POST,
				new HttpEntity<>(store, getHeader()), Void.class);
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		return code;
	}

	private ReadableProduct readProduct(String sku) {
		ResponseEntity<ReadableProduct> response = testRestTemplate.exchange(
				"/api/v2/product/" + sku + "?store=" + Constants.DEFAULT_STORE, HttpMethod.GET,
				new HttpEntity<>(getHeader()), ReadableProduct.class);
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		return response.getBody();
	}

	private PersistableProduct renamed(ReadableProduct existing, String name) {
		PersistableProduct product = product(existing.getSku());
		product.setId(existing.getId());
		product.setSku(existing.getSku());
		product.setPrice(existing.getPrice());
		product.setQuantity(existing.getQuantity());
		product.setAvailable(true);
		ProductDescription description = product.getDescriptions().get(0);
		description.setName(name);
		description.setFriendlyUrl(unique("url"));
		return product;
	}

	private List<ReadableImage> images(Long productId) {
		ResponseEntity<List<ReadableImage>> response = testRestTemplate.exchange(
				"/api/v1/product/" + productId + "/images?store=" + Constants.DEFAULT_STORE, HttpMethod.GET,
				new HttpEntity<>(getHeader()), new ParameterizedTypeReference<List<ReadableImage>>() {
				});
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		return response.getBody();
	}

	private boolean groupExists(String code) {
		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/product/groups?store=" + Constants.DEFAULT_STORE, HttpMethod.GET,
				new HttpEntity<>(getHeader()), String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		return response.getBody().contains("\"" + code + "\"");
	}

	private String createGroup(String storeCode) {
		ProductGroup group = new ProductGroup();
		group.setCode(unique("grp"));
		group.setActive(true);
		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/products/group?store=" + storeCode, HttpMethod.POST,
				new HttpEntity<>(group, getHeader()), String.class);
		assertTrue(response.getStatusCode().is2xxSuccessful());
		return group.getCode();
	}

	/** POST /api/v1/customer/register must not reuse a body-supplied id of an existing customer. */
	@Test
	public void registerWithExistingCustomerIdCreatesNewCustomer() {
		String victimEmail = unique("victim") + "@test.com";
		AuthenticationResponse victim = register(victimEmail, "Victim", "Account", null);
		assertNotNull(victim.getId());

		AuthenticationResponse attacker = register(unique("attacker") + "@test.com", "Other", "Account",
				victim.getId());
		assertThat(attacker.getId(), not(victim.getId()));

		ResponseEntity<AuthenticationResponse> login = testRestTemplate.postForEntity("/api/v1/customer/login",
				new HttpEntity<>(new com.salesmanager.shop.store.security.AuthenticationRequest(victimEmail,
						"clear123")),
				AuthenticationResponse.class);
		assertThat(login.getStatusCode(), is(HttpStatus.OK));
		assertEquals(victim.getId(), login.getBody().getId());
	}

	/** PUT /api/v1/private/customer/{id} must not update a customer of another store. */
	@Test
	public void adminUpdateOfAnotherStoreCustomerIsNotFound() {
		String victimEmail = unique("owned") + "@test.com";
		AuthenticationResponse victim = register(victimEmail, "Owned", "Account", null);
		String otherStore = createStore();

		PersistableCustomer update = new PersistableCustomer();
		update.setEmailAddress(victimEmail);
		update.setPassword("changed123");
		update.setLanguage("en");
		Address billing = new Address();
		billing.setFirstName("Owned");
		billing.setLastName("Account");
		billing.setCountry("CA");
		update.setBilling(billing);
		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/customer/" + victim.getId() + "?store=" + otherStore, HttpMethod.PUT,
				new HttpEntity<>(update, getHeader()), String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.NOT_FOUND));

		ResponseEntity<AuthenticationResponse> login = testRestTemplate.postForEntity("/api/v1/customer/login",
				new HttpEntity<>(new com.salesmanager.shop.store.security.AuthenticationRequest(victimEmail,
						"clear123")),
				AuthenticationResponse.class);
		assertThat(login.getStatusCode(), is(HttpStatus.OK));
	}

	/** Anonymous checkout builds its customer with CustomerPopulator on a new entity: a body id must be ignored. */
	@Test
	public void customerPopulatorIgnoresBodyIdOnNewCustomer() throws Exception {
		MerchantStore store = merchantStoreService.getByCode(Constants.DEFAULT_STORE);
		PersistableCustomer source = new PersistableCustomer();
		source.setId(1L);
		source.setEmailAddress(unique("anon") + "@test.com");
		source.setLanguage("en");
		Address billing = new Address();
		billing.setFirstName("Anon");
		billing.setLastName("Buyer");
		billing.setCountry("CA");
		source.setBilling(billing);

		Customer target = customerPopulator.populate(source, new Customer(), store, languageService.getByCode("en"));
		assertNull(target.getId());
	}

	/** PUT /api/v1/private/product/{id} must not overwrite or re-parent another store's product. */
	@Test
	public void updateProductOfAnotherStoreIsNotFound() {
		ReadableProduct victim = sampleProduct(unique("pv"));
		String otherStore = createStore();

		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/product/" + victim.getId() + "?store=" + otherStore, HttpMethod.PUT,
				new HttpEntity<>(renamed(victim, "hijacked"), getHeader()), String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.NOT_FOUND));

		ReadableProduct after = readProduct(victim.getSku());
		assertThat(after.getDescription().getName(), not("hijacked"));
	}

	/** PUT /api/v1/private/product/{id} for a product that does not exist must be a 404, not a 500. */
	@Test
	public void updateMissingProductIsNotFound() {
		ReadableProduct existing = sampleProduct(unique("pm"));
		PersistableProduct missing = renamed(existing, "missing");
		missing.setId(987654321L);

		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/product/987654321?store=" + Constants.DEFAULT_STORE, HttpMethod.PUT,
				new HttpEntity<>(missing, getHeader()), String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.NOT_FOUND));
	}

	/** PUT /api/v1/private/product/{id} with a different body id must stop before saving. */
	@Test
	public void updateProductWithMismatchedIdsDoesNotSave() {
		ReadableProduct target = sampleProduct(unique("pa"));
		ReadableProduct other = sampleProduct(unique("pb"));

		ResponseEntity<String> response = testRestTemplate.exchange(
				"/api/v1/private/product/" + other.getId() + "?store=" + Constants.DEFAULT_STORE, HttpMethod.PUT,
				new HttpEntity<>(renamed(target, "mismatch"), getHeader()), String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.BAD_REQUEST));

		assertThat(readProduct(target.getSku()).getDescription().getName(), not("mismatch"));
	}

	/** DELETE /api/v1/auth/product/images/{id} (customer token) and cross-store admin deletes must fail. */
	@Test
	public void deleteProductImageIsStoreScoped() {
		ReadableProduct product = sampleProduct(unique("pi"));

		HttpHeaders multipart = getHeader();
		multipart.setContentType(MediaType.MULTIPART_FORM_DATA);
		MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
		body.add("file", new ClassPathResource("image.jpg"));
		ResponseEntity<String> upload = testRestTemplate.exchange(
				"/api/v1/private/product/" + product.getId() + "/image?store=" + Constants.DEFAULT_STORE,
				HttpMethod.POST, new HttpEntity<>(body, multipart), String.class);
		assertTrue(upload.getStatusCode().is2xxSuccessful());

		List<ReadableImage> images = images(product.getId());
		assertEquals(1, images.size());
		Long imageId = images.get(0).getId();

		AuthenticationResponse customer = register(unique("img") + "@test.com", "Image", "Tester", null);
		ResponseEntity<String> customerDelete = testRestTemplate.exchange(
				"/api/v1/auth/product/images/" + imageId + "?store=" + Constants.DEFAULT_STORE, HttpMethod.DELETE,
				new HttpEntity<>(bearer(customer.getToken())), String.class);
		assertFalse(customerDelete.getStatusCode().is2xxSuccessful());
		assertEquals(1, images(product.getId()).size());

		String otherStore = createStore();
		ResponseEntity<String> crossStoreDelete = testRestTemplate.exchange(
				"/api/v1/private/product/image/" + imageId + "?store=" + otherStore, HttpMethod.DELETE,
				new HttpEntity<>(getHeader()), String.class);
		assertThat(crossStoreDelete.getStatusCode(), is(HttpStatus.NOT_FOUND));
		assertEquals(1, images(product.getId()).size());

		ResponseEntity<String> ownerDelete = testRestTemplate.exchange(
				"/api/v1/private/product/image/" + imageId + "?store=" + Constants.DEFAULT_STORE, HttpMethod.DELETE,
				new HttpEntity<>(getHeader()), String.class);
		assertThat(ownerDelete.getStatusCode(), is(HttpStatus.OK));
		assertEquals(0, images(product.getId()).size());
	}

	/** DELETE of a product group requires an authenticated store admin. */
	@Test
	public void deleteProductGroupRequiresAuthentication() {
		String code = createGroup(Constants.DEFAULT_STORE);

		ResponseEntity<String> anonymousLegacy = testRestTemplate.exchange(
				"/api/v1/products/group/" + code + "?store=" + Constants.DEFAULT_STORE, HttpMethod.DELETE,
				HttpEntity.EMPTY, String.class);
		assertFalse(anonymousLegacy.getStatusCode().is2xxSuccessful());
		ResponseEntity<String> anonymousPrivate = testRestTemplate.exchange(
				"/api/v1/private/products/group/" + code + "?store=" + Constants.DEFAULT_STORE, HttpMethod.DELETE,
				HttpEntity.EMPTY, String.class);
		assertFalse(anonymousPrivate.getStatusCode().is2xxSuccessful());
		assertTrue(groupExists(code));

		ResponseEntity<String> adminDelete = testRestTemplate.exchange(
				"/api/v1/private/products/group/" + code + "?store=" + Constants.DEFAULT_STORE, HttpMethod.DELETE,
				new HttpEntity<>(getHeader()), String.class);
		assertThat(adminDelete.getStatusCode(), is(HttpStatus.OK));
		assertFalse(groupExists(code));
	}

	/** Adding / removing another store's product to a group is not found. */
	@Test
	public void productGroupMembershipIsStoreScoped() {
		ReadableProduct product = sampleProduct(unique("pg"));
		String otherStore = createStore();
		String code = createGroup(otherStore);

		ResponseEntity<String> add = testRestTemplate.exchange(
				"/api/v1/private/products/" + product.getId() + "/group/" + code + "?store=" + otherStore,
				HttpMethod.POST, new HttpEntity<>(getHeader()), String.class);
		assertThat(add.getStatusCode(), is(HttpStatus.NOT_FOUND));

		ResponseEntity<String> remove = testRestTemplate.exchange(
				"/api/v1/private/products/" + product.getId() + "/group/" + code + "?store=" + otherStore,
				HttpMethod.DELETE, new HttpEntity<>(getHeader()), String.class);
		assertThat(remove.getStatusCode(), is(HttpStatus.NOT_FOUND));
	}

	/** GET /api/v1/product/{id}/reviews is public and must expose only a minimal reviewer. */
	@Test
	public void publicReviewsDoNotExposeReviewerPii() throws Exception {
		ReadableProduct product = sampleProduct(unique("pr"));
		String email = unique("reviewer") + "@test.com";
		AuthenticationResponse reviewer = register(email, "Review", "Writer", null);

		PersistableProductReview review = new PersistableProductReview();
		review.setCustomerId(reviewer.getId());
		review.setProductId(product.getId());
		review.setLanguage("en");
		review.setRating(4D);
		review.setDescription("Good product");
		review.setDate("2021-06-06");
		ResponseEntity<String> created = testRestTemplate.postForEntity(
				"/api/v1/private/products/" + product.getId() + "/reviews?store=" + Constants.DEFAULT_STORE,
				new HttpEntity<>(review, getHeader()), String.class);
		assertThat(created.getStatusCode(), is(HttpStatus.CREATED));

		ResponseEntity<String> response = testRestTemplate.getForEntity(
				"/api/v1/product/" + product.getId() + "/reviews?store=" + Constants.DEFAULT_STORE, String.class);
		assertThat(response.getStatusCode(), is(HttpStatus.OK));
		assertFalse(response.getBody().contains(email));

		JsonNode reviews = MAPPER.readTree(response.getBody());
		assertEquals(1, reviews.size());
		JsonNode customer = reviews.get(0).get("customer");
		assertEquals(reviewer.getId().longValue(), customer.get("id").asLong());
		assertEquals("Review W.", customer.get("displayName").asText());
		for (String field : Arrays.asList("emailAddress", "userName", "billing", "delivery", "phone",
				"attributes", "groups", "firstName", "lastName")) {
			assertFalse("public review leaks " + field, customer.has(field));
		}
	}

}
