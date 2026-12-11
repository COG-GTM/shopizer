package com.salesmanager.test.shop.integration.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;

import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.salesmanager.shop.store.security.JWTTokenUtil;
import com.salesmanager.shop.store.security.user.JWTUser;

public class JWTTokenUtilTest {

	private JWTTokenUtil jwtTokenUtil;
	private JWTUser user;

	private static String randomKey(int bytes) {
		byte[] key = new byte[bytes];
		new SecureRandom().nextBytes(key);
		return Base64.getEncoder().encodeToString(key);
	}

	private static JWTTokenUtil tokenUtil(String secret) {
		JWTTokenUtil util = new JWTTokenUtil();
		ReflectionTestUtils.setField(util, "secret", secret);
		ReflectionTestUtils.setField(util, "expiration", 3600L);
		ReflectionTestUtils.invokeMethod(util, "validateSecret");
		return util;
	}

	private static void assertSecretRejected(String secret) {
		try {
			tokenUtil(secret);
			fail("JWT secret [" + secret + "] should have been rejected");
		} catch (IllegalStateException expected) {
			// startup must fail
		}
	}

	@Before
	public void setUp() {
		jwtTokenUtil = tokenUtil(randomKey(64));
		user = new JWTUser(1L, "admin@shopizer.com", "a", "b", "admin@shopizer.com", "x", Collections.emptyList(), true, null);
	}

	@Test
	public void missingSecretFailsStartup() {
		assertSecretRejected(null);
		assertSecretRejected("");
		assertSecretRejected("${JWT_SECRET}");
	}

	@Test
	public void placeholderSecretFailsStartup() {
		assertSecretRejected("Token_goes_here");
		assertSecretRejected("changeme");
	}

	@Test
	public void weakSecretFailsStartup() {
		assertSecretRejected(randomKey(32));
		assertSecretRejected("not base64 !!");
	}

	@Test
	public void tokensCarryTheirRealmAudience() {
		assertEquals(JWTTokenUtil.AUDIENCE_ADMIN,
				jwtTokenUtil.getAudienceFromToken(jwtTokenUtil.generateToken(user, JWTTokenUtil.AUDIENCE_ADMIN)));
		assertEquals(JWTTokenUtil.AUDIENCE_CUSTOMER,
				jwtTokenUtil.getAudienceFromToken(jwtTokenUtil.generateToken(user, JWTTokenUtil.AUDIENCE_CUSTOMER)));
	}

	@Test
	public void customerTokenRejectedForAdmin() {
		String customerToken = jwtTokenUtil.generateToken(user, JWTTokenUtil.AUDIENCE_CUSTOMER);
		assertTrue(jwtTokenUtil.validateToken(customerToken, user, JWTTokenUtil.AUDIENCE_CUSTOMER));
		assertFalse(jwtTokenUtil.validateToken(customerToken, user, JWTTokenUtil.AUDIENCE_ADMIN));
		assertFalse(jwtTokenUtil.canTokenBeRefreshedWithGrace(customerToken, null, JWTTokenUtil.AUDIENCE_ADMIN));
		assertEquals(JWTTokenUtil.AUDIENCE_CUSTOMER,
				jwtTokenUtil.getAudienceFromToken(jwtTokenUtil.refreshToken(customerToken)));
	}

	@Test
	public void adminTokenRejectedForCustomer() {
		String adminToken = jwtTokenUtil.generateToken(user, JWTTokenUtil.AUDIENCE_ADMIN);
		assertTrue(jwtTokenUtil.validateToken(adminToken, user, JWTTokenUtil.AUDIENCE_ADMIN));
		assertFalse(jwtTokenUtil.validateToken(adminToken, user, JWTTokenUtil.AUDIENCE_CUSTOMER));
		assertFalse(jwtTokenUtil.canTokenBeRefreshed(adminToken, null, JWTTokenUtil.AUDIENCE_CUSTOMER));
	}

	@Test(expected = io.jsonwebtoken.SignatureException.class)
	public void tokenSignedWithAnotherKeyRejected() {
		String forged = tokenUtil(randomKey(64)).generateToken(user, JWTTokenUtil.AUDIENCE_ADMIN);
		jwtTokenUtil.validateToken(forged, user, JWTTokenUtil.AUDIENCE_ADMIN);
	}

}
