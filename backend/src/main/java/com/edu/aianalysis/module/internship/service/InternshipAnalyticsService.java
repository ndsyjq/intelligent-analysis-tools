package com.edu.aianalysis.module.internship.service;

import com.edu.aianalysis.module.internship.dto.InternshipAnalyticsResponse;
import com.edu.aianalysis.module.internship.dto.InternshipQueryRequest;
import com.edu.aianalysis.module.internship.entity.InternshipRecord;
import com.edu.aianalysis.module.internship.util.GradeNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InternshipAnalyticsService {

    private final InternshipRecordService recordService;

    public InternshipAnalyticsResponse analyze(InternshipQueryRequest query) {
        List<InternshipRecord> records = recordService.listEntities(query);
        long totalCount = records.size();
        long totalDays = records.stream().mapToLong(r -> r.getDurationDays() == null ? 0 : r.getDurationDays()).sum();
        double avgDays = totalCount == 0 ? 0 : (double) totalDays / totalCount;

        return InternshipAnalyticsResponse.builder()
                .totalCount(totalCount)
                .totalDays(totalDays)
                .avgDays(round2(avgDays))
                .bySemester(groupBy(records, InternshipRecord::getSemester))
                .byMajor(groupBy(records, InternshipRecord::getMajor))
                .byType(groupBy(records, InternshipRecord::getInternshipType))
                .byGrade(groupByGrade(records))
                .byDurationRange(groupByDuration(records))
                .build();
    }

    public List<String> filterOptions(String field) {
        List<InternshipRecord> all = recordService.listEntities(new InternshipQueryRequest());
        return switch (field) {
            case "semester" -> distinct(all, InternshipRecord::getSemester);
            case "major" -> distinct(all, InternshipRecord::getMajor);
            case "grade" -> distinctGrades(all);
            case "internshipType" -> distinct(all, InternshipRecord::getInternshipType);
            default -> List.of();
        };
    }

    private List<InternshipAnalyticsResponse.DimensionStat> groupBy(
            List<InternshipRecord> records,
            java.util.function.Function<InternshipRecord, String> getter) {
        Map<String, List<InternshipRecord>> grouped = records.stream()
                .collect(Collectors.groupingBy(r -> {
                    String key = getter.apply(r);
                    return key == null || key.isBlank() ? "未填写" : key;
                }));
        return grouped.entrySet().stream()
                .map(e -> toStat(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(InternshipAnalyticsResponse.DimensionStat::getCount).reversed())
                .toList();
    }

    private List<InternshipAnalyticsResponse.DimensionStat> groupByGrade(List<InternshipRecord> records) {
        Map<String, List<InternshipRecord>> grouped = records.stream()
                .collect(Collectors.groupingBy(r -> GradeNormalizer.normalize(r.getGrade())));
        return grouped.entrySet().stream()
                .map(e -> toStat(e.getKey(), e.getValue()))
                .sorted(Comparator
                        .comparingInt((InternshipAnalyticsResponse.DimensionStat stat) ->
                                GradeNormalizer.sortKey(stat.getName()))
                        .thenComparing(InternshipAnalyticsResponse.DimensionStat::getName))
                .toList();
    }

    private List<String> distinctGrades(List<InternshipRecord> records) {
        return records.stream()
                .map(InternshipRecord::getGrade)
                .map(GradeNormalizer::normalize)
                .filter(g -> !"未填写".equals(g))
                .distinct()
                .sorted(Comparator.comparingInt(GradeNormalizer::sortKey))
                .toList();
    }

    private List<InternshipAnalyticsResponse.DimensionStat> groupByDuration(List<InternshipRecord> records) {
        Map<String, List<InternshipRecord>> grouped = new LinkedHashMap<>();
        grouped.put("1-30天", new ArrayList<>());
        grouped.put("31-60天", new ArrayList<>());
        grouped.put("61-90天", new ArrayList<>());
        grouped.put("90天以上", new ArrayList<>());

        for (InternshipRecord record : records) {
            int days = record.getDurationDays() == null ? 0 : record.getDurationDays();
            if (days <= 30) {
                grouped.get("1-30天").add(record);
            } else if (days <= 60) {
                grouped.get("31-60天").add(record);
            } else if (days <= 90) {
                grouped.get("61-90天").add(record);
            } else {
                grouped.get("90天以上").add(record);
            }
        }

        return grouped.entrySet().stream()
                .map(e -> toStat(e.getKey(), e.getValue()))
                .toList();
    }

    private InternshipAnalyticsResponse.DimensionStat toStat(String name, List<InternshipRecord> list) {
        long count = list.size();
        long days = list.stream().mapToLong(r -> r.getDurationDays() == null ? 0 : r.getDurationDays()).sum();
        double avg = count == 0 ? 0 : (double) days / count;
        return InternshipAnalyticsResponse.DimensionStat.builder()
                .name(name)
                .count(count)
                .totalDays(days)
                .avgDays(round2(avg))
                .build();
    }

    private List<String> distinct(List<InternshipRecord> records,
                                  java.util.function.Function<InternshipRecord, String> getter) {
        return records.stream()
                .map(getter)
                .filter(v -> v != null && !v.isBlank())
                .distinct()
                .sorted()
                .toList();
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
