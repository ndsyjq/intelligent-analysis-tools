"""
OCR 主流水线 — 串联所有模块

完整流程:
    上传文件 (图片/PDF)
        ↓
    PDF? → PDF 转图片
        ↓
    图片预处理 (去噪/校正/增强/去印章...)
        ↓
    文档版面分析 (PP-Structure / 启发式)
        ↓
    OCR 文字识别 (PaddleOCR)
        ↓
    规则引擎后处理 (标准化)
        ↓
    [可选] LLM 信息抽取 (结构化 JSON)
        ↓
    返回完整结果
"""

import logging
import re
import time
from pathlib import Path
from typing import Dict, List, Optional, Tuple, Union

import numpy as np
from PIL import Image

import config

from .preprocessor import ImagePreprocessor
from .recognizer import PaddleOCRWrapper, get_ocr_instance
from .pdf_parser import PDFParser
from .layout_analyzer import LayoutAnalyzer
from .rule_engine import RuleEngine
from .smart_matcher import SmartMatcher
from .info_extractor import LLMExtractor
from .cloud_ocr import CloudOCRExtractor, CloudOCRVerifier
from .schemas import (
    OcrResult,
    CertificateInfo,
    TextBlock,
    LayoutRegion,
    MatchResult,
    PreprocessConfig,
    PipelineOptions,
)

logger = logging.getLogger("ocr.pipeline")


