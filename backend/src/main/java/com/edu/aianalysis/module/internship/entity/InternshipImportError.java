package com.edu.aianalysis.module.internship.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("internship_import_error")
public class InternshipImportError {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String importBatchId;
    private String sourceFile;
    private Integer rowNum;
    private String studentId;
    private String studentName;
    private String errorMessage;
    private LocalDateTime createdAt;
}
