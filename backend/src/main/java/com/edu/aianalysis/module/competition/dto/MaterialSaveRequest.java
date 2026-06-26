package com.edu.aianalysis.module.competition.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class MaterialSaveRequest {

    private String year;
    private String competitionName;
    private String competitionLevel;
    private String workName;
    private String awardLevel;
    private String awardSemester;
    private LocalDate awardDate;
    private String rewardLevel;
    private String innovationPractice;
    private String remark;
    private Boolean isMainMember;
}
