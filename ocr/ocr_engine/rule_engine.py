"""
OCR 规则引擎 — 基于配置的文本后处理

能力:
    - 奖项名称标准化（国家一等奖 → 一等奖）
    - 竞赛名称统一（互联网+ → 中国国际大学生创新大赛）
    - 文本清理（移除多余空格、空白符）
    - 可配置的规则集（YAML/JSON）
    - 自定义正则表达式规则
"""

import logging
import re
from pathlib import Path
from typing import Any, Dict, List, Optional

logger = logging.getLogger("ocr.rule_engine")

# ── 默认规则集 ─────────────────────────────────

DEFAULT_RULES: Dict[str, Dict[str, List[str]]] = {
    # ── 奖励等级：金银铜→一二三等 ──
    "奖励等级": {
        "一等奖": [
            "一等奖", "一等", "国家一等奖", "全国一等奖",
            "国家级一等奖", "全国决赛一等奖", "初赛一等奖",
            "金奖", "金牌", "冠军", "第一名", "第1名",
            "国家金奖", "全国金奖",
        ],
        "二等奖": [
            "二等奖", "二等", "国家二等奖", "全国二等奖",
            "国家级二等奖", "全国决赛二等奖", "初赛二等奖",
            "银奖", "银牌", "亚军", "第二名", "第2名",
            "国家银奖", "全国银奖",
        ],
        "三等奖": [
            "三等奖", "三等", "国家三等奖", "全国三等奖",
            "国家级三等奖", "全国决赛三等奖", "初赛三等奖",
            "铜奖", "铜牌", "季军", "第三名", "第3名",
            "国家铜奖", "全国铜奖",
        ],
        "特等奖": [
            "特等奖", "特别奖", "最高奖",
            "国家特等奖", "全国特等奖",
        ],
        "优秀奖": [
            "优秀奖", "优胜奖", "鼓励奖", "参与奖",
            "入围奖", "佳作奖",
            "成功参赛奖", "成功参与奖",
            "Successful Participant", "参赛证明",
        ],
    },
    # ── 竞赛级别：决赛→国家级，省赛/复赛→省级 ──
    "竞赛级别": {
        "国家级": [
            "国家级", "国家", "全国", "全国赛", "国赛",
            "全国总决赛", "全国决赛", "国家决赛", "全国大赛", "国家大赛",
            "国家级A类", "国家级B类", "国家级C类",
            "A类", "B类",
        ],
        "省级": [
            "省级", "省赛", "省部级",
            "区域赛", "大区赛", "地区赛",
            "全国初赛", "全国复赛", "全国选拔赛",
            "省赛选拔赛", "省赛复赛", "省区赛",
            "省级初赛", "省级复赛",
        ],
        "校级": [
            "校级", "校赛", "院级", "院赛",
        ],
    },
    # ── 竞赛名称标准化 ──
    "竞赛名称": {
        "中国国际大学生创新大赛": [
            "中国国际大学生创新大赛",
            "中国国际\"互联网+\"大学生创新创业大赛",
            "互联网+", "互联网加大赛", "互联网+大学生创新创业大赛",
            "中国\"互联网+\"大学生创新创业大赛",
            "建行杯\"辽宁省大学生创新大赛",
            "建行杯辽宁省大学生创新大赛",
        ],
        "挑战杯": [
            "挑战杯", "挑战杯全国大学生课外学术科技作品竞赛",
            "\"挑战杯\"全国大学生课外学术科技作品竞赛",
        ],
        "创青春": [
            "创青春", "创青春全国大学生创业大赛",
            "\"创青春\"全国大学生创业大赛",
        ],
        "蓝桥杯全国软件和信息技术专业人才大赛": [
            "蓝桥杯", "蓝桥杯大赛",
            "蓝桥杯全国软件和信息技术专业人才大赛",
            "蓝桥杯全国大学生软件和信息技术大赛",
            "蓝桥杯全国软件和信息技术大赛",
        ],
        "全国大学生数学建模竞赛": [
            "全国大学生数学建模竞赛", "数学建模国赛",
            "高教社杯全国大学生数学建模竞赛", "CUMCM",
        ],
        "美国大学生数学建模竞赛": [
            "美国大学生数学建模竞赛", "美赛",
            "MCM", "ICM", "Mathematical Contest In Modeling", "MCM/ICM",
        ],
        "全国大学生电子设计竞赛": [
            "全国大学生电子设计竞赛", "电赛", "全国电子设计大赛",
        ],
        "全国大学生数学竞赛": [
            "全国大学生数学竞赛", "大学生数学竞赛",
        ],
        "全国大学生英语竞赛": [
            "全国大学生英语竞赛", "大学生英语竞赛", "NECCS", "大英赛",
        ],
        "BETT杯全国大学生英语大赛": [
            "BETT杯", "BETT杯全国大学生英语词汇大赛",
            "BETT杯全国大学生英语阅读大赛",
            "第三届\"BETT杯\"全国大学生英语词汇大赛",
            "第三届'BETT杯'全国大学生英语词汇大赛",
        ],
        "中外传播杯全国大学生英语大赛": [
            "中外传播杯", "\"中外传播杯\"全国大学生英语大赛",
            "中外传播杯全国大学生英语词汇大赛",
        ],
        "21世纪杯全国英语演讲比赛": [
            "21世纪杯", "\"21世纪杯\"全国英语演讲比赛",
            "21世纪杯全国英语演讲比赛",
            "中国日报社\"21世纪杯\"全国英语演讲比赛",
        ],
        "全国大学生计算机设计竞赛": [
            "全国大学生计算机设计竞赛", "计算机设计大赛",
            "辽宁省普通高等学校本科大学生计算机设计竞赛",
        ],
        "中国机器人及人工智能大赛": [
            "中国机器人及人工智能大赛",
            "全国大学生机器人及人工智能大赛",
            "第二十六届中国机器人及人工智能大赛",
        ],
        "全国大学生电子商务三创赛": [
            "三创赛", "全国大学生电子商务\"创新、创意及创业\"挑战赛",
            "全国大学生电子商务三创赛", "电子商务三创赛",
        ],
        "全国大学生集成电路创新创业大赛": [
            "集创赛", "全国大学生集成电路创新创业大赛",
        ],
        "全国大学生金融挑战赛": [
            "全国大学生金融挑战赛", "全国大学生金融精英挑战赛",
            "东方财富杯", "\"东方财富杯\"全国大学生金融挑战赛",
        ],
        "全国大学生市场调查与分析大赛": [
            "全国大学生市场调查与分析大赛",
            "正大杯", "正大杯全国大学生市场调查与分析大赛",
        ],
        "全国应用型人才综合技能大赛": [
            "全国应用型人才综合技能大赛", "应用型人才技能大赛",
        ],
        "全国三维数字化创新设计大赛": [
            "全国三维数字化创新设计大赛", "3D大赛", "全国3D大赛",
        ],
        "iCAN大学生创新创业大赛": [
            "iCAN", "iCAN大学生创新创业大赛",
            "iCAN大学生创新创业大赛全国总决赛",
        ],
        "创意中国设计大奖": [
            "创意中国", "创意中国设计大奖",
            "创意中国·全国设计艺术大奖赛",
        ],
        "全国大学生软件测试大赛": [
            "全国大学生软件测试大赛", "全国大学生软件测试大赛总决赛",
        ],
        "全国大学生创新创业能力大赛": [
            "全国大学生创新创业能力大赛", "大学生创新创业能力大赛",
        ],
        "传智杯全国IT技能大赛": [
            "传智杯", "传智杯全国IT技能大赛",
        ],
    },
}

