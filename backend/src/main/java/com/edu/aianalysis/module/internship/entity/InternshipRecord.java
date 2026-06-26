package com.edu.aianalysis.module.internship.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("internship_record")
public class InternshipRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String semester;
    private String studentId;
    private String studentName;
    private String major;
    private String grade;
    private String className;
    private String internshipType;
    private String companyName;
    private String position;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer durationDays;
    private String instructor;
    private String remark;
    private String sourceFile;
    private String importBatchId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
