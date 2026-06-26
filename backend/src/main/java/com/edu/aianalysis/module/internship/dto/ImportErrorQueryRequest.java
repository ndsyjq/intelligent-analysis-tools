package com.edu.aianalysis.module.internship.dto;

import lombok.Data;

@Data
public class ImportErrorQueryRequest {

    private String batchId;
    private String studentId;
    private String studentName;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
