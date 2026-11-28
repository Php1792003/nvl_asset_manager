// backend/src/main/java/com/school/asset/config/RestClientConfig.java
package com.school.asset.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Configures the {@link RestClient} used to communicate with the external FastAPI AI service
 * with strict connect and read timeouts (default 3 seconds).
 */
@Configuration
@RequiredArgsConstructor
public class RestClientConfig {

    private final AiProperties aiProperties;

    @Bean
    public RestClient aiRestClient(RestClient.Builder builder) {
        int timeoutMs = Math.max(500, aiProperties.getTimeoutMs());
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));

        return builder
                .baseUrl(aiProperties.getUrl())
                .requestFactory(factory)
                .build();
    }
}
