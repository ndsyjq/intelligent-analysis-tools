package com.edu.aianalysis.integration.llm;

public final class CertificateExtractionPrompt {

    private CertificateExtractionPrompt() {
    }

    public static final String TRANSCRIBE_PROMPT = """
            请完整、逐字转录这张竞赛获奖证书上的全部可见文字。
            要求：
            1. 不要遗漏小字、括号内容、印章文字、页眉页脚、落款日期。
            2. 保留原文顺序，不同区域用换行分隔。
            3. 只输出转录文本，不要解释，不要 JSON。
            """;

    public static final String STRUCTURE_PROMPT = """
            你是竞赛获奖证书信息抽取专家。请仅根据下方证书原文提取结构化信息。
            禁止猜测、禁止编造、禁止参考任何系统填报数据；证书上没有的字段必须返回空字符串 ""。

            请返回 JSON，字段说明：
            - awardYear：竞赛举办年度（如“2025年度…”中的2025）；证书只写届数、无年度则留空
            - competitionName：证书上的竞赛全称
            - competitionLevel：证书上的赛段/级别原文（决赛、国赛、省赛、全国复赛、全国初赛、国家级、省级等）
            - participantName：获奖学生姓名（个人赛）或证书上的姓名
            - studentId：学号（有则填，无则留空）
            - workName：获奖作品/项目名称（不是竞赛名称，不是组别）
            - awardLevel：获奖等级（特等奖/一等奖/二等奖/三等奖/优秀奖/金奖/银奖/铜奖）
            - awardDate：证书获奖日期，格式 yyyy-MM-dd；无法确定则留空
            - supervisor：指导教师，按证书出现顺序，逗号分隔；无则留空
            - competitionGroup：竞赛组别/赛道/分项/赛项（如 A组、B组、大学组、创业实践、Java软件开发大学B组）；不是作品全称
            - teamName：团队/组队名称；个人赛留空

            特别注意：
            1. workName 与 competitionGroup 不能相同；若证书只写作品没写组别，competitionGroup 留空。
            2. 指导教师只写证书上出现的姓名，不要把单位、职称写入。
            3. 日期优先读证书落款或“于xxxx年xx月xx日”。

            只返回 JSON，不要 markdown，不要解释。

            证书原文：
            """;

    public static final String VISION_STRUCTURE_PROMPT = """
            你是竞赛获奖证书信息抽取专家。请直接阅读证书图片，提取结构化信息。
            禁止猜测、禁止编造；证书上没有的字段返回空字符串 ""。

            返回 JSON 字段：
            awardYear, competitionName, competitionLevel, participantName, studentId,
            workName, awardLevel, awardDate, supervisor, competitionGroup, teamName

            字段含义与要求同结构化抽取：workName 是作品名，competitionGroup 是组别/赛道（不能与作品名相同），
            supervisor 为证书上指导教师（按顺序，逗号分隔），awardDate 格式 yyyy-MM-dd。

            只返回 JSON，不要 markdown，不要解释。
            """;
}
