package com.edu.aianalysis.integration.ocr;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "ocr")
public class OcrProperties {

    /** 是否启用 OCR 服务 */
    private boolean enabled = true;

    /** OCR 服务基础 URL */
    private String baseUrl = "http://localhost:8000";

    /** OCR 服务识别路径 */
    private String path = "/api/ocr/recognize";

    /** API Key（可选） */
    private String apiKey = "";

    /** 请求超时（秒） */
    private int timeoutSeconds = 120;

    /** 不可用时是否使用 mock */
    private boolean mockWhenUnavailable = false;

    // ── 预处理参数（传递给 FastAPI OCR 服务） ──

    /** 去噪处理 */
    private boolean denoise = true;

    /** 旋转校正 */
    private boolean correctSkew = true;

    /** 去阴影 */
    private boolean removeShadow = true;

    /** 去红章 */
    private boolean removeStamp = true;

    /** 去水印 */
    private boolean removeWatermark = false;

    /** 图像增强 */
    private boolean enhance = true;

    /** 二值化 */
    private boolean binarize = false;

    /** 启用版面分析 */
    private boolean enableLayout = true;

    /** 启用 LLM 信息抽取 */
    private boolean enableExtract = true;

    /** 启用规则引擎 */
    private boolean enableRules = true;

    /** Cloud-first 模式：云端视觉为主，本地兜底 */
    private boolean cloudFirst = false;

    /** Cloud-only 模式：纯云端视觉模型提取（跳过 PaddleOCR+LLM） */
    private boolean cloudOnly = true;
}
