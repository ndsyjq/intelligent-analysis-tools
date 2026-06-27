"""
OCR Engine 配置文件
所有配置可通过环境变量覆盖，也可通过 .env 文件设置
"""

import os
from pathlib import Path
from typing import Optional

# 加载 .env 文件（优先级低于系统环境变量）
try:
    from dotenv import load_dotenv
    _env_file = Path(__file__).resolve().parent / ".env"
    if _env_file.exists():
        load_dotenv(_env_file, override=False)
except ImportError:
    pass

# ── Paths ───────────────────────────────────────────
BASE_DIR = Path(__file__).resolve().parent
UPLOAD_DIR = BASE_DIR / "uploads"
OUTPUT_DIR = BASE_DIR / "outputs"
RULES_FILE = BASE_DIR / "ocr_rules.yaml"

# Ensure directories exist
UPLOAD_DIR.mkdir(parents=True, exist_ok=True)
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

# ── PaddleOCR ───────────────────────────────────────
OCR_USE_GPU: bool = os.getenv("OCR_USE_GPU", "false").lower() == "true"
OCR_LANG: str = os.getenv("OCR_LANG", "ch")
OCR_DET_MODEL_DIR: Optional[str] = os.getenv("OCR_DET_MODEL_DIR", None) or None
OCR_REC_MODEL_DIR: Optional[str] = os.getenv("OCR_REC_MODEL_DIR", None) or None
OCR_CLS_MODEL_DIR: Optional[str] = os.getenv("OCR_CLS_MODEL_DIR", None) or None
OCR_USE_ANGLE_CLS: bool = os.getenv("OCR_USE_ANGLE_CLS", "true").lower() == "true"
OCR_DET_LIMIT_SIDE_LEN: int = int(os.getenv("OCR_DET_LIMIT_SIDE_LEN", "2048"))
OCR_VERSION: str = os.getenv("OCR_VERSION", "PP-OCRv6")  # v6 works better for certificates
OCR_DET_DB_THRESH: float = float(os.getenv("OCR_DET_DB_THRESH", "0.15"))
OCR_DET_DB_BOX_THRESH: float = float(os.getenv("OCR_DET_DB_BOX_THRESH", "0.2"))
OCR_REC_SCORE_THRESH: float = float(os.getenv("OCR_REC_SCORE_THRESH", "0.2"))
OCR_REC_BATCH_NUM: int = int(os.getenv("OCR_REC_BATCH_NUM", "1"))

# ── Image Preprocessing ─────────────────────────────
PREPROCESS_MAX_DIMENSION: int = 2048  # max width/height, larger images get resized
PREPROCESS_DENOISE_STRENGTH: int = 10  # h parameter for NLM denoising
PREPROCESS_ENHANCE_CLIP_LIMIT: float = 2.0  # CLAHE clip limit
PREPROCESS_SKEW_ANGLE_THRESHOLD: float = 0.5  # ignore skews smaller than this (degrees)

# ── PDF ─────────────────────────────────────────────
PDF_DPI: int = int(os.getenv("PDF_DPI", "300"))  # rendering DPI for PDF→image
PDF_MAX_PAGES: int = int(os.getenv("PDF_MAX_PAGES", "50"))

# ── Layout Analysis ─────────────────────────────────
LAYOUT_ENABLED: bool = os.getenv("LAYOUT_ENABLED", "true").lower() == "true"
LAYOUT_MODEL: str = os.getenv("LAYOUT_MODEL", "PP-StructureV2")

# ── LLM ─────────────────────────────────────────────
LLM_PROVIDER: str = os.getenv("LLM_PROVIDER", "deepseek")
LLM_API_KEY: str = os.getenv("LLM_API_KEY", "")
LLM_BASE_URL: str = os.getenv("LLM_BASE_URL", "")
LLM_MODEL: str = os.getenv("LLM_MODEL", "deepseek-chat")
LLM_MAX_TOKENS: int = int(os.getenv("LLM_MAX_TOKENS", "1024"))
LLM_TEMPERATURE: float = float(os.getenv("LLM_TEMPERATURE", "0.1"))

# Provider defaults (used when LLM_BASE_URL / LLM_MODEL are not explicitly set)
LLM_PROVIDER_CONFIGS: dict = {
    "deepseek": {
        "base_url": "https://api.deepseek.com",
        "model": "deepseek-v4-pro",
        "description": "DeepSeek (深度求索)",
    },
    "qwen": {
        "base_url": "https://dashscope.aliyuncs.com/compatible-mode/v1",
        "model": "qwen-plus",
        "description": "Qwen (通义千问)",
    },
    "glm": {
        "base_url": "https://open.bigmodel.cn/api/paas/v4",
        "model": "glm-4-flash",
        "description": "GLM (智谱清言)",
    },
    "openai": {
        "base_url": "https://api.openai.com/v1",
        "model": "gpt-4o-mini",
        "description": "OpenAI",
    },
    "kimi": {
        "base_url": "https://api.moonshot.cn/v1",
        "model": "kimi-k2.6",
        "description": "Kimi (月之暗面)",
    },
}

# ── Cloud OCR Verification ──────────────────────────
CLOUD_OCR_API_KEY: str = os.getenv("CLOUD_OCR_API_KEY", "")
CLOUD_OCR_PROVIDER: str = os.getenv("CLOUD_OCR_PROVIDER", "kimi")
CLOUD_OCR_MODEL: str = os.getenv("CLOUD_OCR_MODEL", "")  # 空则使用 provider 默认模型
CLOUD_OCR_BASE_URL: str = os.getenv("CLOUD_OCR_BASE_URL", "")
CLOUD_OCR_MAX_TOKENS: int = int(os.getenv("CLOUD_OCR_MAX_TOKENS", "2048"))
CLOUD_OCR_THINKING_ENABLED: bool = os.getenv("CLOUD_OCR_THINKING_ENABLED", "false").lower() == "true"
CLOUD_OCR_TIMEOUT_SECONDS: float = float(os.getenv("CLOUD_OCR_TIMEOUT_SECONDS", "120"))
CLOUD_OCR_ENABLED: bool = os.getenv("CLOUD_OCR_ENABLED", "true").lower() == "true"
CLOUD_OCR_FIRST: bool = os.getenv("CLOUD_OCR_FIRST", "true").lower() == "true"
CLOUD_OCR_ONLY: bool = os.getenv("CLOUD_OCR_ONLY", "false").lower() == "true"

# ── Matching ────────────────────────────────────────
MATCH_DEFAULT_THRESHOLD: float = float(os.getenv("MATCH_THRESHOLD", "0.75"))
MATCH_METHOD: str = os.getenv("MATCH_METHOD", "token_sort_ratio")  # rapidfuzz method

# ── Server ──────────────────────────────────────────
SERVER_HOST: str = os.getenv("SERVER_HOST", "0.0.0.0")
SERVER_PORT: int = int(os.getenv("SERVER_PORT", "8000"))
MAX_UPLOAD_SIZE_MB: int = int(os.getenv("MAX_UPLOAD_SIZE_MB", "50"))
