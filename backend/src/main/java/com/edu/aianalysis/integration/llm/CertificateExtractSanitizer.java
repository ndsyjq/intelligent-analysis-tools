package com.edu.aianalysis.integration.llm;

import java.util.regex.Pattern;

public final class CertificateExtractSanitizer {

    private static final Pattern GROUP_PATTERN = Pattern.compile("([A-Za-z一二三四五六七八九十]+组|个人赛|团体赛|团队赛|创业实践|软件赛|硬件赛|大学组|高职组)");

    private CertificateExtractSanitizer() {
    }

    public static CertificateExtractResult sanitize(CertificateExtractResult raw) {
        if (raw == null) {
            return null;
        }
        String workName = trim(raw.getWorkName());
        String competitionGroup = trim(raw.getCompetitionGroup());
        String competitionName = trim(raw.getCompetitionName());

        if (sameText(workName, competitionGroup)) {
            competitionGroup = inferGroupFromWorkName(workName);
            if (sameText(workName, competitionGroup)) {
                competitionGroup = null;
            }
        }
        if (sameText(workName, competitionName)) {
            workName = null;
        }
        if (isBlank(competitionGroup) && !isBlank(workName)) {
            competitionGroup = inferGroupFromWorkName(workName);
            if (sameText(workName, competitionGroup)) {
                competitionGroup = null;
            }
        }

        raw.setWorkName(workName);
        raw.setCompetitionGroup(competitionGroup);
        raw.setCompetitionName(competitionName);
        raw.setParticipantName(trim(raw.getParticipantName()));
        raw.setStudentId(trim(raw.getStudentId()));
        raw.setAwardLevel(normalizeLevel(trim(raw.getAwardLevel())));
        raw.setAwardYear(trim(raw.getAwardYear()));
        raw.setAwardDate(normalizeDate(trim(raw.getAwardDate())));
        raw.setSupervisor(normalizeSupervisor(trim(raw.getSupervisor())));
        raw.setTeamName(trim(raw.getTeamName()));
        raw.setCompetitionLevel(trim(raw.getCompetitionLevel()));
        return raw;
    }

    private static String inferGroupFromWorkName(String workName) {
        if (isBlank(workName)) {
            return null;
        }
        var matcher = GROUP_PATTERN.matcher(workName);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String normalizeLevel(String level) {
        if (level == null) {
            return null;
        }
        return level.replace("金奖", "一等奖")
                .replace("银奖", "二等奖")
                .replace("铜奖", "三等奖");
    }

    private static String normalizeDate(String date) {
        if (isBlank(date)) {
            return null;
        }
        return date.replace("年", "-")
                .replace("月", "-")
                .replace("日", "")
                .replace('/', '-')
                .replace('.', '-')
                .trim();
    }

    private static String normalizeSupervisor(String supervisor) {
        if (isBlank(supervisor)) {
            return null;
        }
        return supervisor.replace("指导教师", "")
                .replace("指导老师", "")
                .replace("：", "")
                .replace(":", "")
                .trim();
    }

    private static boolean sameText(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return normalize(a).equals(normalize(b));
    }

    private static String normalize(String value) {
        return value.replaceAll("\\s+", "").toLowerCase();
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() || "无".equals(text) || "null".equalsIgnoreCase(text) ? null : text;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
