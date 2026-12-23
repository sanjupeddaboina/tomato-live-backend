package com.tomato.live;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.SecureRandom;
import java.util.Base64;

@SpringBootTest
class TomatoLiveApplicationTests {

	private static final String TEST_JWT_SECRET =
			generateTestSecret();

	@DynamicPropertySource
	static void configureTestProperties(
			DynamicPropertyRegistry registry) {

		registry.add(
				"tomato.jwt.secret",
				() -> TEST_JWT_SECRET
		);

		registry.add(
				"tomato.payment.webhook-secret",
				() -> "local-payment-test-secret"
		);
	}

	private static String generateTestSecret() {

		byte[] key = new byte[32];

		new SecureRandom().nextBytes(key);

		return Base64.getEncoder().encodeToString(key);
	}

	@Test
	void contextLoads() {
	}
}