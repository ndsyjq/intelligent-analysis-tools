"""
OCR API 路由 — FastAPI 接口

端点:
    POST   /api/ocr/recognize    上传文件进行OCR识别
    POST   /api/ocr/match        智能文本比对
    GET    /api/ocr/rules        获取当前规则集
    POST   /api/ocr/rules        更新规则集
    POST   /api/ocr/extract      从文本提取结构化信息
    GET    /api/ocr/health       服务健康检查
"""

import asyncio
import logging
import os
import time
import uuid
from pathlib import Path
from typing import Any, Dict, List, Optional

from fastapi import APIRouter, File, HTTPException, Query, UploadFile
from fastapi.responses import JSONResponse

import config
from ocr_engine.pipeline import OCRPipeline
from ocr_engine.schemas import (
    BatchMatchRequest,
    CertificateInfo,
    ExtractRequest,
    MatchRequest,
    MatchResult,
    OcrResult,
    PipelineOptions,
    PreprocessConfig,
    RuleItem,
    RuleSet,
)

logger = logging.getLogger("ocr.api")

router = APIRouter(prefix="/api/ocr", tags=["OCR"])

# ── 全局流水线实例 ──────────────────────────────

_pipeline: Optional[OCRPipeline] = None


def get_pipeline() -> OCRPipeline:
    """获取全局 OCR 流水线实例"""
    global _pipeline
    if _pipeline is None:
        _pipeline = OCRPipeline(
            use_gpu=config.OCR_USE_GPU,
            ocr_lang=config.OCR_LANG,
            enable_layout=config.LAYOUT_ENABLED,
            enable_llm=bool(config.LLM_API_KEY),
            llm_provider=config.LLM_PROVIDER,
            llm_api_key=config.LLM_API_KEY or None,
        )
        # 如果配置了 LLM，设置凭证
        if config.LLM_API_KEY:
            _pipeline.configure_llm(
                api_key=config.LLM_API_KEY,
                provider=config.LLM_PROVIDER,
                base_url=config.LLM_BASE_URL or None,
                model=config.LLM_MODEL,
            )
    return _pipeline


# ── 文件保存 ────────────────────────────────────

def save_upload_file(upload_file: UploadFile) -> Path:
    """保存上传文件到 uploads 目录"""
    # 生成唯一文件名
    original_name = Path(upload_file.filename or "upload")
    suffix = original_name.suffix.lower()
    unique_name = f"{uuid.uuid4().hex}{suffix}"

    file_path = config.UPLOAD_DIR / unique_name

    with open(file_path, "wb") as f:
        f.write(upload_file.file.read())

    logger.info(f"文件已保存: {file_path}")
    return file_path


# ── 端点 ────────────────────────────────────────


@router.get("/health")
async def health_check():
    """服务健康检查"""
    pipeline = get_pipeline()
    return {
        "status": "ok",
        "ocr_available": pipeline.ocr_available,
        "llm_available": pipeline.llm_available,
        "llm_provider": config.LLM_PROVIDER,
        "ocr_lang": config.OCR_LANG,
        "layout_enabled": config.LAYOUT_ENABLED,
    }


@router.post("/recognize", response_model=OcrResult)
async def recognize_certificate(
    file: UploadFile = File(..., description="证书图片或PDF文件"),
    denoise: bool = Query(True, description="去噪处理"),
    correct_skew: bool = Query(True, description="旋转校正"),
    remove_shadow: bool = Query(True, description="去阴影"),
    remove_stamp: bool = Query(True, description="去红章"),
    remove_watermark: bool = Query(False, description="去水印"),
    enhance: bool = Query(True, description="图像增强"),
    binarize: bool = Query(False, description="二值化"),
    enable_layout: bool = Query(True, description="启用版面分析"),
    enable_extract: bool = Query(True, description="启用LLM信息抽取"),
    enable_rules: bool = Query(True, description="启用规则引擎"),
    llm_provider: Optional[str] = Query(None, description="LLM提供商"),
    cloud_first: bool = Query(config.CLOUD_OCR_FIRST, description="Cloud-first：云端视觉为主，本地兜底"),
    cloud_only: bool = Query(config.CLOUD_OCR_ONLY, description="Cloud-only：跳过PaddleOCR，纯云端"),
):
    """
    上传证书图片/PDF，执行完整OCR识别流水线

    流程：上传 → 预处理 → 版面分析 → OCR → 规则引擎 → LLM抽取 → 返回
    """
    # 检查文件格式
    allowed_extensions = {".jpg", ".jpeg", ".png", ".bmp", ".tiff", ".tif", ".pdf", ".webp"}
    original_name = Path(file.filename or "upload")
    suffix = original_name.suffix.lower()

    if suffix not in allowed_extensions:
        raise HTTPException(
            status_code=400,
            detail=f"不支持的文件格式 '{suffix}'。支持的格式: {allowed_extensions}",
        )

    # 保存文件
    file_path = save_upload_file(file)

    try:
        # 构建预处理配置
        preprocess_cfg = PreprocessConfig(
            denoise=denoise,
            correct_skew=correct_skew,
            remove_shadow=remove_shadow,
            remove_stamp=remove_stamp,
            remove_watermark=remove_watermark,
            enhance=enhance,
            binarize=binarize,
        )

        # 构建流水线选项
        options = PipelineOptions(
            preprocess=preprocess_cfg,
            enable_layout=enable_layout,
            enable_extract=enable_extract,
            enable_rules=enable_rules,
            llm_provider=llm_provider,
            cloud_first=cloud_first,
            cloud_only=cloud_only,
        )

        # 执行流水线（用线程池包装，避免阻塞事件循环，支持并发请求）
        pipeline = get_pipeline()
        loop = asyncio.get_running_loop()
        result = await loop.run_in_executor(None, pipeline.run, str(file_path), options)

        return result

    except Exception as e:
        logger.exception(f"OCR 识别失败: {e}")
        return OcrResult(
            success=False,
            error_message=str(e),
        )
    finally:
        # 可选：清理临时文件
        # file_path.unlink(missing_ok=True)
        pass


