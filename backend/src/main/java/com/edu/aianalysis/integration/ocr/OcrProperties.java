package com.edu.aianalysis.integration.ocr;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "ocr")
public class OcrProperties {

    private boolean enabled = true;
    private String baseUrl = "http://localhost:8001";
    private String path = "/ocr/recognize";
    private String apiKey = "";
    private int timeoutSeconds = 30;
    private boolean mockWhenUnavailable = true;
}
