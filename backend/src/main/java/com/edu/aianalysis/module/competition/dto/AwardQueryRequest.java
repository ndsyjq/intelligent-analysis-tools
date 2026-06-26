package com.edu.aianalysis.module.competition.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class AwardQueryRequest {

    private String year;
    private String studentName;
    private String studentId;
    private String competitionName;
    private String status;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
