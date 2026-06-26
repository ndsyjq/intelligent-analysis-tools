package com.edu.aianalysis.module.internship.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将 Excel 中多种年级写法统一为「YYYY级」，便于统计与展示。
 */
public final class GradeNormalizer {

    private static final Pattern YEAR4 = Pattern.compile("(20\\d{2})");

    private GradeNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "未填写";
        }
        Integer year = parseYear(raw.trim());
        if (year != null) {
            return year + "级";
        }
        return raw.trim();
    }

    /** 导入时使用：空白保持 null，无法识别则保留原值。 */
    public static String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Integer year = parseYear(raw.trim());
        return year != null ? year + "级" : raw.trim();
    }

    public static int sortKey(String normalized) {
        if (normalized == null || normalized.isBlank() || "未填写".equals(normalized)) {
            return Integer.MAX_VALUE;
        }
        Matcher matcher = YEAR4.matcher(normalized);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : Integer.MAX_VALUE - 1;
    }

    /** 查询筛选用：匹配同一届次的各种原始写法。 */
    public static List<String> matchVariants(String normalizedGrade) {
        if (normalizedGrade == null || normalizedGrade.isBlank() || "未填写".equals(normalizedGrade)) {
            return List.of();
        }
        Matcher matcher = YEAR4.matcher(normalizedGrade);
        if (!matcher.find()) {
            return List.of(normalizedGrade);
        }
        int year = Integer.parseInt(matcher.group(1));
        int twoDigit = year % 100;

        LinkedHashSet<String> variants = new LinkedHashSet<>();
        variants.add(year + "级");
        variants.add(String.valueOf(year));
        variants.add(String.format("%02d级", twoDigit));
        variants.add(String.format("%02d", twoDigit));
        if (twoDigit < 10) {
            variants.add(String.valueOf(twoDigit));
        }
        return new ArrayList<>(variants);
    }

    private static Integer parseYear(String text) {
        String digitsOnly = text.replaceAll("\\D", "");
        if (digitsOnly.isEmpty()) {
            return null;
        }
        if (digitsOnly.length() == 4) {
            int year = Integer.parseInt(digitsOnly);
            return isValidYear(year) ? year : null;
        }
        if (digitsOnly.length() <= 2) {
            int year = 2000 + Integer.parseInt(digitsOnly);
            return isValidYear(year) ? year : null;
        }
        Matcher matcher = YEAR4.matcher(text);
        if (matcher.find()) {
            int year = Integer.parseInt(matcher.group(1));
            return isValidYear(year) ? year : null;
        }
        return null;
    }

    private static boolean isValidYear(int year) {
        return year >= 2010 && year <= 2040;
    }
}
