package com.edu.aianalysis.module.competition.service;

import com.edu.aianalysis.integration.llm.CertificateExtractResult;
import com.edu.aianalysis.module.competition.dto.VerifyResponse;
import com.edu.aianalysis.module.competition.entity.CompetitionAward;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CertificateCompareService {

    private static final Pattern YEAR_PATTERN = Pattern.compile("(20\\d{2})");
    private static final Pattern SESSION_PATTERN = Pattern.compile("第([一二三四五六七八九十百零\\d]+)届");
    private static final Pattern GROUP_PATTERN = Pattern.compile("([A-Za-z一二三四五六七八九十]+组|个人赛|团体赛|团队赛)");
    private static final Pattern INSTRUCTOR_SPLIT = Pattern.compile("[,，、;/\\s]+");

    public List<VerifyResponse.CompareItem> compare(CompetitionAward award, CertificateExtractResult extracted) {
        boolean identityMatched = isIdentityMatched(award, extracted);

        List<VerifyResponse.CompareItem> items = new ArrayList<>();
        items.add(compareYear(award, extracted));
        items.add(compareCompetitionName(award, extracted));
        items.add(compareCompetitionLevel(award, extracted));
        items.add(compareStudentName(award, extracted, identityMatched));
        items.add(compareWorkName(award, extracted));
        items.add(compareAwardLevel(award, extracted));
        items.add(comparePrimaryInstructor(award, extracted));
        items.add(compareCompetitionGroup(award, extracted));
        items.add(compareTeamName(award, extracted, identityMatched));
        items.add(compareAwardDate(award, extracted));
        return items;
    }

    public VerifyResponse.CompareSummary buildSummary(List<VerifyResponse.CompareItem> items) {
        return VerifyResponse.CompareSummary.builder()
                .consistent(joinLabels(items, "match"))
                .inconsistent(joinLabels(items, "mismatch"))
                .unrecognized(joinLabels(items, "unrecognized"))
                .build();
    }

    public boolean hasDiff(List<VerifyResponse.CompareItem> items) {
        return items.stream().anyMatch(i -> "mismatch".equals(i.getStatus()));
    }

    private VerifyResponse.CompareItem compareYear(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(award.getYear());
        String cert = blankToDash(extracted.getAwardYear());
        if (isBlank(extracted.getAwardYear())) {
            return item("year", "年度", form, cert, "unrecognized");
        }
        // 标准化：剥离"年度"/"学年"等后缀再比对
        String normForm = normalize(form).replaceAll("[年度学期限]+$", "");
        String normCert = normalize(cert).replaceAll("[年度学期限]+$", "");
        if (normForm.equals(normCert)) {
            return item("year", "年度", form, cert, "match");
        }
        // 提取纯数字年份再比对
        String yearForm = extractYearDigits(normForm);
        String yearCert = extractYearDigits(normCert);
        if (!yearForm.isEmpty() && yearForm.equals(yearCert)) {
            return item("year", "年度", form, cert, "match");
        }
        if (containsYearHint(extracted, award.getYear())) {
            return item("year", "年度", form, cert, "match");
        }
        return item("year", "年度", form, cert, "mismatch");
    }

    /** 从字符串中提取首个4位年份数字 */
    private String extractYearDigits(String s) {
        Matcher m = YEAR_PATTERN.matcher(s);
        return m.find() ? m.group(1) : "";
    }

    private VerifyResponse.CompareItem compareCompetitionName(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(award.getCompetitionName());
        String cert = blankToDash(extracted.getCompetitionName());
        if (isBlank(extracted.getCompetitionName())) {
            return item("competitionName", "竞赛名称", form, cert, "unrecognized");
        }
        if (fuzzyTextMatch(form, cert)) {
            return item("competitionName", "竞赛名称", form, cert, "match");
        }
        return item("competitionName", "竞赛名称", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem compareCompetitionLevel(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(award.getCompetitionLevel());
        String mappedCertLevel = mapCertificateLevel(extracted.getCompetitionLevel());
        String cert = blankToDash(mappedCertLevel != null ? mappedCertLevel : extracted.getCompetitionLevel());
        if (isBlank(mappedCertLevel) && isBlank(extracted.getCompetitionLevel())) {
            return item("competitionLevel", "竞赛级别", form, cert, "unrecognized");
        }
        if (normalize(form).equals(normalize(cert))) {
            return item("competitionLevel", "竞赛级别", form, cert, "match");
        }
        return item("competitionLevel", "竞赛级别", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem compareStudentName(CompetitionAward award, CertificateExtractResult extracted,
                                                          boolean identityMatched) {
        String form = blankToDash(award.getStudentName());
        String cert = blankToDash(extracted.getParticipantName());
        if (isBlank(extracted.getParticipantName()) && isBlank(extracted.getTeamName())) {
            return item("studentName", "姓名", form, cert, "unrecognized");
        }
        return item("studentName", "姓名", form, cert, identityMatched ? "match" : "mismatch");
    }

    private VerifyResponse.CompareItem compareWorkName(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(award.getWorkName());
        String cert = blankToDash(extracted.getWorkName());
        if (isBlank(extracted.getWorkName())) {
            return item("workName", "获奖作品", form, cert, "unrecognized");
        }
        if (fuzzyTextMatch(form, cert)) {
            return item("workName", "获奖作品", form, cert, "match");
        }
        return item("workName", "获奖作品", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem compareAwardLevel(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(award.getAwardLevel());
        String cert = blankToDash(extracted.getAwardLevel());
        if (isBlank(extracted.getAwardLevel())) {
            return item("awardLevel", "获奖等级", form, cert, "unrecognized");
        }
        if (normalizeAwardLevel(form).equals(normalizeAwardLevel(cert))) {
            return item("awardLevel", "获奖等级", form, cert, "match");
        }
        return item("awardLevel", "获奖等级", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem comparePrimaryInstructor(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(firstInstructor(award.getInstructor()));
        String cert = blankToDash(firstInstructor(extracted.getSupervisor()));
        if (isBlank(extracted.getSupervisor())) {
            return item("instructor1", "指导教师1", form, cert, "unrecognized");
        }
        if (fuzzyTextMatch(form, cert)) {
            return item("instructor1", "指导教师1", form, cert, "match");
        }
        return item("instructor1", "指导教师1", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem compareCompetitionGroup(CompetitionAward award, CertificateExtractResult extracted) {
        String form = blankToDash(deriveCompetitionGroup(award.getWorkName()));
        String cert = blankToDash(extracted.getCompetitionGroup());
        if (isBlank(cert) || "-".equals(cert)) {
            return item("competitionGroup", "竞赛组别", form, cert, "unrecognized");
        }
        if (fuzzyTextMatch(form, cert)) {
            return item("competitionGroup", "竞赛组别", form, cert, "match");
        }
        return item("competitionGroup", "竞赛组别", form, cert, "mismatch");
    }

    private VerifyResponse.CompareItem compareTeamName(CompetitionAward award, CertificateExtractResult extracted,
                                                       boolean identityMatched) {
        String form = blankToDash(Boolean.TRUE.equals(award.getIsTeam()) ? award.getTeamName() : "");
        String cert = blankToDash(extracted.getTeamName());
        if (!Boolean.TRUE.equals(award.getIsTeam()) && isBlank(form)) {
            return item("teamName", "组队名称", "-", cert, identityMatched ? "match" : "unrecognized");
        }
        if (isBlank(extracted.getTeamName()) && isBlank(extracted.getParticipantName())) {
            return item("teamName", "组队名称", form, cert, "unrecognized");
        }
        return item("teamName", "组队名称", form, cert, identityMatched ? "match" : "mismatch");
    }

    private VerifyResponse.CompareItem compareAwardDate(CompetitionAward award, CertificateExtractResult extracted) {
        String form = award.getAwardDate() == null ? "-" : award.getAwardDate().toString();
        String cert = blankToDash(extracted.getAwardDate());
        if (isBlank(extracted.getAwardDate())) {
            return item("awardDate", "获奖时间", form, cert, "unrecognized");
        }
        LocalDate formDate = award.getAwardDate();
        LocalDate certDate = parseDate(extracted.getAwardDate());
        if (formDate == null || certDate == null) {
            return item("awardDate", "获奖时间", form, cert, "unrecognized");
        }
        long months = Math.abs(ChronoUnit.MONTHS.between(YearMonth.from(formDate), YearMonth.from(certDate)));
        return item("awardDate", "获奖时间", form, cert, months <= 6 ? "match" : "mismatch");
    }

    private boolean isIdentityMatched(CompetitionAward award, CertificateExtractResult extracted) {
        String studentName = award.getStudentName();
        String teamName = award.getTeamName();
        String certName = extracted.getParticipantName();
        String certTeam = extracted.getTeamName();

        if (fuzzyTextMatch(studentName, certName)) {
            return true;
        }
        if (fuzzyTextMatch(teamName, certTeam)) {
            return true;
        }
        if (fuzzyTextMatch(studentName, certTeam)) {
            return true;
        }
        if (fuzzyTextMatch(teamName, certName)) {
            return true;
        }
        return false;
    }

    private String mapCertificateLevel(String certLevel) {
        if (isBlank(certLevel)) {
            return null;
        }
        String text = certLevel.trim();
        if (text.contains("决赛")) {
            return "国家级";
        }
        if (text.contains("省赛") || text.contains("全国复赛") || text.contains("全国初赛")
                || text.contains("赛区") || text.contains("省级")) {
            return "省级";
        }
        if (text.contains("国家") || text.contains("全国赛") && !text.contains("初赛") && !text.contains("复赛")) {
            return "国家级";
        }
        if (text.contains("市")) {
            return "市级";
        }
        if (text.contains("校")) {
            return "校级";
        }
        return text;
    }

    private boolean containsYearHint(CertificateExtractResult extracted, String formYear) {
        if (isBlank(formYear)) {
            return false;
        }
        String competitionName = extracted.getCompetitionName();
        if (competitionName != null && competitionName.contains(formYear)) {
            return true;
        }
        if (SESSION_PATTERN.matcher(competitionName == null ? "" : competitionName).find()) {
            return true;
        }
        Matcher matcher = YEAR_PATTERN.matcher(competitionName == null ? "" : competitionName);
        while (matcher.find()) {
            if (Math.abs(Integer.parseInt(matcher.group(1)) - Integer.parseInt(formYear)) <= 1) {
                return true;
            }
        }
        return false;
    }

    private String deriveCompetitionGroup(String workName) {
        if (isBlank(workName)) {
            return "";
        }
        Matcher matcher = GROUP_PATTERN.matcher(workName);
        return matcher.find() ? matcher.group(1) : "";
    }

    private String firstInstructor(String instructors) {
        if (isBlank(instructors)) {
            return "";
        }
        String[] parts = INSTRUCTOR_SPLIT.split(instructors.trim());
        return parts.length == 0 ? "" : parts[0].trim();
    }

    private String normalizeAwardLevel(String value) {
        return normalize(value)
                .replace("金奖", "一等奖")
                .replace("银奖", "二等奖")
                .replace("铜奖", "三等奖");
    }

    private boolean fuzzyTextMatch(String left, String right) {
        String a = normalize(left);
        String b = normalize(right);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.equals(b) || a.contains(b) || b.contains(a)) {
            return true;
        }
        return similarity(a, b) >= 0.72;
    }

    private double similarity(String a, String b) {
        int max = Math.max(a.length(), b.length());
        if (max == 0) {
            return 1.0;
        }
        return 1.0 - (double) levenshtein(a, b) / max;
    }

    private int levenshtein(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            dp[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    /**
     * 将中文日期转为数字格式，如 "2024年十月" → "2024年10月"
     */
    private String convertChineseDate(String text) {
        if (text == null) return null;
        // 月：十二→12，十一→11，十→10，一~九→1~9（长词优先，避免"十二月"被"二月"误替）
        text = text.replace("十二月", "12月")
                   .replace("十一月", "11月")
                   .replace("十月", "10月")
                   .replace("九月", "9月")
                   .replace("八月", "8月")
                   .replace("七月", "7月")
                   .replace("六月", "6月")
                   .replace("五月", "5月")
                   .replace("四月", "4月")
                   .replace("三月", "3月")
                   .replace("二月", "2月")
                   .replace("一月", "1月");
        // 日：长词优先 — 三十 → 二十 → 十 → 一~九（避免"二十一日"被"一日"或"十一日"误替）
        text = text.replace("三十一日", "31日").replace("三十日", "30日")
                   .replace("二十九日", "29日").replace("二十八日", "28日")
                   .replace("二十七日", "27日").replace("二十六日", "26日")
                   .replace("二十五日", "25日").replace("二十四日", "24日")
                   .replace("二十三日", "23日").replace("二十二日", "22日")
                   .replace("二十一日", "21日").replace("二十日", "20日")
                   .replace("十九日", "19日").replace("十八日", "18日")
                   .replace("十七日", "17日").replace("十六日", "16日")
                   .replace("十五日", "15日").replace("十四日", "14日")
                   .replace("十三日", "13日").replace("十二日", "12日")
                   .replace("十一日", "11日").replace("十日", "10日")
                   .replace("九日", "9日").replace("八日", "8日")
                   .replace("七日", "7日").replace("六日", "6日")
                   .replace("五日", "5日").replace("四日", "4日")
                   .replace("三日", "3日").replace("二日", "2日")
                   .replace("一日", "1日");
        return text;
    }

    private LocalDate parseDate(String value) {
        if (isBlank(value)) {
            return null;
        }
        // 先转换中文数字日期，再替换分隔符
        String text = convertChineseDate(value.trim());
        text = text.replace("年", "-")
                .replace("月", "-")
                .replace("日", "")
                .replace('/', '-')
                .replace('.', '-')
                .replaceAll("-+$", "");  // 去除尾部多余的 "-"
        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ofPattern("yyyy-M-d"),
                DateTimeFormatter.ofPattern("yyyy-MM")
        );
        for (DateTimeFormatter formatter : formatters) {
            try {
                if (formatter == formatters.get(2)) {
                    return YearMonth.parse(text, formatter).atDay(1);
                }
                return LocalDate.parse(text, formatter);
            } catch (DateTimeParseException ignored) {
                // try next pattern
            }
        }
        Matcher matcher = YEAR_PATTERN.matcher(text);
        if (matcher.find()) {
            try {
                return LocalDate.parse(matcher.group(1) + "-01-01");
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
        return null;
    }

    private VerifyResponse.CompareItem item(String key, String label, String form, String cert, String status) {
        return VerifyResponse.CompareItem.builder()
                .key(key)
                .label(label)
                .form(form)
                .cert(cert)
                .status(status)
                .matched("match".equals(status) ? Boolean.TRUE : "mismatch".equals(status) ? Boolean.FALSE : null)
                .build();
    }

    private String joinLabels(List<VerifyResponse.CompareItem> items, String status) {
        String joined = items.stream()
                .filter(item -> status.equals(item.getStatus()))
                .map(VerifyResponse.CompareItem::getLabel)
                .collect(Collectors.joining("、"));
        return joined.isEmpty() ? "无" : joined;
    }

    private String blankToDash(String value) {
        return isBlank(value) ? "-" : value.trim();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (!isBlank(value)) {
                return value;
            }
        }
        return "";
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim()
                .replaceAll("\\s+", "")
                .toLowerCase(Locale.ROOT)
                .replace("（", "(")
                .replace("）", ")");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty() || "-".equals(value.trim());
    }
}