# ── 文本清理规则 ────────────────────────────────

TEXT_CLEANUP_PATTERNS: List[tuple] = [
    # (正则, 替换为, 说明)
    (r"\s+", " ", "合并多个空白"),
    (r"^\s+|\s+$", "", "去除首尾空白"),
    (r"(\d)\s+(\d)", r"\1\2", "合并数字间的空格"),
    (r"指导\s*教\s*师\s*[：:]\s*", "指导教师：", "统一指导教师格式"),
    (r"获\s*奖\s*者\s*[：:]\s*", "获奖者：", "统一获奖者格式"),
]


class RuleEngine:
    """规则引擎 — 文本标准化后处理"""

    def __init__(self, rules: Optional[Dict[str, Dict[str, List[str]]]] = None):
        """
        Args:
            rules: 自定义规则集，格式为 {分类: {标准值: [别名列表]}}
                   为 None 时使用默认规则
        """
        self.rules: Dict[str, Dict[str, List[str]]] = rules or DEFAULT_RULES

        # 构建反向索引: 别名 → (标准值, 分类)
        self._alias_map: Dict[str, tuple] = {}
        self._rebuild_index()

        # 文本清理规则
        self._cleanup_patterns = TEXT_CLEANUP_PATTERNS.copy()

    def _rebuild_index(self):
        """重建别名→标准值的反向索引"""
        self._alias_map.clear()
        for category, mappings in self.rules.items():
            for canonical, aliases in mappings.items():
                for alias in aliases:
                    normalized_alias = self._normalize_key(alias)
                    if normalized_alias not in self._alias_map:
                        self._alias_map[normalized_alias] = (canonical, category)
                    else:
                        # 保留更短的标准值（通常是更规范的）
                        existing, _ = self._alias_map[normalized_alias]
                        if len(canonical) < len(existing):
                            self._alias_map[normalized_alias] = (canonical, category)

    # ── 主入口 ────────────────────────────────

    def apply(self, text: str) -> str:
        """应用所有规则处理文本"""
        text = self.clean_text(text)
        return text

    def normalize_value(self, value: str, category: Optional[str] = None) -> Optional[str]:
        """
        将值标准化为规范形式
        Args:
            value: 原始值
            category: 如果指定，仅在该分类中查找
        Returns:
            标准化后的值，未找到则返回原值
        """
        key = self._normalize_key(value)

        # 1. 先查反向索引
        if key in self._alias_map:
            canonical, cat = self._alias_map[key]
            if category is None or cat == category:
                return canonical

        # 2. 模糊匹配
        if category and category in self.rules:
            for canonical, aliases in self.rules[category].items():
                for alias in aliases:
                    if self._partial_match(key, self._normalize_key(alias)):
                        return canonical

        # 未匹配，返回原值
        return value

    def normalize_dict(self, data: Dict[str, Any]) -> Dict[str, Any]:
        """
        将字典中所有值标准化
        Args:
            data: 包含待标准化值的字典
        Returns:
            标准化后的字典
        """
        result = {}
        # 字段名到规则分类的映射
        # 注意：竞赛名称不做归一化，证书上写什么就是什么
        field_to_category = {
            "奖励等级": "奖励等级",
            "award_level": "奖励等级",
            "获奖等级": "奖励等级",
            "奖项等级": "奖励等级",
            "竞赛级别": "竞赛级别",
            "competition_level": "竞赛级别",
            "竞赛组别": "竞赛组别",
            "competition_group": "竞赛组别",
        }

        for key, value in data.items():
            if isinstance(value, str):
                category = field_to_category.get(key)
                result[key] = self.normalize_value(value, category)
            else:
                result[key] = value
        return result

    # ── 文本清理 ──────────────────────────────

    def clean_text(self, text: str) -> str:
        """应用文本清理规则"""
        for pattern, replacement, _ in self._cleanup_patterns:
            text = re.sub(pattern, replacement, text)
        return text.strip()

    def add_cleanup_rule(self, pattern: str, replacement: str, description: str = ""):
        """添加自定义文本清理规则"""
        self._cleanup_patterns.append((pattern, replacement, description))

    # ── 规则管理 ──────────────────────────────

    def add_rule(self, category: str, canonical: str, aliases: List[str]):
        """添加新规则"""
        if category not in self.rules:
            self.rules[category] = {}
        self.rules[category][canonical] = aliases
        self._rebuild_index()

    def remove_rule(self, category: str, canonical: str):
        """删除规则"""
        if category in self.rules and canonical in self.rules[category]:
            del self.rules[category][canonical]
            if not self.rules[category]:
                del self.rules[category]
            self._rebuild_index()

    def get_rules(self) -> Dict[str, Dict[str, List[str]]]:
        """获取当前全部规则"""
        return self.rules

    def load_rules_from_file(self, path: str):
        """从 YAML/JSON 文件加载规则"""
        import json
        filepath = Path(path)
        if not filepath.exists():
            raise FileNotFoundError(f"规则文件不存在: {path}")

        if filepath.suffix in (".yaml", ".yml"):
            try:
                import yaml
                with open(filepath, "r", encoding="utf-8") as f:
                    data = yaml.safe_load(f)
            except ImportError:
                raise ImportError("pyyaml 未安装。请运行: pip install pyyaml")
        elif filepath.suffix == ".json":
            with open(filepath, "r", encoding="utf-8") as f:
                data = json.load(f)
        else:
            raise ValueError(f"不支持的文件格式: {filepath.suffix}")

        self.rules = data
        self._rebuild_index()
        logger.info(f"从文件加载了 {len(self.rules)} 个规则分类: {path}")

    def save_rules_to_file(self, path: str):
        """保存规则到 YAML 文件"""
        import yaml
        filepath = Path(path)
        with open(filepath, "w", encoding="utf-8") as f:
            yaml.dump(self.rules, f, allow_unicode=True, default_flow_style=False)
        logger.info(f"规则已保存到: {path}")

    # ── 辅助方法 ──────────────────────────────

    @staticmethod
    def _normalize_key(text: str) -> str:
        """标准化键值用于比较"""
        text = text.strip()
        # 移除空白
        text = re.sub(r"\s+", "", text)
        # 移除常见标点
        text = re.sub(r"[，。！？、；：""''（）《》【】\"'·•]", "", text)
        return text.lower()

    @staticmethod
    def _partial_match(text: str, pattern: str) -> bool:
        """检查 text 是否包含 pattern 或 pattern 包含 text"""
        return pattern in text or text in pattern

    # ── 信息提取辅助 ──────────────────────────

    def extract_with_patterns(
        self, text: str, patterns: Dict[str, List[str]]
    ) -> Dict[str, Optional[str]]:
        """
        使用正则表达式模式从文本中提取信息
        Args:
            text: 输入文本
            patterns: {字段名: [正则模式列表]}
        Returns:
            {字段名: 提取的值}
        """
        results = {}
        for field, pattern_list in patterns.items():
            value = None
            for pattern in pattern_list:
                m = re.search(pattern, text)
                if m:
                    value = m.group(1) if m.lastindex else m.group(0)
                    # 清理提取的值
                    value = re.sub(r"^\s*[：:]\s*", "", value)
                    value = value.strip()
                    break
            results[field] = value
        return results


