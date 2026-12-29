package com.clubee.server.modules.club.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class ClubWebConfig implements WebMvcConfigurer {

	private final AdminAccountInterceptor adminAccountInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(adminAccountInterceptor)
			.addPathPatterns("/api/v1/clubs", "/api/v1/clubs/**", "/api/v1/invitations/**", "/api/v1/recruitments/**",
				"/api/v1/me/applications/**");
	}

}
