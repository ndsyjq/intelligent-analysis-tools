package com.edu.aianalysis.module.competition.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AwardImportResult {

    private int totalRows;
    private int successCount;
    private int failCount;
    private List<ImportRowError> errors;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImportRowError {
        private int rowNum;
        private String studentId;
        private String studentName;
        private String message;
    }
}
