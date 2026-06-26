package com.edu.aianalysis.module.competition.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("competition_award")
public class CompetitionAward {

    @TableId(type = IdType.AUTO)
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
    private String certificateFilePath;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
