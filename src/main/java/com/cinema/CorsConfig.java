package com.cinema;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
class CorsConfig implements WebMvcConfigurer {
    @Value("${app.frontend-url}") private String frontendUrl;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins(frontendUrl.replaceAll("/+$", ""))
                .allowedMethods("GET", "POST", "PATCH");
    }
}
