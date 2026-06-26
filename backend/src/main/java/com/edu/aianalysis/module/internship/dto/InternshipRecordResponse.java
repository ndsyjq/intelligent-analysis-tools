package com.edu.aianalysis.module.internship.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class InternshipRecordResponse {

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
}
