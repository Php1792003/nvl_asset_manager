// backend/src/main/java/com/school/asset/service/AiClient.java
package com.school.asset.service;

import com.school.asset.config.AiProperties;
import com.school.asset.dto.AiImageClassifyResponse;
import com.school.asset.dto.AiPredictFailureRequest;
import com.school.asset.dto.AiPredictFailureResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Optional;

/**
 * Resilient REST client calling the Python FastAPI AI service (timeout 3s, 1 automatic retry).
 * Never propagates remote errors so the Java rule-based layer 1 seamlessly takes over on outage.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiClient {

    private final RestClient aiRestClient;
    private final AiProperties aiProperties;

    public Optional<AiPredictFailureResponse> predictFailure(AiPredictFailureRequest request) {
        if (!aiProperties.isEnabled()) {
            return Optional.empty();
        }
        int maxAttempts = 1 + Math.max(0, aiProperties.getRetry());
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                AiPredictFailureResponse response = aiRestClient.post()
                        .uri("/api/predict-failure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(AiPredictFailureResponse.class);
                if (response != null && response.failureProbability30d() != null) {
                    return Optional.of(response);
                }
            } catch (Exception ex) {
                log.warn("AI predict-failure call failed (attempt {}/{}): {}", attempt, maxAttempts, ex.getMessage());
            }
        }
        return Optional.empty();
    }

    public AiImageClassifyResponse classifyImage(MultipartFile imageFile) {
        if (!aiProperties.isEnabled() || !aiProperties.isImageClassificationEnabled()
                || imageFile == null || imageFile.isEmpty()) {
            return AiImageClassifyResponse.unavailable();
        }

        int maxAttempts = 1 + Math.max(0, aiProperties.getRetry());
        byte[] bytes;
        try {
            bytes = imageFile.getBytes();
        } catch (Exception ex) {
            log.warn("Could not read uploaded image bytes for AI classification: {}", ex.getMessage());
            return AiImageClassifyResponse.unavailable();
        }

        String filename = imageFile.getOriginalFilename() != null ? imageFile.getOriginalFilename() : "asset.jpg";
        MediaType fileMediaType = imageFile.getContentType() != null
                ? MediaType.parseMediaType(imageFile.getContentType())
                : MediaType.APPLICATION_OCTET_STREAM;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                MultipartBodyBuilder builder = new MultipartBodyBuilder();
                builder.part("file", new ByteArrayResource(bytes) {
                    @Override
                    public String getFilename() {
                        return filename;
                    }
                }).contentType(fileMediaType);

                @SuppressWarnings("unchecked")
                Map<String, Object> body = aiRestClient.post()
                        .uri("/api/classify-image")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .body(builder.build())
                        .retrieve()
                        .body(Map.class);

                if (body != null && body.get("label") != null && body.get("confidence") != null) {
                    String label = String.valueOf(body.get("label"));
                    double confidence = Double.parseDouble(String.valueOf(body.get("confidence")));
                    return new AiImageClassifyResponse(label, confidence, true);
                }
            } catch (Exception ex) {
                log.warn("AI classify-image call failed (attempt {}/{}): {}", attempt, maxAttempts, ex.getMessage());
            }
        }
        return AiImageClassifyResponse.unavailable();
    }

    public boolean isHealthy() {
        if (!aiProperties.isEnabled()) {
            return false;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = aiRestClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(Map.class);
            return resp != null && "ok".equalsIgnoreCase(String.valueOf(resp.get("status")));
        } catch (Exception ex) {
            return false;
        }
    }
}
