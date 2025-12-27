package com.urza.ingestor.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.Contact;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ingestorOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Urza Ingestor API")
                        .description("Scryfall data ingestion service - manages bulk card data imports")
                        .version("1.0")
                        .contact(new Contact()
                                .name("Project Urza")
                                .url("https://github.com/your-org/project-urza")));
    }
}
