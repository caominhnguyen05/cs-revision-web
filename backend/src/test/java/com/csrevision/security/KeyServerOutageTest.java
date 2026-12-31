package com.csrevision.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jwt.JWTClaimsSet;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Nothing listens on port 1, so the API can reach neither the keys nor the database. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"AUTH_URL=http://127.0.0.1:1",
		"spring.datasource.url=jdbc:postgresql://127.0.0.1:1/unavailable",
		"spring.datasource.username=none",
		"spring.datasource.password=none" })
class KeyServerOutageTest {

	@LocalServerPort
	int port;

	/** Not 401: the caller's token may be fine, so nobody should be signed out. */
	@Test
	void reportsAServerErrorWithoutDetails() throws Exception {
		String token = TokenIssuer.sign(new JWTClaimsSet.Builder().subject("user-1").build(), TokenIssuer.newKey("key-1"));
		var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/nope"))
				.header("Authorization", "Bearer " + token)
				.build();

		try (HttpClient client = HttpClient.newHttpClient()) {
			var response = client.send(request, BodyHandlers.ofString());
			assertThat(response.statusCode()).isEqualTo(500);
			assertThat(response.body()).doesNotContain("127.0.0.1", "Exception");
		}
	}
}
