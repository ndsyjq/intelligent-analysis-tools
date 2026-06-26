package com.edu.aianalysis.module.competition.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuditStatsResponse {

    private long pending;
    private long diff;
    private long passed;
    private long total;
}
