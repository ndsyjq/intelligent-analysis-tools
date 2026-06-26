package com.edu.aianalysis.integration.ocr;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
public class OcrResult {

    private String fullText;
    @Builder.Default
    private List<OcrLine> lines = new ArrayList<>();
    private double confidence;
    private String provider;
    private long processTimeMs;
    private boolean mock;

    @Data
    @Builder
    public static class OcrLine {
        private String text;
        private double confidence;
    }
}
