"""
OCR 识别模块 — 基于 PaddleOCR

核心能力:
    - 文字检测 + 识别 (PP-OCRv5)
    - 支持中英文混合识别
    - 返回文本、位置、置信度
    - GPU/CPU 自动检测
    - 懒加载模型（首次调用时初始化）
"""

import logging
import time
from typing import List, Optional, Tuple

import numpy as np

from .schemas import TextBlock

logger = logging.getLogger("ocr.recognizer")

# 全局单例
_ocr_instance: Optional["PaddleOCRWrapper"] = None


def get_ocr_instance(**kwargs) -> "PaddleOCRWrapper":
    """获取全局 OCR 单例"""
    global _ocr_instance
    if _ocr_instance is None:
        _ocr_instance = PaddleOCRWrapper(**kwargs)
    return _ocr_instance


class PaddleOCRWrapper:
    """
    PaddleOCR 封装
    懒加载 + 单例模式，避免重复加载大模型
    """

    def __init__(
        self,
        use_gpu: bool = False,
        lang: str = "ch",
        ocr_version: str = "PP-OCRv5",
        det_model_dir: Optional[str] = None,
        rec_model_dir: Optional[str] = None,
        cls_model_dir: Optional[str] = None,
        use_angle_cls: bool = True,
        det_limit_side_len: int = 2048,
        det_db_thresh: float = 0.3,
        det_db_box_thresh: float = 0.5,
        rec_score_thresh: float = 0.3,
        rec_batch_num: int = 1,
    ):
        self._use_gpu = use_gpu
        self._lang = lang
        self._ocr_version = ocr_version
        self._det_model_dir = det_model_dir
        self._rec_model_dir = rec_model_dir
        self._cls_model_dir = cls_model_dir
        self._use_angle_cls = use_angle_cls
        self._det_limit_side_len = det_limit_side_len
        self._det_db_thresh = det_db_thresh
        self._det_db_box_thresh = det_db_box_thresh
        self._rec_score_thresh = rec_score_thresh
        self._rec_batch_num = rec_batch_num
        self._engine = None
        self._available = None  # None = 未检查
        self._load_time = 0.0

    @property
    def available(self) -> bool:
        """检查 PaddleOCR 是否可用"""
        if self._available is None:
            try:
                import paddleocr  # noqa: F401
                self._available = True
            except ImportError:
                logger.warning(
                    "PaddleOCR 未安装。请运行: pip install paddleocr paddlepaddle"
                )
                self._available = False
        return self._available

    @property
    def engine(self):
        """获取 PaddleOCR 引擎实例（懒加载）"""
        if self._engine is None and self.available:
            try:
                from paddleocr import PaddleOCR
                t0 = time.time()

                # 检测 PaddleOCR 主版本号
                import paddleocr as _pocr
                _ver = getattr(_pocr, "__version__", "2.0.0")
                _major = int(_ver.split(".")[0]) if _ver else 2

                if _major >= 3:
                    # ── PaddleOCR 3.x 参数（use_gpu 已移除，多个参数改名） ──
                    init_kwargs = {
                        "lang": self._lang,
                        "ocr_version": self._ocr_version,
                        "use_textline_orientation": self._use_angle_cls,
                        "text_det_limit_side_len": self._det_limit_side_len,
                        "text_det_thresh": self._det_db_thresh,
                        "text_det_box_thresh": self._det_db_box_thresh,
                        "text_rec_score_thresh": self._rec_score_thresh,
                        "text_recognition_batch_size": self._rec_batch_num,
                        "enable_mkldnn": False,  # 修复 PaddlePaddle 3.3.x ONEDNN bug
                    }
                    if self._det_model_dir:
                        init_kwargs["text_detection_model_dir"] = self._det_model_dir
                    if self._rec_model_dir:
                        init_kwargs["text_recognition_model_dir"] = self._rec_model_dir
                    if self._cls_model_dir:
                        init_kwargs["textline_orientation_model_dir"] = self._cls_model_dir
                else:
                    # ── PaddleOCR 2.x 参数 ──
                    init_kwargs = {
                        "use_gpu": self._use_gpu,
                        "lang": self._lang,
                        "use_angle_cls": self._use_angle_cls,
                        "det_limit_side_len": self._det_limit_side_len,
                        "det_db_thresh": self._det_db_thresh,
                        "det_db_box_thresh": self._det_db_box_thresh,
                        "rec_batch_num": self._rec_batch_num,
                    }
                    if self._det_model_dir:
                        init_kwargs["det_model_dir"] = self._det_model_dir
                    if self._rec_model_dir:
                        init_kwargs["rec_model_dir"] = self._rec_model_dir
                    if self._cls_model_dir:
                        init_kwargs["cls_model_dir"] = self._cls_model_dir

                self._engine = PaddleOCR(**init_kwargs)

                self._load_time = time.time() - t0
                logger.info(
                    f"PaddleOCR 模型加载完成 (耗时 {self._load_time:.1f}s, "
                    f"版本={_ver}, GPU={self._use_gpu}, 语言={self._lang})"
                )
            except Exception as e:
                logger.error(f"PaddleOCR 初始化失败: {e}")
                self._available = False
                raise RuntimeError(f"PaddleOCR 初始化失败: {e}") from e
        return self._engine

    # ── 识别入口 ──────────────────────────────

    def recognize(
        self,
        image: np.ndarray,
        cls: bool = True,
    ) -> List[TextBlock]:
        """
        识别图像中的文字
        Args:
            image: BGR numpy 数组或路径
            cls: 是否使用文字方向分类
        Returns:
            TextBlock 列表，包含文本、边界框、置信度
        """
        if not self.available:
            raise RuntimeError("PaddleOCR 不可用，请先安装: pip install paddleocr paddlepaddle")

        engine = self.engine
        if engine is None:
            raise RuntimeError("PaddleOCR 引擎未成功初始化")

        try:
            # PaddleOCR 3.x 的 ocr() 不再接受 cls 参数
            # 方向分类已在构造函数中通过 use_textline_orientation 配置
            import paddleocr as _pocr
            _ver = getattr(_pocr, "__version__", "2.0.0")
            if int(_ver.split(".")[0]) >= 3:
                results = engine.ocr(image)
            else:
                results = engine.ocr(image, cls=cls)
        except Exception as e:
            logger.error(f"OCR 识别失败: {e}")
            raise

        blocks = []
        if results and len(results) > 0:
            page_result = results[0]

            if page_result is None:
                pass
            elif isinstance(page_result, dict) or (
                hasattr(type(page_result), "__getitem__")
                and "rec_texts" in page_result
            ):
                # ── PaddleOCR 3.x 新格式: OCRResult 对象（dict-like） ──
                rec_texts = page_result["rec_texts"] or []
                rec_scores = page_result.get("rec_scores", []) or []
                rec_polys = page_result.get("rec_polys", []) or []

                for i in range(len(rec_texts)):
                    text = rec_texts[i] if i < len(rec_texts) else ""
                    confidence = rec_scores[i] if i < len(rec_scores) else 0.0
                    poly = rec_polys[i] if i < len(rec_polys) else None

                    if poly is not None and len(poly) > 0:
                        pts = np.array(poly)
                        x1, y1 = pts.min(axis=0)
                        x2, y2 = pts.max(axis=0)
                        bbox = [float(x1), float(y1), float(x2), float(y2)]
                    else:
                        bbox = [0, 0, 0, 0]

                    blocks.append(TextBlock(
                        text=str(text),
                        bbox=bbox,
                        confidence=float(confidence),
                    ))
            elif isinstance(page_result, list):
                # ── PaddleOCR 2.x 旧格式: list of [points, (text, score)] ──
                for item in page_result:
                    if item is None:
                        continue
                    try:
                        bbox_points, text_info = item
                        text, confidence = text_info
                        bbox_arr = np.array(bbox_points)
                        x1, y1 = bbox_arr.min(axis=0)
                        x2, y2 = bbox_arr.max(axis=0)
                        blocks.append(TextBlock(
                            text=text,
                            bbox=[float(x1), float(y1), float(x2), float(y2)],
                            confidence=float(confidence),
                        ))
                    except (ValueError, TypeError) as e:
                        logger.warning(f"解析 OCR 结果项失败: {e}, item={item}")

        # 按阅读顺序排序: 从上到下，从左到右
        blocks.sort(key=lambda b: (b.bbox[1], b.bbox[0]))
        return blocks

    def recognize_text_only(self, image: np.ndarray) -> str:
        """仅返回拼接后的文本（不包含位置信息）"""
        blocks = self.recognize(image)
        return "\n".join(b.text for b in blocks)

    # ── 状态查询 ──────────────────────────────

    @property
    def model_loaded(self) -> bool:
        return self._engine is not None

    @property
    def load_time(self) -> float:
        return self._load_time

    def unload(self):
        """释放模型内存"""
        self._engine = None
        self._available = None
        logger.info("PaddleOCR 模型已释放")


# ── 模块级便捷函数 ──────────────────────────────

def recognize_image(
    image: np.ndarray,
    use_gpu: bool = False,
    lang: str = "ch",
) -> List[TextBlock]:
    """便捷函数: 识别单张图片"""
    ocr = get_ocr_instance(use_gpu=use_gpu, lang=lang)
    return ocr.recognize(image)
