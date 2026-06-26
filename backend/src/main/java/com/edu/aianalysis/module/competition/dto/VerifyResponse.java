package com.edu.aianalysis.module.competition.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
public class VerifyResponse {

    private ExtractedInfo extracted;
    private List<CompareItem> compareItems;
    private CompareSummary summary;
    /** 是否复用了同证书文件已有识别结果（未调用 Kimi） */
    private Boolean reused;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExtractedInfo {
        private String participantName;
        private String studentId;
        private String competitionName;
        private String competitionLevel;
        private String workName;
        private String awardLevel;
        private String awardYear;
        private String awardDate;
        private String supervisor;
        private String teamName;
        private String competitionGroup;
        private String rawText;
        private Double ocrConfidence;
        private Long processTimeMs;
        private String ocrProvider;
        private Boolean visionUsed;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompareItem {
        private String key;
        private String label;
        private String form;
        private String cert;
        /** match=一致, mismatch=不一致, unrecognized=无法识别 */
        private String status;
        private Boolean matched;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompareSummary {
        private String consistent;
        private String inconsistent;
        private String unrecognized;
    }
}
