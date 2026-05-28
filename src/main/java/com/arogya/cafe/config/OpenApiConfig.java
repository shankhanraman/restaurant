package com.arogya.cafe.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI cafeOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Arogya Cafe API")
                        .version("v1")
                        .description("""
                                Backend for the Arogya Cafe ordering, kitchen, and inventory system.

                                **Authentication**: obtain a JWT via `POST /api/v1/auth/login` and send it as
                                `Authorization: Bearer <token>` on protected endpoints.

                                **Roles**: `CUSTOMER` (places orders), `STAFF` (kitchen + inventory),
                                `ADMIN` (everything, including menu/category mutations).
                                """)
                        .contact(new Contact().name("Arogya Cafe").email("dev@arogya-cafe.local"))
                        .license(new License().name("Proprietary")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT issued by /api/v1/auth/login")));
    }
}
