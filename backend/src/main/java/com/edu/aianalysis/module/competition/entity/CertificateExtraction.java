package com.edu.aianalysis.module.competition.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("certificate_extraction")
public class CertificateExtraction {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long awardId;
    private String participantName;
    private String studentId;
    private String competitionName;
    private String competitionLevel;
    private String workName;
    private String awardLevel;
    private String awardYear;
    private String awardDate;
    private String supervisor;
    private String ocrFullText;
    private BigDecimal ocrConfidence;
    private String ocrProvider;
    private Long ocrTimeMs;
    private Boolean visionUsed;
    private String extractedJson;
    private String compareJson;
    private LocalDateTime createdAt;
}