# ── 默认证书提取模式 ───────────────────────────

CERTIFICATE_PATTERNS = {
    "学生姓名": [
        r"学生[：:]\s*(\S+)",
        r"获奖者[：:]\s*(\S+)",
        r"选手[：:]\s*(\S+)",
        r"姓名[：:]\s*(\S+)",
        r"同学[：:]\s*(\S+)",
        r"(?:同学|选手|学生)\s+(\S{2,4})\s+(?:在|于|荣|获)",
    ],
    "指导教师": [
        r"指导教师[：:]\s*(\S+)",
        r"指导老师[：:]\s*(\S+)",
        r"导师[：:]\s*(\S+)",
        r"辅导教师[：:]\s*(\S+)",
    ],
    "学校": [
        r"学校[：:]\s*(.+?)(?:$|\n)",
        r"院校[：:]\s*(.+?)(?:$|\n)",
        r"单位[：:]\s*(.+?)(?:$|\n)",
        r"(.+大学)",
        r"(.+学院)",
    ],
    "日期": [
        r"(\d{4}\s*[-年]\s*\d{1,2}\s*[-月]\s*\d{1,2}\s*日?)",
        r"(\d{4}\s*[-/]\s*\d{1,2}\s*[-/]\s*\d{1,2})",
        r"(\d{4}年\d{1,2}月)",
        r"(\d{4}年)",
    ],
}
