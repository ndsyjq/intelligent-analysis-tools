"""
PDF 解析模块 — PDF → 图片 → OCR

能力:
    - PyMuPDF (fitz) 高速渲染 PDF 页面为图片
    - pdf2image 作为备选方案
    - 直接提取 PDF 内嵌文字（用于文字型 PDF）
    - 多页自动批处理
"""

import logging
import os
from pathlib import Path
from typing import List, Optional, Tuple, Union

import numpy as np
from PIL import Image

logger = logging.getLogger("ocr.pdf_parser")


class PDFParser:
    """PDF 解析器 — 将 PDF 页面转为图片供 OCR 使用"""

    def __init__(self, dpi: int = 300, max_pages: int = 50):
        """
        Args:
            dpi: 渲染 DPI，越高越清晰但越慢
            max_pages: 单次最大处理页数
        """
        self.dpi = dpi
        self.max_pages = max_pages

    # ── 主入口 ────────────────────────────────

    def parse(
        self,
        pdf_path: Union[str, Path],
        page_range: Optional[Tuple[int, int]] = None,
        method: str = "pymupdf",
    ) -> List[Image.Image]:
        """
        解析 PDF，返回每页的 PIL Image 列表

        Args:
            pdf_path: PDF 文件路径
            page_range: 页码范围 (start, end)，0-indexed，含 start 不含 end
            method: 渲染方法 "pymupdf" 或 "pdf2image"
        Returns:
            PIL Image 列表，每页一张
        """
        pdf_path = Path(pdf_path)
        if not pdf_path.exists():
            raise FileNotFoundError(f"PDF 文件不存在: {pdf_path}")

        if method == "pymupdf":
            return self._parse_with_pymupdf(pdf_path, page_range)
        elif method == "pdf2image":
            return self._parse_with_pdf2image(pdf_path, page_range)
        else:
            raise ValueError(f"不支持的 PDF 解析方法: {method}")

    # ── PyMuPDF 渲染 ──────────────────────────

    def _parse_with_pymupdf(
        self,
        pdf_path: Path,
        page_range: Optional[Tuple[int, int]] = None,
    ) -> List[Image.Image]:
        """使用 PyMuPDF (fitz) 渲染 PDF"""
        try:
            import fitz  # PyMuPDF
        except ImportError:
            raise ImportError(
                "PyMuPDF 未安装。请运行: pip install PyMuPDF"
            )

        images = []
        doc = None
        try:
            doc = fitz.open(str(pdf_path))
            total_pages = min(len(doc), self.max_pages)

            start, end = 0, total_pages
            if page_range:
                start = max(0, page_range[0])
                end = min(total_pages, page_range[1])

            for page_num in range(start, end):
                page = doc[page_num]

                # 计算缩放因子以达到目标 DPI
                zoom = self.dpi / 72.0  # PDF 默认 72 DPI
                matrix = fitz.Matrix(zoom, zoom)

                # 渲染为 pixmap
                pix = page.get_pixmap(matrix=matrix, colorspace=fitz.csRGB)

                if pix.n < 4:
                    # RGB
                    img = Image.frombytes("RGB", [pix.width, pix.height], pix.samples)
                else:
                    # RGBA → RGB
                    img = Image.frombytes("RGBA", [pix.width, pix.height], pix.samples)
                    img = img.convert("RGB")

                images.append(img)
                logger.debug(
                    f"PDF 第 {page_num + 1}/{total_pages} 页渲染完成 "
                    f"({pix.width}x{pix.height})"
                )

        except Exception as e:
            logger.error(f"PyMuPDF 解析 PDF 失败: {e}")
            raise
        finally:
            if doc is not None:
                doc.close()

        logger.info(f"PDF 解析完成: {len(images)} 页, DPI={self.dpi}")
        return images

    # ── pdf2image 备选 ────────────────────────

    def _parse_with_pdf2image(
        self,
        pdf_path: Path,
        page_range: Optional[Tuple[int, int]] = None,
    ) -> List[Image.Image]:
        """使用 pdf2image 渲染 PDF（需要系统安装 poppler）"""
        try:
            from pdf2image import convert_from_path
        except ImportError:
            raise ImportError(
                "pdf2image 未安装。请运行: pip install pdf2image\n"
                "Windows 还需要安装 poppler: https://github.com/oschwartz10612/poppler-windows/releases/"
            )

        first_page = page_range[0] + 1 if page_range else 1
        last_page = min(page_range[1], self.max_pages) if page_range else self.max_pages

        try:
            images = convert_from_path(
                str(pdf_path),
                dpi=self.dpi,
                first_page=first_page,
                last_page=last_page,
                fmt="jpeg",
            )
        except Exception as e:
            # 如果 poppler 有问题，尝试不指定页面范围
            logger.warning(f"pdf2image 带范围参数失败，尝试全量转换: {e}")
            images = convert_from_path(str(pdf_path), dpi=self.dpi, fmt="jpeg")
            if page_range:
                images = images[page_range[0]:page_range[1]]

        return images

    # ── 直接文字提取 ──────────────────────────

    def extract_text_direct(self, pdf_path: Union[str, Path]) -> str:
        """
        直接从 PDF 中提取嵌入文字（不经过 OCR）
        适用于文本型 PDF，扫描型 PDF 会返回空或乱码
        """
        pdf_path = Path(pdf_path)
        try:
            import fitz
        except ImportError:
            raise ImportError("PyMuPDF 未安装。请运行: pip install PyMuPDF")

        doc = None
        try:
            doc = fitz.open(str(pdf_path))
            texts = []
            for page_num in range(min(len(doc), self.max_pages)):
                page = doc[page_num]
                text = page.get_text("text")
                if text.strip():
                    texts.append(text)
            return "\n--- 分页 ---\n".join(texts)
        except Exception as e:
            logger.error(f"PDF 文字提取失败: {e}")
            raise
        finally:
            if doc is not None:
                doc.close()

    # ── 类型判断 ──────────────────────────────

    def is_scanned_pdf(self, pdf_path: Union[str, Path]) -> bool:
        """
        判断 PDF 是否为扫描版（图片型）
        策略: 检查前几页是否有可提取的文字
        """
        text = self.extract_text_direct(pdf_path)
        # 如果提取的文字少于 50 个字符，可能是扫描版
        return len(text.strip()) < 50

    # ── 分块处理 ──────────────────────────────

    def parse_as_arrays(
        self,
        pdf_path: Union[str, Path],
        **kwargs,
    ) -> List[np.ndarray]:
        """同 parse()，但返回 numpy 数组"""
        pil_images = self.parse(pdf_path, **kwargs)
        return [np.array(img) for img in pil_images]
