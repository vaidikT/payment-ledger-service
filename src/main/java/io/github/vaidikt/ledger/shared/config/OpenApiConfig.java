package io.github.vaidikt.ledger.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI ledgerOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Payment Ledger Service")
                .version("v1")
                .description("""
                        Double-entry payment ledger. Every money movement produces one DEBIT and one CREDIT entry.
                        All write endpoints require an `Idempotency-Key` header so clients can retry safely.""")
                .license(new License().name("MIT")));
    }
}
