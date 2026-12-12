package com.concave.global.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI openAPI() {
		return new OpenAPI()
				.info(new Info()
						.title("오목 API")
						.description("방 생성·조회 HTTP API. 대국 메시지는 WebSocket /ws/rooms/{roomId}로 주고받는다")
						.version("v0"));
	}
}
