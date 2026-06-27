package com.edu.aianalysis.module.competition.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量识别响应 — 每个 awardId 一条结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchRecognizeResponse {

    /** 总提交数 */
    private int total;

    /** 成功数 */
    private int successCount;

    /** 失败数 */
    private int failCount;

    /** 逐条结果 */
    @Builder.Default
    private List<BatchItem> items = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BatchItem {
        /** 奖项 ID */
        private Long awardId;
        /** 是否识别成功 */
        private boolean success;
        /** 识别结果（成功时有值） */
        private VerifyResponse verifyResult;
        /** 错误信息（失败时有值） */
        private String error;
    }
}
