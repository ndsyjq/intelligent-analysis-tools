package com.edu.aianalysis.integration.ocr;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FastAPI OCR 服务返回的证书结构化信息 DTO
 *
 * <p>精确映射 FastAPI CertificateInfo Pydantic 模型，
 * 兼容中英文字段名（FastAPI 序列化用中文 alias，反序列化两种都接受）。
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CertificateInfoDto {

    /** 竞赛举办年度，如 "2025年度" */
    @JsonProperty("年度")
    @JsonAlias("competition_year")
    private String competitionYear;

    /** 比赛或活动的完整名称 */
    @JsonProperty("竞赛名称")
    @JsonAlias("competition_name")
    private String competitionName;

    /** 竞赛级别：国家级 / 省级 / 校级 */
    @JsonProperty("竞赛级别")
    @JsonAlias("competition_level")
    private String competitionLevel;

    /**
     * 获奖人姓名
     * <p>FastAPI 可能返回单字符串或数组（cloud_ocr 模式），
     * 自定义反序列化器统一归一化为字符串。
     */
    @JsonProperty("姓名")
    @JsonAlias({"student_name", "学生姓名"})
    @JsonDeserialize(using = NameDeserializer.class)
    private String studentName;

    /** 获奖作品/项目名 */
    @JsonProperty("获奖作品")
    @JsonAlias({"award_work", "作品名称"})
    private String awardWork;

    /** 奖励等级：一等奖 / 二等奖 / ... */
    @JsonProperty("获奖等级")
    @JsonAlias({"award_level", "奖项等级"})
    private String awardLevel;

    /** 指导教师姓名列表 */
    @JsonProperty("指导教师姓名")
    @JsonAlias("teachers")
    @JsonDeserialize(using = TeachersDeserializer.class)
    private List<String> teachers = new ArrayList<>();

    /** 赛道/组别名称 */
    @JsonProperty("竞赛组别")
    @JsonAlias("competition_group")
    private String competitionGroup;

    /** 团队/队伍名称 */
    @JsonProperty("组队名称")
    @JsonAlias("team_name")
    private String teamName;

    /** 证书签发日期 */
    @JsonProperty("获奖时间")
    @JsonAlias({"award_date", "日期"})
    private String awardDate;

    /** 额外字段（raw_output, source 等） */
    @JsonProperty("extra")
    @JsonAlias("extra")
    private Map<String, Object> extra = new LinkedHashMap<>();

    // ── 便捷方法 ──

    /** 判断是否包含至少一个关键字段（非空） */
    public boolean hasAnyKeyField() {
        return isNotBlank(competitionName)
                || isNotBlank(studentName)
                || isNotBlank(awardLevel)
                || isNotBlank(competitionYear)
                || isNotBlank(awardWork)
                || isNotBlank(competitionLevel);
    }

    /** 教师列表转为逗号/顿号分隔字符串 */
    public String getTeachersAsString() {
        if (teachers == null || teachers.isEmpty()) return null;
        return String.join("、", teachers.stream()
                .filter(CertificateInfoDto::isNotBlank)
                .toList());
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank() && !"null".equalsIgnoreCase(s);
    }

    // ── 自定义反序列化器 ──

    /**
     * 姓名反序列化器：兼容字符串和数组两种格式
     * <p>cloud_ocr 模式返回 ["张三", "李四"]，LLM 模式返回 "张三"
     */
    static class NameDeserializer extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.START_ARRAY) {
                List<String> names = new ArrayList<>();
                while (p.nextToken() != JsonToken.END_ARRAY) {
                    String name = p.getValueAsString();
                    if (name != null && !name.isBlank()) {
                        names.add(name.trim());
                    }
                }
                return names.isEmpty() ? null : String.join("、", names);
            }
            String val = p.getValueAsString();
            if (val == null || val.isBlank() || "null".equalsIgnoreCase(val)) {
                return null;
            }
            // 多个姓名以顿号/逗号分隔，保留全部（多人一证场景）
            return val.trim();
        }
    }

    /**
     * 教师反序列化器：兼容 List 和逗号/顿号分隔字符串
     */
    static class TeachersDeserializer extends JsonDeserializer<List<String>> {
        @Override
        public List<String> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            List<String> result = new ArrayList<>();
            if (p.currentToken() == JsonToken.START_ARRAY) {
                while (p.nextToken() != JsonToken.END_ARRAY) {
                    String t = p.getValueAsString();
                    if (t != null && !t.isBlank()) {
                        // 单个元素内可能还是逗号分隔
                        for (String part : t.split("[、,]")) {
                            String trimmed = part.trim();
                            if (!trimmed.isBlank()) result.add(trimmed);
                        }
                    }
                }
            } else {
                String val = p.getValueAsString();
                if (val != null && !val.isBlank() && !"null".equalsIgnoreCase(val)) {
                    for (String part : val.split("[、,]")) {
                        String trimmed = part.trim();
                        if (!trimmed.isBlank()) result.add(trimmed);
                    }
                }
            }
            return result;
        }
    }
}
