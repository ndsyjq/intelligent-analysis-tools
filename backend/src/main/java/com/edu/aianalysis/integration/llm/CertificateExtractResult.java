package com.edu.aianalysis.integration.llm;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CertificateExtractResult {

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
    private long processTimeMs;
    private double confidence;
    private boolean visionUsed;
    private String source;
}
