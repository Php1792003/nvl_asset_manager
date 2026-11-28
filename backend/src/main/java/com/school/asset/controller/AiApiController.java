// backend/src/main/java/com/school/asset/controller/AiApiController.java
package com.school.asset.controller;

import com.school.asset.dto.AiImageClassifyResponse;
import com.school.asset.service.AiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Proxies uploaded return images from the browser to the optional FastAPI image classifier.
 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiApiController {

    private final AiClient aiClient;

    @PostMapping("/classify-image")
    public AiImageClassifyResponse classifyImage(@RequestParam("file") MultipartFile file) {
        return aiClient.classifyImage(file);
    }
}
