package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** It is one second before midnight in UTC, and already 1 March further east. */
class AttemptDateTest extends ApiTest {

	@ParameterizedTest
	@CsvSource({ "2027-02-28,201,200", "2027-03-01,201,200", "2027-03-02,400,400" })
	void acceptsADateUpToTomorrowInUtc(String date, int saved, int edited) throws Exception {
		String user = createUser();
		String path = "/api/v1/me/attempts/";
		String attempt = "{\"paperId\":\"0478_s24_qp_11\",\"marks\":1,\"attemptedOn\":\"%s\"}";
		UUID id = UUID.randomUUID();

		assertThat(send("PUT", path + UUID.randomUUID(), user, attempt.formatted(date)).statusCode()).isEqualTo(saved);

		send("PUT", path + id, user, attempt.formatted("2027-01-01"));
		assertThat(send("PATCH", path + id, user, "{\"marks\":1,\"attemptedOn\":\"" + date + "\"}").statusCode())
				.isEqualTo(edited);
	}

	@TestConfiguration
	static class FixedClock {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(Instant.parse("2027-02-28T23:59:59Z"), ZoneOffset.UTC);
		}
	}
}
