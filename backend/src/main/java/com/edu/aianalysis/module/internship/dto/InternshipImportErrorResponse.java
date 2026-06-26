package com.edu.aianalysis.module.internship.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InternshipImportErrorResponse {

    private Long id;
    private String importBatchId;
    private String sourceFile;
    private Integer rowNum;
    private String studentId;
    private String studentName;
    private String errorMessage;
    private LocalDateTime createdAt;
}