class OCRPipeline:
    """
    OCR 全流程编排器

    使用示例:
        pipeline = OCRPipeline()
        result = pipeline.run("certificate.jpg")
        print(result.raw_text)
        print(result.structured_info)
    """

    def __init__(
        self,
        use_gpu: bool = False,
        ocr_lang: str = "ch",
        enable_layout: bool = True,
        enable_llm: bool = True,
        llm_provider: str = "deepseek",
        llm_api_key: Optional[str] = None,
    ):
        """
        Args:
            use_gpu: 是否使用 GPU
            ocr_lang: OCR 语言 (ch/en/ch_en/...)
            enable_layout: 是否启用版面分析
            enable_llm: 是否启用 LLM 信息抽取
            llm_provider: LLM 提供商
            llm_api_key: LLM API Key
        """
        self.use_gpu = use_gpu
        self.ocr_lang = ocr_lang
        self.enable_layout = enable_layout
        self.enable_llm = enable_llm

        # 保存参数，懒加载各模块（cloud_only 模式下不初始化 PaddleOCR）
        self._use_gpu = use_gpu
        self._ocr_lang = ocr_lang
        self._enable_layout = enable_layout
        self._enable_llm = enable_llm
        self._llm_provider = llm_provider
        self._llm_api_key = llm_api_key

        self._preprocessor = None
        self._ocr = None
        self._pdf_parser = None
        self._layout_analyzer = None
        self._rule_engine = RuleEngine()
        # 加载 YAML 规则文件（如果存在），与默认规则合并
        rules_file = config.BASE_DIR / "ocr_rules.yaml"
        if rules_file.exists():
            try:
                self._rule_engine.load_rules(rules_file)
            except Exception:
                pass  # fall back to DEFAULT_RULES
        self._matcher = SmartMatcher()
        self._extractor: Optional[LLMExtractor] = None
        self._cloud_extractor: Optional[CloudOCRExtractor] = None

        if enable_llm:
            self._extractor = LLMExtractor(
                provider=llm_provider,
                api_key=llm_api_key,
            )

        # Cloud OCR extractor (if configured)
        if config.CLOUD_OCR_ENABLED:
            self._cloud_extractor = CloudOCRExtractor(
                provider=config.CLOUD_OCR_PROVIDER,
                api_key=config.CLOUD_OCR_API_KEY or None,
            )

    # ── 懒加载 ─────────────────────────────────

    def _get_preprocessor(self):
        if self._preprocessor is None:
            self._preprocessor = ImagePreprocessor()
        return self._preprocessor

    def _get_ocr(self):
        if self._ocr is None:
            self._ocr = get_ocr_instance(
                use_gpu=self._use_gpu,
                lang=self._ocr_lang,
                ocr_version=config.OCR_VERSION,
                det_db_thresh=config.OCR_DET_DB_THRESH,
                det_db_box_thresh=config.OCR_DET_DB_BOX_THRESH,
                rec_score_thresh=config.OCR_REC_SCORE_THRESH,
                rec_batch_num=config.OCR_REC_BATCH_NUM,
            )
        return self._ocr

    def _get_pdf_parser(self):
        if self._pdf_parser is None:
            self._pdf_parser = PDFParser()
        return self._pdf_parser

    def _get_layout_analyzer(self):
        if self._layout_analyzer is None:
            self._layout_analyzer = LayoutAnalyzer(use_gpu=self._use_gpu)
        return self._layout_analyzer

    # ── 主入口 ────────────────────────────────

    def run(
        self,
        file_path: Union[str, Path],
        options: Optional[PipelineOptions] = None,
    ) -> OcrResult:
        """
        执行完整 OCR 流水线

        Args:
            file_path: 图片或 PDF 文件路径
            options: 流水线选项（预处理配置、是否启用各模块等）

        Returns:
            包含原始文字、文本块、版面区域、结构化信息的完整结果
        """
        t_start = time.time()
        options = options or PipelineOptions()
        file_path = Path(file_path)

        if not file_path.exists():
            return OcrResult(
                success=False,
                error_message=f"文件不存在: {file_path}",
                processing_time=time.time() - t_start,
            )

        try:
            # Cloud-only: 仅云端视觉模型，不可用时直接报错（不回退到 PaddleOCR）
            if options.cloud_only:
                if not self._cloud_extractor or not self._cloud_extractor.available:
                    return OcrResult(
                        success=False,
                        error_message=(
                            "cloud_only 模式已启用，但云端视觉模型未配置。"
                            "请设置 CLOUD_OCR_API_KEY 环境变量，"
                            "或在 Java 端 application.yml 中配置 llm.api-key"
                        ),
                        processing_time=round(time.time() - t_start, 2),
                    )
                return self._run_cloud_first(file_path, options, t_start)

            # Cloud-first: 云端优先，本地 PaddleOCR 兜底
            if options.cloud_first and self._cloud_extractor and self._cloud_extractor.available:
                return self._run_cloud_first(file_path, options, t_start)

            # 1. 确定文件类型 → 获取图片列表
            images = self._load_images(file_path, options.page_range)

            all_results = []
            for page_idx, (image, is_from_pdf) in enumerate(images):
                page_result = self._process_single_image(
                    image=image,
                    page_idx=page_idx,
                    total_pages=len(images),
                    options=options,
                )
                all_results.append(page_result)

            # 合并多页结果
            result = self._merge_results(all_results, file_path=str(file_path))
            result.processing_time = round(time.time() - t_start, 2)
            result.page_count = len(images)

            logger.info(
                f"OCR 流水线完成: {len(images)} 页, "
                f"{len(result.text_blocks)} 个文本块, "
                f"耗时 {result.processing_time:.1f}s"
            )
            return result

        except Exception as e:
            logger.exception(f"OCR 流水线失败: {e}")
            return OcrResult(
                success=False,
                error_message=str(e),
                processing_time=round(time.time() - t_start, 2),
            )

    # ── 单张图片处理 ───────────────────────────

    def _process_single_image(
        self,
        image: np.ndarray,
        page_idx: int,
        total_pages: int,
        options: PipelineOptions,
    ) -> dict:
        """处理单张图片的内部方法"""
        h, w = image.shape[:2]

        # 2. 图片预处理
        if options.preprocess:
            preprocess_cfg = options.preprocess
            processed = self._get_preprocessor().preprocess(image)
        else:
            processed = image

        # 3. 版面分析
        layout_regions = []
        if options.enable_layout and self.enable_layout:
            try:
                layout_regions = self._get_layout_analyzer().analyze(processed)
            except Exception as e:
                logger.warning(f"版面分析失败，跳过: {e}")

        # 4. OCR 识别
        text_blocks = self._get_ocr().recognize(processed)

        # 5. 规则引擎后处理
        if options.enable_rules:
            text_blocks = self._apply_rules_to_blocks(text_blocks)

        # 6. 关联文本块到版面区域
        if layout_regions and text_blocks:
            text_blocks = self._assign_blocks_to_regions(text_blocks, layout_regions)

        raw_text = "\n".join(b.text for b in text_blocks)

        return {
            "text_blocks": text_blocks,
            "layout_regions": layout_regions,
            "raw_text": raw_text,
            "image_size": [w, h],
        }

    # ── Cloud-first 路径 ─────────────────────────

    def _run_cloud_first(self, file_path: Path, options: PipelineOptions, t_start: float) -> OcrResult:
        """Cloud-first/cloud-only OCR path: Kimi vision as primary extractor."""
        cloud_info = None
        cloud_error = None

        # 1. Call cloud OCR (primary) — PDF 先转图片再送视觉模型
        cloud_input = None
        try:
            cloud_input = self._resolve_cloud_image_path(file_path)
            cloud_info = self._cloud_extractor.extract_certificate(str(cloud_input))
            logger.info(f"Cloud OCR primary extraction successful")
        except Exception as e:
            cloud_error = str(e)
            logger.warning(f"Cloud OCR primary extraction failed: {e}")
        finally:
            if cloud_input is not None and cloud_input != file_path and cloud_input.exists():
                try:
                    cloud_input.unlink()
                except OSError:
                    pass

        # 2. Normalize award level (strip 全国/国家 prefix)
        if cloud_info and cloud_info.award_level:
            corrected = re.sub(r'^(全国|国家)', '', cloud_info.award_level)
            normalized = self._rule_engine.normalize_value(corrected, "奖励等级")
            cloud_info.award_level = normalized if normalized != corrected else corrected

        # 3. If cloud_only, return immediately
        if options.cloud_only:
            if cloud_info:
                cloud_info.extra["source"] = "cloud_only"
                return OcrResult(
                    success=True,
                    raw_text=self._structured_to_raw_text(cloud_info),
                    structured_info=cloud_info,
                    processing_time=round(time.time() - t_start, 2),
                )
            else:
                return OcrResult(
                    success=False,
                    error_message=f"Cloud OCR failed and cloud_only mode is enabled: {cloud_error}",
                    processing_time=round(time.time() - t_start, 2),
                )

        # 3. cloud_first mode: run local pipeline for gap-filling
        structured_info = cloud_info
        try:
            # Check if local is needed (cloud missed fields)
            needs_local = (
                cloud_info is None or
                not cloud_info.student_name or
                not cloud_info.award_level
            )
            if needs_local:
                logger.info("Cloud missed fields, running local pipeline for gap-filling")
                local_result = self._run_local_pipeline(file_path, options)
                structured_info = self._merge_cloud_primary(cloud_info, local_result)
        except Exception as e:
            logger.warning(f"Local pipeline fallback failed: {e}")

        if structured_info:
            structured_info.extra["source"] = "cloud_first"

        return OcrResult(
            success=structured_info is not None,
            raw_text=self._structured_to_raw_text(structured_info) if structured_info else "",
            structured_info=structured_info,
            processing_time=round(time.time() - t_start, 2),
            error_message=None if structured_info else (cloud_error or "云端与本地 OCR 均未提取到有效信息"),
        )

    @staticmethod
    def _structured_to_raw_text(info: Optional[CertificateInfo]) -> str:
        if info is None:
            return ""
        parts = [
            info.competition_name,
            info.competition_level,
            info.student_name,
            info.award_work,
            info.award_level,
            info.competition_group,
            info.team_name,
            "、".join(info.teachers) if info.teachers else None,
            info.award_date,
            info.competition_year,
        ]
        return "\n".join(p for p in parts if p)

    def _resolve_cloud_image_path(self, file_path: Path) -> Path:
        """PDF 等非图片格式转为 JPEG，供云端视觉模型识别。"""
        suffix = file_path.suffix.lower()
        if suffix != ".pdf":
            return file_path

        images = self._load_images(file_path)
        if not images:
            raise ValueError(f"PDF 无有效页面: {file_path}")

        img_bgr, _ = images[0]
        img_rgb = img_bgr[:, :, ::-1]
        temp_path = config.UPLOAD_DIR / f"cloud_{file_path.stem}_{int(time.time())}.jpg"
        Image.fromarray(img_rgb).save(temp_path, "JPEG", quality=90)
        logger.info(f"PDF 已转为图片供云端识别: {temp_path.name}")
        return temp_path

    def _run_local_pipeline(self, file_path: Path, options: PipelineOptions) -> OcrResult:
        """Run existing sequential pipeline (without cloud verify, for gap-filling)."""
        images = self._load_images(file_path, options.page_range)
        all_results = []
        for page_idx, (image, is_from_pdf) in enumerate(images):
            page_result = self._process_single_image(
                image=image, page_idx=page_idx,
                total_pages=len(images), options=options,
            )
            all_results.append(page_result)
        return self._merge_results(all_results, file_path=None)  # skip cloud verify

    @staticmethod
    def _merge_cloud_primary(cloud_info, local_result) -> Optional[CertificateInfo]:
        """Merge policy: cloud authoritative, local fills gaps."""
        if cloud_info is None and (local_result is None or local_result.structured_info is None):
            return None
        if cloud_info is None:
            return local_result.structured_info

        merged = cloud_info
        if local_result and local_result.structured_info:
            li = local_result.structured_info
            if not merged.competition_year and li.competition_year:
                merged.competition_year = li.competition_year
            if not merged.competition_name and li.competition_name:
                merged.competition_name = li.competition_name
            if not merged.competition_level and li.competition_level:
                merged.competition_level = li.competition_level
            if not merged.student_name and li.student_name:
                merged.student_name = li.student_name
            if not merged.award_work and li.award_work:
                merged.award_work = li.award_work
            if not merged.teachers and li.teachers:
                merged.teachers = li.teachers
            if not merged.competition_group and li.competition_group:
                merged.competition_group = li.competition_group
            if not merged.team_name and li.team_name:
                merged.team_name = li.team_name
            if not merged.award_date and li.award_date:
                merged.award_date = li.award_date
        # 获奖作品识别不出时，回退为竞赛名称
        if not merged.award_work and merged.competition_name:
            merged.award_work = merged.competition_name
        # 年度为空时，从获奖时间提取年份
        if not merged.competition_year and merged.award_date:
            import re
            m = re.search(r'(\d{4})', str(merged.award_date))
            if m:
                merged.competition_year = m.group(1) + "年度"
        return merged

    # ── OCR 后处理 ────────────────────────────────

    def _normalize_award_text(self, text: str) -> str:
        """
        OCR 后处理：修复断裂的奖项等级文本，帮助 LLM 正确提取。

        处理场景：
        1. 孤立的奖项前缀字（金/银/铜/一/二/三/特/优）紧跟在"荣获"/"获得"后
           例："荣获：\\n金\\n" → "荣获：金奖\\n"
        2. "组X"与"等奖"分行 → 在文本末尾附加提示
        """
        # 场景1: 孤立的奖项单字（金/银/铜/一/二/三/特/优/初/决）
        # 匹配: "荣获" / "获得" / "授予" 后跟换行 + 单个奖项字 + 换行
        award_chars = r'[金銀银铜一二三特优優秀初决]'
        # Use re.sub to find "荣获：?\\nX\\n" patterns and merge
        text = re.sub(
            rf'(荣获[：:]?\s*)\n({award_chars})\s*\n',
            lambda m: f'{m.group(1).rstrip()}{m.group(2)}奖\n',
            text,
        )
        # Also handle case where the award char is at the very beginning of a line followed by non-award text
        # e.g. "荣获：\n金\n特颁此证" → the above regex handles this

        # 场景2: "组X" 与 "等奖" 分行，中间间隔若干行
        # 在文本末尾附加明确的合并提示
        group_match = re.search(r'[组大赛]([一二三])\b', text)
        dengjiang_match = re.search(r'(等奖)', text)
        if group_match and dengjiang_match:
            level_char = group_match.group(1)
            # Only add hint if they're on different lines and not already merged
            level_map = {"一": "一", "二": "二", "三": "三"}
            # Check if the full award is already in the text
            expected = f"{level_char}等奖"
            if expected not in text:
                text += '\n[系统提示：上文检测到等级字符"' + level_char + '"和"等奖"，合并为"' + expected + '"]'

        # 场景3: 孤立的奖项字不在"荣获"后，而是独立成行（如 BETT 证书的 "金"）
        # 已经在场景1处理了一部分，这里处理更一般的情况
        # 查找只剩下 award_chars 中单个字的行，且上下文有奖项相关词汇
        lines = text.split('\n')
        for i, line in enumerate(lines):
            stripped = line.strip()
            if len(stripped) == 1 and re.match(rf'^{award_chars}$', stripped):
                # Check nearby context (2 lines before/after) for award-related words
                context_start = max(0, i - 2)
                context_end = min(len(lines), i + 3)
                context = '\n'.join(lines[context_start:context_end])
                if re.search(r'荣获|获得|授予|表现突出|成绩|荣获奖项', context):
                    if stripped in ('金', '银', '铜'):
                        lines[i] = f'{stripped}奖'
                    elif stripped in ('一', '二', '三', '特', '优', '初', '决'):
                        # Could be X等奖, but we're not sure; add hint
                        if '等奖' not in context:
                            lines[i] = f'{stripped}等奖'

        return '\n'.join(lines)

    def _merge_results(self, page_results: List[dict], file_path: Optional[str] = None) -> OcrResult:
        """合并多页结果"""
        all_blocks = []
        all_regions = []
        raw_texts = []

        for pr in page_results:
            all_blocks.extend(pr["text_blocks"])
            all_regions.extend(pr["layout_regions"])
            raw_texts.append(pr["raw_text"])

        combined_text = "\n--- 第 {} 页 ---\n".join(raw_texts)

        # LLM 信息抽取
        structured_info = None
        if self.enable_llm and self._extractor and self._extractor.available:
            try:
                # 使用合并后的文本进行抽取（先做 OCR 后处理修复断裂奖项文本）
                text_for_extract = "\n".join(b.text for b in all_blocks)
                text_for_extract = self._normalize_award_text(text_for_extract)
                structured_info = self._extractor.extract_certificate_info(text_for_extract)

                # 对抽取结果应用规则引擎标准化
                if structured_info:
                    info_dict = structured_info.model_dump(by_alias=True)
                    normalized = self._rule_engine.normalize_dict(info_dict)
                    structured_info = CertificateInfo(**{
                        k if k != "extra" else "extra": v
                        for k, v in normalized.items()
                    })
            except Exception as e:
                logger.warning(f"LLM 信息抽取失败: {e}")

        # Cloud OCR 验证（与本地结果对比，不一致或为空时采用云端结果）
        if structured_info and self._cloud_extractor and self._cloud_extractor.available and file_path:
            try:
                verifier = CloudOCRVerifier(
                    provider=config.CLOUD_OCR_PROVIDER,
                    api_key=self._cloud_extractor.api_key,
                )
                local_award = structured_info.award_level
                cloud_result = verifier.verify(file_path, local_award)
                cloud_award = cloud_result.get("cloud_award_level")
                structured_info.extra["cloud_ocr_verify"] = cloud_result

                # 奖项等级：不一致或本地为空 → 用云端
                if cloud_award:
                    if not cloud_result.get("match"):
                        logger.warning(
                            f"Award mismatch: local='{local_award}' vs cloud='{cloud_award}', using cloud"
                        )
                        corrected = re.sub(r'^(全国|国家)', '', cloud_award)
                        normalized = self._rule_engine.normalize_value(corrected, "奖励等级")
                        structured_info.award_level = normalized if normalized != corrected else corrected

                # 姓名：本地为空 → 用云端补全
                if not structured_info.student_name and cloud_result.get("cloud_student_name"):
                    structured_info.student_name = cloud_result["cloud_student_name"]

                # 竞赛名称：本地为空 → 用云端补全
                if not structured_info.competition_name and cloud_result.get("cloud_competition"):
                    structured_info.competition_name = cloud_result["cloud_competition"]

                # 获奖时间：本地为空 → 用云端补全
                if not structured_info.award_date and cloud_result.get("cloud_date"):
                    structured_info.award_date = cloud_result["cloud_date"]

            except Exception as e:
                logger.warning(f"Cloud OCR 验证失败: {e}")

        return OcrResult(
            success=True,
            raw_text=combined_text,
            text_blocks=all_blocks,
            layout_regions=all_regions,
            structured_info=structured_info,
            image_size=page_results[0]["image_size"] if page_results else None,
        )

    # ── 文件加载 ──────────────────────────────

    def _load_images(
        self,
        file_path: Path,
        page_range: Optional[List[int]] = None,
    ) -> List[Tuple[np.ndarray, bool]]:
        """
        加载文件为图片列表
        Returns: [(image_array, is_from_pdf), ...]
        """
        suffix = file_path.suffix.lower()

        if suffix == ".pdf":
            pr = tuple(page_range) if page_range and len(page_range) == 2 else None
            pil_images = self._get_pdf_parser().parse(file_path, page_range=pr)
            images = []
            for pil_img in pil_images:
                img = np.array(pil_img.convert("RGB"))
                img = img[:, :, ::-1].copy()  # RGB → BGR for OpenCV
                images.append((img, True))
            return images

        elif suffix in (".jpg", ".jpeg", ".png", ".bmp", ".tiff", ".tif", ".webp"):
            pil_img = Image.open(file_path)
            # 统一转为 RGB
            if pil_img.mode in ("RGBA", "LA", "P"):
                pil_img = pil_img.convert("RGB")
            img = np.array(pil_img)
            if len(img.shape) == 3 and img.shape[2] == 3:
                img = img[:, :, ::-1].copy()  # RGB → BGR
            return [(img, False)]

        else:
            raise ValueError(f"不支持的文件格式: {suffix}")

    # ── 后处理 ────────────────────────────────

    def _apply_rules_to_blocks(self, blocks: List[TextBlock]) -> List[TextBlock]:
        """对文本块应用规则引擎"""
        for block in blocks:
            block.text = self._rule_engine.apply(block.text)
        return blocks

    def _assign_blocks_to_regions(
        self,
        blocks: List[TextBlock],
        regions: List[LayoutRegion],
    ) -> List[TextBlock]:
        """将文本块分配到对应的版面区域"""
        for block in blocks:
            bx1, by1, bx2, by2 = block.bbox
            block_cx = (bx1 + bx2) / 2
            block_cy = (by1 + by2) / 2

            best_region = None
            best_iou = 0.0

            for region in regions:
                rx1, ry1, rx2, ry2 = region.bbox
                # 检查中心点是否在区域内
                if rx1 <= block_cx <= rx2 and ry1 <= block_cy <= ry2:
                    # 计算交并比
                    inter_x1 = max(bx1, rx1)
                    inter_y1 = max(by1, ry1)
                    inter_x2 = min(bx2, rx2)
                    inter_y2 = min(by2, ry2)
                    if inter_x2 > inter_x1 and inter_y2 > inter_y1:
                        inter_area = (inter_x2 - inter_x1) * (inter_y2 - inter_y1)
                        block_area = (bx2 - bx1) * (by2 - by1)
                        iou = inter_area / block_area if block_area > 0 else 0
                        if iou > best_iou:
                            best_iou = iou
                            best_region = region.type

            if best_region:
                block.region_type = best_region

        return blocks

    # ── 便捷方法 ──────────────────────────────

    def recognize_only(self, file_path: Union[str, Path]) -> List[TextBlock]:
        """仅 OCR 识别，跳过预处理和分析"""
        images = self._load_images(Path(file_path))
        all_blocks = []
        for img, _ in images:
            blocks = self._get_ocr().recognize(img)
            all_blocks.extend(blocks)
        return all_blocks

    def extract_text(self, file_path: Union[str, Path]) -> str:
        """快速提取文字"""
        blocks = self.recognize_only(file_path)
        return "\n".join(b.text for b in blocks)

    def extract_certificate_info(
        self,
        file_path: Union[str, Path],
    ) -> Optional[CertificateInfo]:
        """端到端：文件 → 结构化证书信息"""
        result = self.run(file_path)
        return result.structured_info

    # ── 规则引擎操作 ──────────────────────────

    def get_rule_engine(self) -> RuleEngine:
        """获取规则引擎实例"""
        return self._rule_engine

    def get_matcher(self) -> SmartMatcher:
        """获取比对器实例"""
        return self._matcher

    def configure_llm(
        self,
        api_key: str,
        provider: str = "deepseek",
        base_url: Optional[str] = None,
        model: Optional[str] = None,
    ):
        """配置 LLM 连接"""
        if self._extractor:
            self._extractor.configure(api_key, provider, base_url, model)
        else:
            self._extractor = LLMExtractor(provider, api_key, base_url, model)
        self.enable_llm = True

    def get_extractor(self) -> Optional[LLMExtractor]:
        """获取 LLM 抽取器"""
        return self._extractor

    @property
    def ocr_available(self) -> bool:
        return True  # Cloud OCR or local PaddleOCR

    @property
    def llm_available(self) -> bool:
        return self._extractor is not None and self._extractor.available
