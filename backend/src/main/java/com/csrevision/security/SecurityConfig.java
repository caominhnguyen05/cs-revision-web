package com.csrevision.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

/**
 * Every request needs a token from the Next.js app, except health checks and the
 * public paper listing and search.
 * application.yaml sets the trusted issuer, audience, algorithm and key URL.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

	@Bean
	SecurityFilterChain api(HttpSecurity http) throws Exception {
		return http
				.authorizeHttpRequests(requests -> requests
						// Otherwise a server error would reach the caller as 401.
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers("/actuator/health/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/v1/papers", "/api/v1/papers/search").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(server -> server.jwt(Customizer.withDefaults()))
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// Browsers never attach the token by themselves, so CSRF does not apply.
				.csrf(AbstractHttpConfigurer::disable)
				.build();
	}

	/** Without this, a token that has no expiry would be valid forever. */
	@Bean
	OAuth2TokenValidator<Jwt> hasExpiry() {
		return new JwtClaimValidator<Object>(JwtClaimNames.EXP, expiry -> expiry != null);
	}

	/** The subject is the user ID that every query is limited to. */
	@Bean
	OAuth2TokenValidator<Jwt> hasSubject() {
		return new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText);
	}
}
