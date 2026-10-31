package com.luyenladau.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class AiClientConfig {

    @Value("${ai.service.base-url}")
    private String baseUrl;

    @Value("${ai.service.api-key}")
    private String apiKey;

    @jakarta.annotation.PostConstruct
    public void validateConfiguration() {
        if (apiKey == null || apiKey.length() < 32 || apiKey.equals("internal-secret-key")) {
            throw new IllegalStateException("Configure AI_SERVICE_API_KEY with at least 32 random characters and match AI INTERNAL_API_KEY");
        }
    }

    @Bean
    public RestClient aiRestClient() {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory())
                .defaultHeader("X-Internal-API-Key", apiKey)
                .build();
    }

    private org.springframework.http.client.SimpleClientHttpRequestFactory requestFactory() {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);
        factory.setReadTimeout(300000);
        return factory;
    }

    @Bean
    public feign.RequestInterceptor aiAuthentication() {
        return template -> template.header("X-Internal-API-Key", apiKey);
    }

    @Bean
    public feign.Request.Options aiTimeouts() {
        return new feign.Request.Options(10, java.util.concurrent.TimeUnit.SECONDS,
                300, java.util.concurrent.TimeUnit.SECONDS, true);
    }
}
