package com.csrevision.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/** Stands in for the Next.js app: publishes keys and signs tokens. */
public final class TokenIssuer implements AutoCloseable {

	private final HttpServer server;
	private volatile List<JWK> published = List.of();

	public TokenIssuer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/auth/jwks", exchange -> {
			byte[] body = new JWKSet(published).toString(true).getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
	}

	public String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	public void publish(JWK... keys) {
		published = List.of(keys);
	}

	/** Claims the API accepts. Tests change one of them at a time. */
	public JWTClaimsSet.Builder validClaims() {
		Instant now = Instant.now();
		return new JWTClaimsSet.Builder()
				.issuer(url())
				.audience("cs-revision-api")
				.subject("user-1")
				.issueTime(Date.from(now))
				.expirationTime(Date.from(now.plusSeconds(300)));
	}

	public static ECKey newKey(String id) throws JOSEException {
		return new ECKeyGenerator(Curve.P_256).keyID(id).generate();
	}

	public static String sign(JWTClaimsSet claims, ECKey key) throws JOSEException {
		return sign(claims, JWSAlgorithm.ES256, key.getKeyID(), new ECDSASigner(key));
	}

	static String sign(JWTClaimsSet claims, JWSAlgorithm algorithm, String keyId, JWSSigner signer)
			throws JOSEException {
		var token = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(keyId).build(), claims);
		token.sign(signer);
		return token.serialize();
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
