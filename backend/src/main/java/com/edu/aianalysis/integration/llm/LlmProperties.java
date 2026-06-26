package com.edu.aianalysis.integration.llm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {

    private boolean enabled = true;
    private String baseUrl = "https://api.deepseek.com";
    private String apiKey = "";
    private String model = "deepseek-chat";
    private String visionModel = "";
    private int timeoutSeconds = 60;
    private boolean mockWhenUnavailable = true;
    /** Kimi 429 限流时最大重试次数 */
    private int maxRetries = 5;
    /** 限流重试初始等待毫秒 */
    private int retryInitialDelayMs = 3000;
    /** 两次 Kimi 请求之间的最小间隔（毫秒），降低 429 */
    private int requestIntervalMs = 10000;
    /** K2 系列是否启用 thinking 模式（证书抽取建议 false，更快且 temperature=0.6） */
    private boolean thinkingEnabled = false;
}
