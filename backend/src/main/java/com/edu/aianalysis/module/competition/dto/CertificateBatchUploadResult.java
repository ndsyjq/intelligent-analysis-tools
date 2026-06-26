package com.edu.aianalysis.module.competition.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CertificateBatchUploadResult {

    private int totalFiles;
    private int matchedCount;
    private int unmatchedCount;
    private List<String> unmatchedFiles;
    /** 本次上传成功关联的记录 ID（去重） */
    private List<Long> matchedAwardIds;
}
