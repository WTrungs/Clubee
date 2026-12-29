package com.clubee.server.common.config;

import com.clubee.server.common.security.AccountGate;
import com.clubee.server.common.security.ActiveAccountFilter;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	CsrfTokenRepository csrfTokenRepository() {
		return CookieCsrfTokenRepository.withHttpOnlyFalse();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			SecurityContextRepository securityContextRepository,
			CsrfTokenRepository csrfTokenRepository,
			ProblemAuthenticationEntryPoint authenticationEntryPoint,
			ProblemAccessDeniedHandler accessDeniedHandler,
			ObjectProvider<AccountGate> accountGate) throws Exception {
		http
			.securityContext(context -> context.securityContextRepository(securityContextRepository))
			.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.POST,
					"/api/v1/auth/register",
					"/api/v1/auth/login",
					"/api/v1/auth/logout",
					"/api/v1/auth/email-verification-requests",
					"/api/v1/auth/email-verifications/*/completion",
					"/api/v1/auth/password-reset-requests",
					"/api/v1/auth/password-resets/*/completion")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/auth/password-resets/*")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/school/faculties", "/api/v1/school/locations")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/public/**")
				.permitAll()
				.requestMatchers(HttpMethod.POST,
					"/api/v1/public/events/*/guest-registrations",
					"/api/v1/public/guest-passes/*/cancellation")
				.permitAll()
				.requestMatchers(
					"/actuator/health",
					"/actuator/health/**",
					"/v3/api-docs",
					"/v3/api-docs/**",
					"/swagger-ui.html",
					"/swagger-ui/**")
				.permitAll()
				.anyRequest().authenticated())
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(authenticationEntryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.logout(logout -> logout
				.logoutUrl("/api/v1/auth/logout")
				.logoutSuccessHandler(logoutSuccessHandler(csrfTokenRepository)))
			.requestCache(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable);
		accountGate.ifAvailable(
			gate -> http.addFilterBefore(new ActiveAccountFilter(gate), AnonymousAuthenticationFilter.class));
		return http.build();
	}

	private LogoutSuccessHandler logoutSuccessHandler(CsrfTokenRepository csrfTokenRepository) {
		LogoutSuccessHandler noContent = new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT);
		return (request, response, authentication) -> {
			csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);
			noContent.onLogoutSuccess(request, response, authentication);
		};
	}

}
