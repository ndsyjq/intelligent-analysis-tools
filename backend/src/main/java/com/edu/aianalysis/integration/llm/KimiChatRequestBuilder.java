package com.edu.aianalysis.integration.llm;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按 Kimi 模型系列构建 chat/completions 请求体。
 * K2 系列（kimi-k2.6 等）对 temperature / top_p 等有固定约束，传错值会 400；
 * 官方建议仅设置 thinking 开关，其余采样参数使用模型默认值。
 */
public final class KimiChatRequestBuilder {

    private KimiChatRequestBuilder() {
    }

    public static Map<String, Object> build(String model, List<Map<String, Object>> messages, boolean thinkingEnabled) {
        if (isK2Model(model)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("messages", messages);
            body.put("thinking", Map.of("type", thinkingEnabled ? "enabled" : "disabled"));
            return body;
        }
        return Map.of(
                "model", model,
                "messages", messages,
                "temperature", 0.0
        );
    }

    public static boolean isK2Model(String model) {
        if (model == null || model.isBlank()) {
            return false;
        }
        String lower = model.toLowerCase();
        return lower.startsWith("kimi-k2") || lower.startsWith("k2.");
    }
}
