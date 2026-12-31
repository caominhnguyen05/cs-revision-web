package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Nothing listens on port 1, so every connection attempt fails. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:postgresql://127.0.0.1:1/unavailable",
		"spring.datasource.username=none",
		"spring.datasource.password=none",
		"spring.datasource.hikari.connection-timeout=1000" })
class DatabaseOutageTest {

	@LocalServerPort
	int port;

	@Test
	void staysAliveButIsNotReady() throws Exception {
		assertThat(HttpProbe.get(port, "/actuator/health/liveness").statusCode()).isEqualTo(200);

		var readiness = HttpProbe.get(port, "/actuator/health/readiness");
		assertThat(readiness.statusCode()).isEqualTo(503);
		assertThat(readiness.body()).isEqualTo("{\"status\":\"DOWN\"}");
	}
}
