package com.edu.aianalysis.module.competition.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AuditRequest {

    @NotBlank
    private String action;
    private String remark;
}
