INSERT INTO competition_award
(year, competition_name, competition_level, student_id, student_name, class_name, department, education_level,
 work_name, status, competition_leader, instructor, is_team, team_name, is_main_member,
 award_level, award_semester, award_date, reward_level, innovation_practice, remark, certificate_file_name)
VALUES
('2026', '蓝桥杯全国软件和信息技术专业人才大赛', '省级', '20240001001', '张三', '软件24001', '软件学院', '本科',
 'Java软件开发大学B组', 'passed', '李老师', 'wangwu', 0, '', 1,
 '一等奖', '第二学期', '2026-05-17', '一等奖', '2', '', 'demo-certificate.pdf'),

('2026', '全国大学生机器人与算法竞赛', '国家级', '20240001002', '李四', '软件24001', '软件学院', '本科',
 '个人赛', 'pending', '李老师', 'wangwu', 0, '', 1,
 '二等奖', '第二学期', '2026-06-01', '二等奖', '2', '', NULL),

('2026', '全国大学生机器人与算法竞赛', '国家级', '20240001003', '王五', '计算机23001', '计算机学院', '本科',
 '个人赛', 'diff', '李老师', 'wangwu', 0, '', 1,
 '三等奖', '第二学期', '2026-06-01', '三等奖', '2', '', 'demo-certificate.jpg'),

('2026', '全国大学生机器人与算法竞赛', '国家级', '20240001004', '赵六', '计算机23001', '计算机学院', '本科',
 '个人赛', 'passed', '李老师', 'wangwu', 0, '', 1,
 '三等奖', '第二学期', '2026-06-01', '三等奖', '2', '', NULL),

('2026', '全国大学生机器人与算法竞赛', '国家级', '20240001005', '孙七', '计算机23001', '计算机学院', '本科',
 '个人赛', 'passed', '李老师', 'wangwu', 0, '', 1,
 '三等奖', '第二学期', '2026-06-01', '三等奖', '2', '', NULL),

('2026', '全国大学生机器人与算法竞赛', '国家级', '20240001006', '周八', '计算机23001', '计算机学院', '本科',
 '个人赛', 'passed', '李老师', 'wangwu', 0, '', 1,
 '三等奖', '第二学期', '2026-06-01', '三等奖', '2', '', NULL);

-- 预设第3条不一致的识别结果（演示比对）
INSERT INTO certificate_extraction
(award_id, participant_name, student_id, competition_name, competition_level, work_name,
 award_level, award_year, award_date, supervisor, ocr_full_text, ocr_confidence, ocr_provider,
 ocr_time_ms, vision_used, extracted_json, compare_json)
SELECT
    a.id, a.student_name, a.student_id, a.competition_name, a.competition_level, a.work_name,
    '二等奖', a.year, '2026-06-01', a.instructor,
    '全国大学生机器人与算法竞赛 二等奖 王五 20240001003', 0.8800, 'mock-ocr', 3200, 0,
    JSON_OBJECT(
        'participantName', a.student_name,
        'studentId', a.student_id,
        'competitionName', a.competition_name,
        'competitionLevel', a.competition_level,
        'workName', a.work_name,
        'awardLevel', '二等奖',
        'awardYear', a.year,
        'awardDate', '2026-06-01',
        'supervisor', a.instructor,
        'ocrConfidence', 0.88,
        'processTimeMs', 3200,
        'ocrProvider', 'mock-ocr',
        'visionUsed', false
    ),
    JSON_ARRAY(
        JSON_OBJECT('key','year','label','年度','form',a.year,'cert',a.year,'matched',true),
        JSON_OBJECT('key','competitionName','label','竞赛名称','form',a.competition_name,'cert',a.competition_name,'matched',true),
        JSON_OBJECT('key','awardLevel','label','获奖等级','form',a.award_level,'cert','二等奖','matched',false)
    )
FROM competition_award a
WHERE a.student_id = '20240001003';

-- 实习示例数据已移除，请通过 Excel 导入正式数据
