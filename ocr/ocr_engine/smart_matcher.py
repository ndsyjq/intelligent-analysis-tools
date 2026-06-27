"""
智能比对模块 — 模糊匹配 + 归一化

能力:
    - RapidFuzz 多种模糊匹配算法
    - difflib 序列匹配备选
    - 文本归一化（去空格、全半角转换、繁简转换等）
    - 可配置阈值
    - 部分匹配（子串匹配）
"""

import logging
import re
from typing import Any, Dict, List, Optional, Tuple

from .schemas import MatchResult

logger = logging.getLogger("ocr.smart_matcher")

# RapidFuzz 方法映射
FUZZ_METHODS = {
    "ratio": "简单比值",
    "partial_ratio": "部分比值",
    "token_sort_ratio": "词排序比值",
    "token_set_ratio": "词集合比值",
    "partial_token_sort_ratio": "部分词排序比值",
    "WRatio": "加权比值",
    "QRatio": "快速比值",
}


class SmartMatcher:
    """智能比对器 — 模糊匹配、归一化比对"""

    def __init__(self, default_threshold: float = 0.75, default_method: str = "token_sort_ratio"):
        """
        Args:
            default_threshold: 默认匹配阈值 (0-1 → 映射到 0-100)
            default_method: 默认匹配方法
        """
        self.default_threshold = self._to_score(default_threshold)
        self.default_method = default_method

    # ── 主入口 ────────────────────────────────

    def match(
        self,
        text1: str,
        text2: str,
        threshold: Optional[float] = None,
        method: Optional[str] = None,
    ) -> MatchResult:
        """
        比对两段文本
        Args:
            text1: 待比对文本（如 OCR 输出）
            text2: 目标文本（如数据库中的值）
            threshold: 匹配阈值 (0-1 或 0-100)
            method: 匹配方法
        Returns:
            MatchResult
        """
        method = method or self.default_method
        threshold = self._resolve_threshold(threshold)

        # 归一化
        n1 = self.normalize(text1)
        n2 = self.normalize(text2)

        # 执行模糊匹配
        score = self._fuzz_match(n1, n2, method)

        # 额外检查：如果模糊匹配不高，试试部分匹配
        if score < threshold and method not in ("partial_ratio", "partial_token_sort_ratio"):
            partial_score = self._fuzz_match(n1, n2, "partial_ratio")
            if partial_score > score:
                method = "partial_ratio"
                score = partial_score

        return MatchResult(
            is_match=score >= threshold,
            score=round(score, 1),
            normalized_input=n1,
            normalized_target=n2,
            method=method,
            details={
                "threshold": threshold,
                "original_text1": text1,
                "original_text2": text2,
            },
        )

    def batch_match(
        self,
        text: str,
        candidates: List[str],
        threshold: Optional[float] = None,
        method: Optional[str] = None,
    ) -> List[MatchResult]:
        """
        将一段文本与多个候选进行比对
        返回所有结果，按分数降序排列
        """
        results = [self.match(text, c, threshold, method) for c in candidates]
        results.sort(key=lambda r: r.score, reverse=True)
        return results

    def find_best_match(
        self,
        text: str,
        candidates: List[str],
        threshold: Optional[float] = None,
    ) -> Optional[MatchResult]:
        """找到最佳匹配"""
        results = self.batch_match(text, candidates, threshold)
        if results and results[0].is_match:
            return results[0]
        return None

    # ── 模糊匹配核心 ──────────────────────────

    def _fuzz_match(self, text1: str, text2: str, method: str) -> float:
        """使用 RapidFuzz 进行模糊匹配"""
        try:
            from rapidfuzz import fuzz, process
        except ImportError:
            logger.warning("rapidfuzz 未安装，回退到 difflib")
            return self._difflib_match(text1, text2)

        func = getattr(fuzz, method, None)
        if func is None:
            logger.warning(f"未知的匹配方法 '{method}'，使用 token_sort_ratio")
            func = fuzz.token_sort_ratio

        return func(text1, text2)

    @staticmethod
    def _difflib_match(text1: str, text2: str) -> float:
        """使用标准库 difflib 进行匹配"""
        import difflib
        return difflib.SequenceMatcher(None, text1, text2).ratio() * 100

    # ── 文本归一化 ────────────────────────────

    @staticmethod
    def normalize(text: str) -> str:
        """
        文本归一化处理
        - 去除多余空格
        - 全角字符转半角
        - 统一标点符号
        """
        text = text.strip()
        # 移除中文之间的空格
        text = re.sub(r"(?<=[一-鿿])\s+(?=[一-鿿])", "", text)
        # 多个空格合并为一个
        text = re.sub(r"\s+", " ", text)
        # 全角数字和字母转半角
        text = SmartMatcher._full_to_half(text)
        return text

    @staticmethod
    def normalize_aggressive(text: str) -> str:
        """
        激进归一化：去除所有对匹配无意义的字符
        - 移除标点符号
        - 移除常见前缀（如"指导教师："）
        """
        text = SmartMatcher.normalize(text)
        # 移除常见前缀
        prefixes = [
            "指导教师", "指导教师：", "指导教师:",
            "学生", "学生：", "学生:",
            "学校", "学校：", "学校:",
        ]
        for p in prefixes:
            if text.startswith(p):
                text = text[len(p):]
                break
        # 移除常见标点（使用 translate 避免 regex 转义问题）
        import string
        punct = "，。！？、；：""''（）《》【】" + string.punctuation
        trans = str.maketrans("", "", punct)
        text = text.translate(trans)
        return text.strip()

    @staticmethod
    def _full_to_half(text: str) -> str:
        """全角字符转半角"""
        result = []
        for ch in text:
            code = ord(ch)
            if 0xFF01 <= code <= 0xFF5E:  # 全角标点
                result.append(chr(code - 0xFEE0))
            elif code == 0x3000:  # 全角空格
                result.append(" ")
            else:
                result.append(ch)
        return "".join(result)

    # ── 专用方法 ──────────────────────────────

    def match_name(self, name1: str, name2: str) -> MatchResult:
        """
        姓名比对 — 使用较严格的阈值
        处理情况: "张三" vs "张 三"（中间有空格）
        """
        # 对姓名使用更严格的匹配
        n1 = self.normalize_aggressive(name1)
        n2 = self.normalize_aggressive(name2)
        score = self._fuzz_match(n1, n2, "ratio")
        threshold = 80  # 姓名匹配需要较高分数

        return MatchResult(
            is_match=score >= threshold,
            score=round(score, 1),
            normalized_input=n1,
            normalized_target=n2,
            method="ratio",
            details={"threshold": threshold, "type": "name"},
        )

    def match_award(self, award1: str, award2: str) -> MatchResult:
        """
        奖项比对 — 处理 "国家一等奖" vs "一等奖" 等情况
        """
        n1 = self.normalize_aggressive(award1)
        n2 = self.normalize_aggressive(award2)

        # 移除"国家"、"全国"等修饰前缀
        for prefix in ["国家", "全国", "省级", "市级", "校级"]:
            n1 = re.sub(rf"^{prefix}", "", n1)
            n2 = re.sub(rf"^{prefix}", "", n2)

        score = self._fuzz_match(n1, n2, "partial_ratio")
        threshold = 85

        return MatchResult(
            is_match=score >= threshold,
            score=round(score, 1),
            normalized_input=n1,
            normalized_target=n2,
            method="partial_ratio",
            details={"threshold": threshold, "type": "award"},
        )

    # ── 工具方法 ──────────────────────────────

    @staticmethod
    def _to_score(value: float) -> float:
        """将 0-1 范围的阈值转为 0-100"""
        if value <= 1.0:
            return value * 100
        return value

    def _resolve_threshold(self, threshold: Optional[float]) -> float:
        if threshold is None:
            return self.default_threshold
        return self._to_score(threshold)