@router.post("/match", response_model=MatchResult)
async def smart_match(request: MatchRequest):
    """
    智能文本比对 — 支持模糊匹配

    示例:
        - "张三" vs "张 三" → 匹配
        - "国家一等奖" vs "一等奖" → 匹配
    """
    pipeline = get_pipeline()
    matcher = pipeline.get_matcher()

    return matcher.match(
        text1=request.text1,
        text2=request.text2,
        threshold=request.threshold,
        method=request.method,
    )


@router.post("/match/batch")
async def batch_match(request: BatchMatchRequest):
    """
    批量比对 — 将文本与多个候选逐一比较
    返回按分数降序排列的结果
    """
    pipeline = get_pipeline()
    matcher = pipeline.get_matcher()
    results = matcher.batch_match(
        request.text, request.candidates, request.threshold, request.method
    )
    return {"results": results, "best": results[0] if results else None}


@router.post("/extract", response_model=CertificateInfo)
async def extract_info(request: ExtractRequest):
    """
    从文本中提取结构化证书信息（不经过 OCR）

    支持直接传入OCR后的文本，进行LLM信息抽取
    """
    pipeline = get_pipeline()
    extractor = pipeline.get_extractor()

    if extractor is None:
        raise HTTPException(
            status_code=503,
            detail="LLM 抽取器未配置。请设置 LLM_API_KEY 环境变量或调用 /api/ocr/llm/configure 接口",
        )

    if not extractor.available:
        raise HTTPException(
            status_code=503,
            detail="LLM 服务不可用，请检查 API Key 配置",
        )

    if request.provider:
        # 临时切换提供商
        extractor.configure(
            api_key=extractor.api_key or "",
            provider=request.provider,
        )

    try:
        if request.template_type == "certificate":
            result = extractor.extract_certificate_info(request.text)
        else:
            fields = request.custom_fields or ["值"]
            result = extractor.extract_generic(request.text, fields)
        return result
    except Exception as e:
        logger.exception(f"LLM 抽取失败: {e}")
        raise HTTPException(status_code=500, detail=f"LLM 抽取失败: {e}")


@router.get("/rules", response_model=RuleSet)
async def get_rules():
    """获取当前规则集"""
    pipeline = get_pipeline()
    engine = pipeline.get_rule_engine()
    rules_data = engine.get_rules()

    rules = []
    for category, mappings in rules_data.items():
        for canonical, aliases in mappings.items():
            rules.append(RuleItem(category=category, canonical=canonical, aliases=aliases))

    return RuleSet(rules=rules)


@router.post("/rules", response_model=RuleSet)
async def update_rules(rules_to_add: List[RuleItem]):
    """添加/更新规则"""
    pipeline = get_pipeline()
    engine = pipeline.get_rule_engine()

    for item in rules_to_add:
        engine.add_rule(item.category, item.canonical, item.aliases)

    # 返回更新后的规则集
    rules_data = engine.get_rules()
    all_rules = []
    for category, mappings in rules_data.items():
        for canonical, aliases in mappings.items():
            all_rules.append(RuleItem(category=category, canonical=canonical, aliases=aliases))

    return RuleSet(rules=all_rules)


@router.post("/rules/reset")
async def reset_rules():
    """重置规则集为默认值"""
    from ocr_engine.rule_engine import RuleEngine
    pipeline = get_pipeline()
    # 创建新的规则引擎替换旧的
    pipeline._rule_engine = RuleEngine()
    return {"message": "规则集已重置为默认值"}


@router.post("/llm/configure")
async def configure_llm(
    api_key: str,
    provider: str = "deepseek",
    base_url: Optional[str] = None,
    model: Optional[str] = None,
):
    """配置 LLM 连接参数"""
    pipeline = get_pipeline()
    pipeline.configure_llm(
        api_key=api_key,
        provider=provider,
        base_url=base_url,
        model=model,
    )
    return {
        "message": "LLM 配置成功",
        "provider": provider,
        "model": model or config.LLM_PROVIDER_CONFIGS.get(provider, {}).get("model", "unknown"),
        "available": pipeline.llm_available,
    }


@router.get("/llm/providers")
async def list_llm_providers():
    """列出支持的 LLM 提供商"""
    return {
        "providers": {
            name: {
                "base_url": info["base_url"],
                "default_model": info["model"],
                "description": info["description"],
            }
            for name, info in config.LLM_PROVIDER_CONFIGS.items()
        }
    }
