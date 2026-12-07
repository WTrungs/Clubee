package com.clubee.server.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	@Bean
	OpenAPI clubeeOpenApi() {
		return new OpenAPI()
			.info(new Info()
				.title("Clubee API")
				.version("0.1.0")
				.description("Hệ thống quản lý CLB, đội, nhóm"))
			.servers(List.of(new Server().url("/")));
	}

}
