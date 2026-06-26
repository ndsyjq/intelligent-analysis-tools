package com.edu.aianalysis.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 启动时确保实习相关表存在，且不会 DROP 已有数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InternshipSchemaInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS internship_record (
                    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
                    semester          VARCHAR(32)   NOT NULL COMMENT '学期',
                    student_id        VARCHAR(32)   NOT NULL COMMENT '学号',
                    student_name      VARCHAR(64)   NOT NULL COMMENT '姓名',
                    major             VARCHAR(100)  DEFAULT NULL COMMENT '专业',
                    grade             VARCHAR(16)   DEFAULT NULL COMMENT '年级',
                    class_name        VARCHAR(64)   DEFAULT NULL COMMENT '班级',
                    internship_type   VARCHAR(64)   DEFAULT NULL COMMENT '实习类型',
                    company_name      VARCHAR(200)  DEFAULT NULL COMMENT '实习单位',
                    position          VARCHAR(100)  DEFAULT NULL COMMENT '岗位',
                    start_date        DATE          NOT NULL COMMENT '开始日期',
                    end_date          DATE          NOT NULL COMMENT '结束日期',
                    duration_days     INT           NOT NULL COMMENT '实习天数',
                    instructor        VARCHAR(64)   DEFAULT NULL COMMENT '指导教师',
                    remark            VARCHAR(500)  DEFAULT NULL COMMENT '备注',
                    source_file       VARCHAR(255)  DEFAULT NULL COMMENT '来源文件名',
                    import_batch_id   VARCHAR(64)   DEFAULT NULL COMMENT '导入批次',
                    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    INDEX idx_semester (semester),
                    INDEX idx_major (major),
                    INDEX idx_grade (grade),
                    INDEX idx_type (internship_type),
                    INDEX idx_student (student_id, student_name)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实习记录'
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS internship_import_error (
                    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
                    import_batch_id   VARCHAR(64)   NOT NULL COMMENT '导入批次',
                    source_file       VARCHAR(255)  DEFAULT NULL COMMENT '来源文件名',
                    row_num           INT           NOT NULL COMMENT 'Excel行号',
                    student_id        VARCHAR(32)   DEFAULT NULL COMMENT '学号',
                    student_name      VARCHAR(64)   DEFAULT NULL COMMENT '姓名',
                    error_message     VARCHAR(500)  NOT NULL COMMENT '失败原因',
                    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    INDEX idx_batch (import_batch_id),
                    INDEX idx_student (student_id),
                    INDEX idx_created (created_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实习导入失败记录'
                """);

        log.info("Internship tables verified (CREATE IF NOT EXISTS)");
    }
}
