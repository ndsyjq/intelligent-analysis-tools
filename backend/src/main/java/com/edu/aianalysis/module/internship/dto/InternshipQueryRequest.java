package com.edu.aianalysis.module.internship.dto;

import lombok.Data;

@Data
public class InternshipQueryRequest {

    private String semester;
    private String major;
    private String grade;
    private String internshipType;
    private String studentName;
    private String studentId;

    /** 页码，从 1 开始 */
    private Integer pageNum = 1;
    /** 每页条数 */
    private Integer pageSize = 20;
}
