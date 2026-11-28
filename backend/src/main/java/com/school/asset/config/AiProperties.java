// backend/src/main/java/com/school/asset/config/AiProperties.java
package com.school.asset.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly typed binding for {@code ai.service.*} properties in application.yml.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "ai.service")
public class AiProperties {

    private String url = "http://localhost:8000";
    private boolean enabled = true;
    private int timeoutMs = 3000;
    private int retry = 1;
    private boolean imageClassificationEnabled = false;
}
