package com.edu.aianalysis.module.competition.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;

@Data
public class AwardCreateRequest {

    @NotBlank(message = "年度不能为空")
    private String year;

    @NotBlank(message = "竞赛名称不能为空")
    private String competitionName;

    @NotBlank(message = "竞赛级别不能为空")
    private String competitionLevel;

    @NotBlank(message = "学号不能为空")
    private String studentId;

    @NotBlank(message = "姓名不能为空")
    private String studentName;

    private String className;
    private String department;
    private String educationLevel;
    private String workName;
    private String competitionLeader;
    private String instructor;
    private Boolean isTeam;
    private String teamName;
    private Boolean isMainMember;
    private String awardLevel;
    private String awardSemester;
    private LocalDate awardDate;
    private String rewardLevel;
    private String innovationPractice;
    private String remark;
}
