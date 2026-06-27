"""
文档版面分析模块 — 检测文档中不同区域

能力:
    - PP-Structure 版面分析
    - 区域分类: 标题/正文/表格/图片/印章/页眉/页脚
    - 文字块分组到对应的版面区域
    - 支持回退到启发式规则（无需深度学习模型）
"""

import logging
from typing import List, Optional

import numpy as np

from .schemas import LayoutRegion, TextBlock

logger = logging.getLogger("ocr.layout_analyzer")


class LayoutAnalyzer:
    """
    文档版面分析器
    使用 PP-Structure 检测文档结构
    """

    def __init__(self, model_name: str = "PP-StructureV2", use_gpu: bool = False):
        """
        Args:
            model_name: 模型名称 "PP-StructureV2" 或 "PP-Structure"
            use_gpu: 是否使用 GPU
        """
        self.model_name = model_name
        self.use_gpu = use_gpu
        self._engine = None
        self._available = None

    @property
    def available(self) -> bool:
        """检查 PP-Structure 是否可用"""
        if self._available is None:
            try:
                from paddleocr import PPStructure  # noqa: F401
                self._available = True
            except ImportError:
                logger.warning("PP-Structure 不可用（需要 paddleocr>=2.7），将使用启发式规则")
                self._available = False
        return self._available

    @property
    def engine(self):
        """懒加载 PP-Structure 引擎"""
        if self._engine is None and self.available:
            try:
                from paddleocr import PPStructure
                self._engine = PPStructure(
                    table=False,  # 证书通常没有表格
                    layout=True,
                    show_log=False,
                    use_gpu=self.use_gpu,
                )
                logger.info(f"PP-Structure ({self.model_name}) 加载完成")
            except Exception as e:
                logger.error(f"PP-Structure 加载失败: {e}")
                self._available = False
        return self._engine

    # ── 主入口 ────────────────────────────────

    def analyze(
        self,
        image: np.ndarray,
        text_blocks: Optional[List[TextBlock]] = None,
    ) -> List[LayoutRegion]:
        """
        分析文档版面
        Args:
            image: BGR numpy 数组
            text_blocks: 已有的 OCR 文本块（可选，用于关联）
        Returns:
            LayoutRegion 列表
        """
        if self.available:
            return self._analyze_with_ppstructure(image, text_blocks)
        else:
            return self._analyze_heuristic(image, text_blocks)

    # ── PP-Structure 分析 ─────────────────────

    def _analyze_with_ppstructure(
        self,
        image: np.ndarray,
        text_blocks: Optional[List[TextBlock]] = None,
    ) -> List[LayoutRegion]:
        """使用 PP-Structure 进行版面分析"""
        engine = self.engine
        if engine is None:
            return self._analyze_heuristic(image, text_blocks)

        try:
            # PP-Structure 返回每个区域的结果
            from PIL import Image
            if isinstance(image, np.ndarray):
                from .preprocessor import ImagePreprocessor
                pil_image = ImagePreprocessor.cv2_to_pil(image)
            else:
                pil_image = image

            results = engine(pil_image)
        except Exception as e:
            logger.error(f"PP-Structure 分析失败: {e}，回退到启发式规则")
            return self._analyze_heuristic(image, text_blocks)

        regions = []
        for item in results:
            try:
                region_type = item.get("type", "text")
                bbox = item.get("bbox", [0, 0, 0, 0])

                # 提取该区域内的文字
                region_text_blocks = []
                if "res" in item:
                    for res_item in item["res"]:
                        tb = TextBlock(
                            text=res_item.get("text", ""),
                            bbox=res_item.get("text_region", res_item.get("bbox", bbox)),
                            confidence=res_item.get("confidence", 1.0),
                            region_type=region_type,
                        )
                        region_text_blocks.append(tb)

                regions.append(LayoutRegion(
                    type=region_type,
                    bbox=bbox if isinstance(bbox, list) else list(bbox),
                    text_blocks=region_text_blocks,
                    confidence=item.get("confidence", 1.0),
                ))
            except Exception as e:
                logger.warning(f"解析 PP-Structure 结果项失败: {e}")

        return regions

    # ── 启发式版面分析（无需深度学习）─────────

    def _analyze_heuristic(
        self,
        image: np.ndarray,
        text_blocks: Optional[List[TextBlock]] = None,
    ) -> List[LayoutRegion]:
        """
        基于启发式规则的版面分析
        通过文字位置、大小等特征判断区域类型
        """
        regions = []

        h, w = image.shape[:2]
        # 默认: 整个图片作为一个 "text" 区域
        regions.append(LayoutRegion(
            type="text",
            bbox=[0, 0, float(w), float(h)],
            text_blocks=text_blocks or [],
            confidence=0.8,
        ))

        if text_blocks:
            regions = self._classify_regions_heuristic(regions, text_blocks, h, w)

        return regions

    def _classify_regions_heuristic(
        self,
        regions: List[LayoutRegion],
        text_blocks: List[TextBlock],
        h: int,
        w: int,
    ) -> List[LayoutRegion]:
        """基于位置和大小对文字块进行分类"""
        if not text_blocks:
            return regions

        # 计算文字块的平均高度和宽度
        heights = [b.bbox[3] - b.bbox[1] for b in text_blocks]
        widths = [b.bbox[2] - b.bbox[0] for b in text_blocks]
        avg_height = np.mean(heights) if heights else 20
        avg_width = np.mean(widths) if widths else 100

        classified = []
        for block in text_blocks:
            bx1, by1, bx2, by2 = block.bbox
            block_h = by2 - by1
            block_w = bx2 - bx1
            center_x = (bx1 + bx2) / 2

            if by2 < h * 0.08:
                # 顶部 8% → 页眉
                classified.append(self._set_region(block, "header"))
            elif by1 > h * 0.92:
                # 底部 8% → 页脚
                classified.append(self._set_region(block, "footer"))
            elif block_h > avg_height * 1.8:
                # 字体显著较大 → 标题
                classified.append(self._set_region(block, "title"))
            elif block_w < avg_width * 0.3 and center_x > w * 0.7:
                # 窄且在右侧 → 可能是印章旁边的文字
                classified.append(self._set_region(block, "body"))
            else:
                classified.append(self._set_region(block, "body"))

        # 重建区域
        result = []
        region_types = {}
        for block in classified:
            rt = block.region_type
            if rt not in region_types:
                region_types[rt] = []
            region_types[rt].append(block)

        for rt, blocks in region_types.items():
            # 计算区域的合并 bbox
            all_bboxes = [b.bbox for b in blocks]
            merged = [
                min(b[0] for b in all_bboxes),
                min(b[1] for b in all_bboxes),
                max(b[2] for b in all_bboxes),
                max(b[3] for b in all_bboxes),
            ]
            result.append(LayoutRegion(
                type=rt,
                bbox=merged,
                text_blocks=blocks,
                confidence=0.7,
            ))

        return result

    @staticmethod
    def _set_region(block: TextBlock, region_type: str) -> TextBlock:
        """创建一个新的 TextBlock 并设置 region_type"""
        return TextBlock(
            text=block.text,
            bbox=block.bbox,
            confidence=block.confidence,
            region_type=region_type,
        )
