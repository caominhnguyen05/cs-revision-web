package com.csrevision.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Instant;
import java.util.Date;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Who gets past the security filter. No database is needed to decide that. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:postgresql://127.0.0.1:1/unavailable",
		"spring.datasource.username=none",
		"spring.datasource.password=none" })
class TokenTest {

	private static final TokenIssuer ISSUER;
	private static final ECKey KEY;
	private static final RSAKey RSA_KEY;

	static {
		try {
			ISSUER = new TokenIssuer();
			KEY = TokenIssuer.newKey("key-1");
			RSA_KEY = new RSAKeyGenerator(2048).keyID("rsa").generate();
		} catch (Exception e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	@LocalServerPort
	int port;

	@DynamicPropertySource
	static void trustTheTestIssuer(DynamicPropertyRegistry registry) {
		registry.add("AUTH_URL", ISSUER::url);
	}

	@BeforeEach
	void publishKeys() {
		ISSUER.publish(KEY, RSA_KEY);
	}

	@AfterAll
	static void stopIssuer() {
		ISSUER.close();
	}

	@Test
	void acceptsAValidTokenAndReadsTheUserFromIt() throws Exception {
		var response = get("/test/subject", TokenIssuer.sign(ISSUER.validClaims().build(), KEY));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("user-1");
		assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
				value -> assertThat(value).contains("no-store"));
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
	}

	@Test
	void acceptsWritesWithoutACsrfToken() throws Exception {
		String token = TokenIssuer.sign(ISSUER.validClaims().build(), KEY);
		var request = request("/test/subject", token).POST(BodyPublishers.noBody()).build();

		assertThat(send(request).statusCode()).isEqualTo(204);
	}

	@Test
	void refusesRequestsWithoutABearerToken() throws Exception {
		String token = TokenIssuer.sign(ISSUER.validClaims().build(), KEY);

		assertThat(get("/test/subject", null).statusCode()).isEqualTo(401);
		assertThat(get("/test/subject?access_token=" + token, null).statusCode()).isEqualTo(401);
	}

	static Stream<Arguments> badTokens() throws Exception {
		var otherKey = TokenIssuer.newKey("key-1");
		var unknownKey = TokenIssuer.newKey("unknown");
		var valid = ISSUER.validClaims().build();
		return Stream.of(
				Arguments.of("not a token", "nonsense"),
				Arguments.of("expired", signed(ISSUER.validClaims().expirationTime(secondsFromNow(-90)))),
				Arguments.of("never expires", signed(ISSUER.validClaims().expirationTime(null))),
				Arguments.of("not valid yet", signed(ISSUER.validClaims().notBeforeTime(secondsFromNow(120)))),
				Arguments.of("other issuer", signed(ISSUER.validClaims().issuer("https://example.test"))),
				Arguments.of("no issuer", signed(ISSUER.validClaims().issuer(null))),
				Arguments.of("other audience", signed(ISSUER.validClaims().audience("another-api"))),
				Arguments.of("no audience", signed(ISSUER.validClaims().audience((String) null))),
				Arguments.of("no subject", signed(ISSUER.validClaims().subject(null))),
				Arguments.of("empty subject", signed(ISSUER.validClaims().subject(" "))),
				Arguments.of("forged with another key", TokenIssuer.sign(valid, otherKey)),
				Arguments.of("key that was never published", TokenIssuer.sign(valid, unknownKey)),
				Arguments.of("unsigned", new PlainJWT(valid).serialize()),
				Arguments.of("published key, other algorithm",
						TokenIssuer.sign(valid, JWSAlgorithm.RS256, "rsa", new RSASSASigner(RSA_KEY))),
				Arguments.of("public key used as a shared secret", TokenIssuer.sign(valid, JWSAlgorithm.HS256, "key-1",
						new MACSigner(KEY.toPublicJWK().toJSONString().getBytes()))));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("badTokens")
	void refusesABadToken(String reason, String token) throws Exception {
		assertThat(get("/test/subject", token).statusCode()).isEqualTo(401);
	}

	@Test
	void acceptsOldAndNewKeysDuringARotation() throws Exception {
		assertThat(get("/test/subject", TokenIssuer.sign(ISSUER.validClaims().build(), KEY)).statusCode())
				.isEqualTo(200);

		// The API has cached the first set of keys. A new key makes it look again.
		var newKey = TokenIssuer.newKey("key-2");
		ISSUER.publish(KEY, newKey);

		assertThat(get("/test/subject", TokenIssuer.sign(ISSUER.validClaims().build(), newKey)).statusCode())
				.isEqualTo(200);
		assertThat(get("/test/subject", TokenIssuer.sign(ISSUER.validClaims().build(), KEY)).statusCode())
				.isEqualTo(200);
	}

	@Test
	void showsUnknownPathsOnlyToSignedInUsers() throws Exception {
		assertThat(get("/nope", null).statusCode()).isEqualTo(401);
		assertThat(get("/nope", TokenIssuer.sign(ISSUER.validClaims().build(), KEY)).statusCode()).isEqualTo(404);
	}

	private static String signed(JWTClaimsSet.Builder claims) throws Exception {
		return TokenIssuer.sign(claims.build(), KEY);
	}

	private static Date secondsFromNow(int seconds) {
		return Date.from(Instant.now().plusSeconds(seconds));
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		return send(request(path, token).build());
	}

	private HttpRequest.Builder request(String path, String token) {
		var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
		return token == null ? request : request.header("Authorization", "Bearer " + token);
	}

	private static HttpResponse<String> send(HttpRequest request) throws Exception {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, BodyHandlers.ofString());
		}
	}

	@TestConfiguration
	static class TestEndpoints {

		@RestController
		static class SubjectController {

			@GetMapping("/test/subject")
			String subject(@AuthenticationPrincipal Jwt token) {
				return token.getSubject();
			}

			@PostMapping("/test/subject")
			ResponseEntity<Void> write() {
				return ResponseEntity.noContent().build();
			}
		}
	}
}
