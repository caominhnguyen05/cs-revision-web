package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalServerPort;

class HealthTest extends LocalDatabaseTest {

	@LocalServerPort
	int port;

	@ParameterizedTest
	@ValueSource(strings = { "/actuator/health/liveness", "/actuator/health/readiness" })
	void reportsOnlyTheStatus(String path) throws Exception {
		var response = HttpProbe.get(port, path);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
	}

	@ParameterizedTest
	@ValueSource(strings = { "env", "beans", "configprops", "heapdump", "loggers", "metrics", "shutdown" })
	void hidesOtherManagementEndpoints(String endpoint) throws Exception {
		assertThat(HttpProbe.get(port, "/actuator/" + endpoint).statusCode()).isEqualTo(404);
	}

	@Test
	void unknownPathsReturn404() throws Exception {
		assertThat(HttpProbe.get(port, "/nope").statusCode()).isEqualTo(404);
	}
}
