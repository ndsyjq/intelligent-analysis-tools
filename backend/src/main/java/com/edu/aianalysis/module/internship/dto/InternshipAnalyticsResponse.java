package com.edu.aianalysis.module.internship.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InternshipAnalyticsResponse {

    private long totalCount;
    private long totalDays;
    private double avgDays;
    private List<DimensionStat> bySemester;
    private List<DimensionStat> byMajor;
    private List<DimensionStat> byType;
    private List<DimensionStat> byGrade;
    private List<DimensionStat> byDurationRange;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DimensionStat {
        private String name;
        private long count;
        private long totalDays;
        private double avgDays;
    }
}
