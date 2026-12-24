package com.gnurt.erp.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI gnurtErpOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("gnurt-erp API")
                        .description("Modular Monolith ERP for Gnurt Distribution Co., Ltd. "
                                + "All endpoints are prefixed with /api/v1 and return the standard ApiResponse envelope.")
                        .version("v1")
                        .contact(new Contact().name("Gnurt ERP")))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
