package com.luyenladau.config;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.core.env.Environment;

@Component @Profile({"prod", "production"})
public class ProductionConfigurationGuard {
    public ProductionConfigurationGuard(Environment environment) {
        String frontend = environment.getProperty("app.frontend-url", "");
        if (!frontend.startsWith("https://")) throw new IllegalStateException("Production APP_FRONTEND_URL must use HTTPS");
        String cors = environment.getProperty("app.cors.allowed-origins", "");
        if (cors.isBlank() || java.util.Arrays.stream(cors.split(",")).anyMatch(origin -> !origin.trim().startsWith("https://") || origin.contains("*")))
            throw new IllegalStateException("Production CORS must list exact HTTPS origins");
        if (!environment.getProperty("app.auth.refresh-cookie-secure", Boolean.class, false))
            throw new IllegalStateException("Production auth cookies must be Secure");
        String user = environment.getProperty("spring.datasource.username", "");
        if (user.isBlank() || "postgres".equals(user)) throw new IllegalStateException("Use a dedicated runtime database account");
        if (!"validate".equals(environment.getProperty("spring.jpa.hibernate.ddl-auto"))) throw new IllegalStateException("Production schema must be managed with versioned migrations");
    }
}
