package com.edu.aianalysis.integration.ocr;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
public class OcrResult {

    // ── 基础字段（保留兼容） ──

    /** OCR 识别完整文本 */
    private String fullText;

    /** OCR 行级结果 */
    @Builder.Default
    private List<OcrLine> lines = new ArrayList<>();

    /** 识别置信度 0-1 */
    private double confidence;

    /** OCR 服务提供方标识 */
    private String provider;

    /** 处理耗时（毫秒） */
    private long processTimeMs;

    /** 是否 mock 结果 */
    private boolean mock;

    // ── FastAPI OCR 服务响应字段 ──

    /** 识别是否成功 */
    @Builder.Default
    private boolean success = true;

    /** 错误信息（失败时） */
    private String errorMessage;

    /** 页数 */
    @Builder.Default
    private int pageCount = 1;

    /** 图片尺寸 [width, height] */
    private List<Integer> imageSize;

    /** 结构化证书信息（FastAPI 端 LLM 抽取结果） */
    private CertificateInfoDto structuredInfo;

    /** 带位置和区域类型的文本块 */
    @Builder.Default
    private List<OcrTextBlock> textBlocks = new ArrayList<>();

    // ── 内部类 ──

    @Data
    @Builder
    public static class OcrLine {
        private String text;
        private double confidence;
    }

    @Data
    @Builder
    public static class OcrTextBlock {
        /** 识别文本 */
        private String text;
        /** 边界框 [x1, y1, x2, y2] */
        @Builder.Default
        private List<Double> bbox = List.of(0.0, 0.0, 0.0, 0.0);
        /** 置信度 0-1 */
        private double confidence;
        /** 区域类型: title/body/seal/table/header/footer */
        private String regionType;
    }
}
