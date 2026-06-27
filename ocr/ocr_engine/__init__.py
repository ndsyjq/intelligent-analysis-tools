"""
OCR Engine - 证书识别系统核心模块

包含:
    - 图片预处理 (preprocessor)
    - OCR识别 (recognizer)
    - PDF解析 (pdf_parser)
    - 文档版面分析 (layout_analyzer)
    - 大模型信息抽取 (info_extractor)
    - 智能比对 (smart_matcher)
    - 规则引擎 (rule_engine)
    - 云端视觉 OCR (cloud_ocr)
    - 主流水线 (pipeline)
"""

from .pipeline import OCRPipeline
from .schemas import (
    OcrResult,
    CertificateInfo,
    TextBlock,
    LayoutRegion,
    MatchResult,
    PreprocessConfig,
)

__all__ = [
    "OCRPipeline",
    "OcrResult",
    "CertificateInfo",
    "TextBlock",
    "LayoutRegion",
    "MatchResult",
    "PreprocessConfig",
]
