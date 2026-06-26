package com.edu.aianalysis.module.competition.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AwardResponse {

    private Long id;
    private String year;
    private String competitionName;
    private String competitionLevel;
    private String studentId;
    private String studentName;
    private String className;
    private String department;
    private String educationLevel;
    private String workName;
    private String status;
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
    private String certificateFileName;
    /** 磁盘上是否存在可预览的证书文件（Excel 导入仅文件名时为 false） */
    private Boolean certificateAvailable;
}
