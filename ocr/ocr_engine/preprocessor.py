"""
图片预处理模块 — 证件/证书图片优化

处理能力:
    - 去噪 (NLM / 双边滤波)
    - 旋转校正 (霍夫直线 → 倾斜角 → 旋转)
    - 去阴影 (归一化照明)
    - 去红章 (HSV 色彩过滤)
    - 去水印 (形态学 + 修复)
    - 增强 (CLAHE + 锐化)
    - 二值化 (自适应阈值)
    - 透视矫正 (四点变换)
    - 自动裁剪白边
"""

import logging
from typing import Optional, Tuple, List

import cv2
import numpy as np
from PIL import Image

from .schemas import PreprocessConfig

logger = logging.getLogger("ocr.preprocessor")


class ImagePreprocessor:
    """图片预处理器 — 组合多种增强算法，为 OCR 准备最优输入"""

    def __init__(self, config: Optional[PreprocessConfig] = None):
        self.config = config or PreprocessConfig()

    # ── 公开入口 ──────────────────────────────

    def preprocess(self, image: np.ndarray) -> np.ndarray:
        """
        执行完整的预处理流水线
        Args:
            image: BGR 或 RGB numpy 数组
        Returns:
            处理后的图像
        """
        cfg = self.config
        img = image.copy()

        steps = [
            (cfg.crop_border, "crop_border", self.crop_border),
            (cfg.denoise, "denoise", self.denoise),
            (cfg.correct_skew, "correct_skew", self.correct_skew),
            (cfg.remove_shadow, "remove_shadow", self.remove_shadow),
            (cfg.remove_stamp, "remove_red_stamp", self.remove_red_stamp),
            (cfg.remove_watermark, "remove_watermark", self.remove_watermark),
            (cfg.enhance, "enhance", self.enhance),
            (cfg.binarize, "binarize", self.binarize),
        ]

        for enabled, name, func in steps:
            if not enabled:
                continue
            try:
                img = func(img)
                logger.debug(f"Preprocess step '{name}' completed")
            except Exception as e:
                logger.warning(f"Preprocess step '{name}' failed: {e}")

        # 最终尺寸限制
        img = self.resize_if_needed(img, cfg.max_dimension)
        return img

    def resize_if_needed(self, image: np.ndarray, max_dim: int) -> np.ndarray:
        """如果图片过大，等比缩放以加速后续处理"""
        h, w = image.shape[:2]
        if max(h, w) <= max_dim:
            return image
        scale = max_dim / max(h, w)
        new_w, new_h = int(w * scale), int(h * scale)
        return cv2.resize(image, (new_w, new_h), interpolation=cv2.INTER_AREA)

    # ── 去噪 ─────────────────────────────────

    def denoise(self, image: np.ndarray) -> np.ndarray:
        """
        非局部均值去噪 (Non-Local Means Denoising)
        在保留文字边缘的同时去除噪声
        """
        h = 10  # 过滤强度，越大去噪越强但细节丢失越多
        template_window = 7
        search_window = 21
        if len(image.shape) == 3:
            return cv2.fastNlMeansDenoisingColored(
                image, None, h, h, template_window, search_window
            )
        else:
            return cv2.fastNlMeansDenoising(image, None, h, template_window, search_window)

    def denoise_bilateral(self, image: np.ndarray) -> np.ndarray:
        """双边滤波 — 保边去噪，速度比 NLM 快"""
        return cv2.bilateralFilter(image, 9, 75, 75)

    def denoise_median(self, image: np.ndarray) -> np.ndarray:
        """中值滤波 — 对椒盐噪声特别有效"""
        return cv2.medianBlur(image, 3)

    # ── 旋转校正 ─────────────────────────────

    def correct_skew(self, image: np.ndarray) -> np.ndarray:
        """
        检测文字倾斜角度并旋转校正
        使用霍夫直线变换检测主要方向
        """
        angle = self._detect_skew_angle(image)
        if abs(angle) < 0.3:  # 忽略微小的倾斜
            return image
        return self._rotate_image(image, angle)

    def _detect_skew_angle(self, image: np.ndarray) -> float:
        """检测倾斜角度"""
        gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if len(image.shape) == 3 else image
        # 二值化
        _, binary = cv2.threshold(gray, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        # 边缘检测
        edges = cv2.Canny(binary, 50, 150, apertureSize=3)
        # 霍夫直线检测
        lines = cv2.HoughLines(edges, 1, np.pi / 180, 200)

        if lines is None:
            return 0.0

        angles = []
        for line in lines:
            rho, theta = line[0]
            # 转换为度数
            angle = theta * 180 / np.pi
            # 只考虑接近水平的线 (±45°)
            if angle < 45:
                angles.append(angle)
            elif angle > 135:
                angles.append(angle - 180)

        if not angles:
            return 0.0

        # 使用中位数以抗噪声
        return float(np.median(angles))

    def _rotate_image(self, image: np.ndarray, angle: float) -> np.ndarray:
        """旋转图像并填充背景"""
        h, w = image.shape[:2]
        center = (w // 2, h // 2)
        rotation_matrix = cv2.getRotationMatrix2D(center, angle, 1.0)

        # 计算旋转后的边界
        cos = abs(rotation_matrix[0, 0])
        sin = abs(rotation_matrix[0, 1])
        new_w = int(h * sin + w * cos)
        new_h = int(h * cos + w * sin)

        # 调整变换矩阵使图像居中
        rotation_matrix[0, 2] += new_w / 2 - center[0]
        rotation_matrix[1, 2] += new_h / 2 - center[1]

        # 白色填充
        return cv2.warpAffine(
            image, rotation_matrix, (new_w, new_h),
            borderMode=cv2.BORDER_CONSTANT,
            borderValue=(255, 255, 255),
        )

    # ── 去阴影 ───────────────────────────────

    def remove_shadow(self, image: np.ndarray) -> np.ndarray:
        """
        去除光照不均匀造成的阴影
        算法: 用大核高斯模糊估计光照分布，然后归一化
        """
        if len(image.shape) == 3:
            # 转 LAB 色彩空间，只对亮度通道操作
            lab = cv2.cvtColor(image, cv2.COLOR_BGR2LAB)
            l, a, b = cv2.split(lab)

            # 大核模糊估计背景照明
            kernel_size = (l.shape[0] // 20 * 2 + 1, l.shape[1] // 20 * 2 + 1)
            # 限制 kernel size 避免过大
            kernel_size = (max(15, min(kernel_size[0], 301)),
                           max(15, min(kernel_size[1], 301)))
            background = cv2.GaussianBlur(l, kernel_size, 0)

            # 归一化: result = mean_background * (original / background)
            mean_bg = np.mean(background)
            l_normalized = np.clip(mean_bg * (l.astype(np.float32) / (background.astype(np.float32) + 1e-6)), 0, 255)
            l_normalized = l_normalized.astype(np.uint8)

            lab_corrected = cv2.merge([l_normalized, a, b])
            return cv2.cvtColor(lab_corrected, cv2.COLOR_LAB2BGR)
        else:
            kernel_size = (image.shape[0] // 20 * 2 + 1, image.shape[1] // 20 * 2 + 1)
            kernel_size = (max(15, min(kernel_size[0], 301)),
                           max(15, min(kernel_size[1], 301)))
            background = cv2.GaussianBlur(image, kernel_size, 0)
            mean_bg = np.mean(background)
            normalized = np.clip(mean_bg * (image.astype(np.float32) / (background.astype(np.float32) + 1e-6)), 0, 255)
            return normalized.astype(np.uint8)

    # ── 去红章 ───────────────────────────────

    def remove_red_stamp(self, image: np.ndarray) -> np.ndarray:
        """
        去除红色印章
        利用 HSV 色彩空间检测红色区域并填充为白色
        """
        if len(image.shape) != 3:
            return image

        hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)

        # 红色在 HSV 中有两个范围（因为 H 是环形）
        # 范围 1: H 在 0-10
        lower_red1 = np.array([0, 30, 30])
        upper_red1 = np.array([10, 255, 255])
        mask1 = cv2.inRange(hsv, lower_red1, upper_red1)

        # 范围 2: H 在 156-180
        lower_red2 = np.array([156, 30, 30])
        upper_red2 = np.array([180, 255, 255])
        mask2 = cv2.inRange(hsv, lower_red2, upper_red2)

        red_mask = mask1 | mask2

        # 形态学操作去除噪声
        kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5))
        red_mask = cv2.morphologyEx(red_mask, cv2.MORPH_CLOSE, kernel, iterations=2)

        # 用白色填充红色区域
        result = image.copy()
        result[red_mask > 0] = [255, 255, 255]
        return result

    # ── 去水印 ───────────────────────────────

    def remove_watermark(self, image: np.ndarray) -> np.ndarray:
        """
        去除浅色水印
        使用形态学操作检测 + 修复
        """
        if len(image.shape) == 3:
            gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        else:
            gray = image.copy()

        # 使用顶帽变换提取比背景亮的部分（水印通常比背景亮）
        kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (15, 15))
        tophat = cv2.morphologyEx(gray, cv2.MORPH_TOPHAT, kernel)

        # 阈值化获取水印掩码
        _, watermark_mask = cv2.threshold(tophat, 30, 255, cv2.THRESH_BINARY)

        # 膨胀掩码以覆盖水印边缘
        watermark_mask = cv2.dilate(watermark_mask, kernel, iterations=1)

        # 使用修复算法填充水印区域
        result = cv2.inpaint(image, watermark_mask, inpaintRadius=3, flags=cv2.INPAINT_TELEA)
        return result

    # ── 增强 ─────────────────────────────────

    def enhance(self, image: np.ndarray) -> np.ndarray:
        """
        图像增强: CLAHE 对比度增强 + 轻度锐化
        """
        if len(image.shape) == 3:
            lab = cv2.cvtColor(image, cv2.COLOR_BGR2LAB)
            l, a, b = cv2.split(lab)

            # CLAHE 增强亮度通道
            clahe = cv2.createCLAHE(clipLimit=2.0, tileGridSize=(8, 8))
            l_enhanced = clahe.apply(l)

            lab_enhanced = cv2.merge([l_enhanced, a, b])
            enhanced = cv2.cvtColor(lab_enhanced, cv2.COLOR_LAB2BGR)
        else:
            clahe = cv2.createCLAHE(clipLimit=2.0, tileGridSize=(8, 8))
            enhanced = clahe.apply(image)

        # 轻度锐化
        kernel_sharpen = np.array([
            [0, -1, 0],
            [-1, 5, -1],
            [0, -1, 0],
        ], dtype=np.float32)
        enhanced = cv2.filter2D(enhanced, -1, kernel_sharpen)

        return enhanced

    # ── 二值化 ───────────────────────────────

    def binarize(self, image: np.ndarray) -> np.ndarray:
        """
        自适应二值化 — 对光照不均匀的文档效果优于全局 Otsu
        """
        if len(image.shape) == 3:
            gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        else:
            gray = image

        # 自适应高斯阈值
        binary = cv2.adaptiveThreshold(
            gray, 255, cv2.ADAPTIVE_THRESH_GAUSSIAN_C,
            cv2.THRESH_BINARY, 15, 8
        )
        return binary

    def binarize_otsu(self, image: np.ndarray) -> np.ndarray:
        """全局 Otsu 二值化"""
        if len(image.shape) == 3:
            gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        else:
            gray = image
        _, binary = cv2.threshold(gray, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
        return binary

    # ── 透视矫正 ─────────────────────────────

    def perspective_correct(self, image: np.ndarray,
                            corners: Optional[np.ndarray] = None) -> np.ndarray:
        """
        透视矫正 — 将倾斜拍摄的文档校正为正视图
        如果未提供四角，则自动检测
        """
        if corners is None:
            corners = self._find_document_corners(image)
            if corners is None:
                return image

        # 四点透视变换
        pts_src = corners.astype(np.float32)

        # 计算目标矩形尺寸
        width_top = np.linalg.norm(pts_src[1] - pts_src[0])
        width_bottom = np.linalg.norm(pts_src[3] - pts_src[2])
        max_width = int(max(width_top, width_bottom))

        height_left = np.linalg.norm(pts_src[0] - pts_src[3])
        height_right = np.linalg.norm(pts_src[1] - pts_src[2])
        max_height = int(max(height_left, height_right))

        pts_dst = np.array([
            [0, 0],
            [max_width - 1, 0],
            [max_width - 1, max_height - 1],
            [0, max_height - 1],
        ], dtype=np.float32)

        matrix = cv2.getPerspectiveTransform(pts_src, pts_dst)
        return cv2.warpPerspective(image, matrix, (max_width, max_height),
                                   borderMode=cv2.BORDER_CONSTANT,
                                   borderValue=(255, 255, 255))

    def _find_document_corners(self, image: np.ndarray) -> Optional[np.ndarray]:
        """
        自动检测文档四角
        返回 shape (4, 2) 的 numpy 数组，顺序为: 左上、右上、右下、左下
        """
        if len(image.shape) == 3:
            gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        else:
            gray = image

        # 高斯模糊
        blurred = cv2.GaussianBlur(gray, (5, 5), 0)
        # 边缘检测
        edges = cv2.Canny(blurred, 30, 100)
        # 膨胀连接边缘
        edges = cv2.dilate(edges, None, iterations=2)

        # 查找轮廓
        contours, _ = cv2.findContours(edges, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)

        if not contours:
            return None

        # 按面积排序，取最大的
        contours = sorted(contours, key=cv2.contourArea, reverse=True)[:5]

        for contour in contours:
            peri = cv2.arcLength(contour, True)
            approx = cv2.approxPolyDP(contour, 0.02 * peri, True)

            if len(approx) == 4:
                pts = approx.reshape(4, 2)
                # 排序: 左上、右上、右下、左下
                pts = self._order_corners(pts)
                return pts

        return None

    def _order_corners(self, pts: np.ndarray) -> np.ndarray:
        """将四个角点排序: 左上 → 右上 → 右下 → 左下"""
        rect = np.zeros((4, 2), dtype=np.float32)

        # x+y 最小的是左上角
        s = pts.sum(axis=1)
        rect[0] = pts[np.argmin(s)]
        # x+y 最大的是右下角
        rect[2] = pts[np.argmax(s)]

        # y-x 最小的是右上角
        diff = np.diff(pts, axis=1)
        rect[1] = pts[np.argmin(diff)]
        rect[3] = pts[np.argmax(diff)]

        return rect

    # ── 裁剪白边 ─────────────────────────────

    def crop_border(self, image: np.ndarray, margin: int = 5) -> np.ndarray:
        """
        自动裁去图片白边
        找到非白色内容区域的边界，保留少量 margin
        """
        if len(image.shape) == 3:
            gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        else:
            gray = image

        # 阈值: 接近白色的像素
        _, thresh = cv2.threshold(gray, 240, 255, cv2.THRESH_BINARY_INV)

        # 找到非白色区域的边界框
        coords = cv2.findNonZero(thresh)
        if coords is None:
            return image  # 全是白色

        x, y, w, h = cv2.boundingRect(coords)

        # 添加 margin
        x = max(0, x - margin)
        y = max(0, y - margin)
        w = min(image.shape[1] - x, w + 2 * margin)
        h = min(image.shape[0] - y, h + 2 * margin)

        return image[y:y + h, x:x + w]

    # ── PIL 互转工具 ─────────────────────────

    @staticmethod
    def pil_to_cv2(pil_image: Image.Image) -> np.ndarray:
        """PIL → OpenCV BGR"""
        img = np.array(pil_image)
        if len(img.shape) == 3:
            return cv2.cvtColor(img, cv2.COLOR_RGB2BGR)
        return img

    @staticmethod
    def cv2_to_pil(cv2_image: np.ndarray) -> Image.Image:
        """OpenCV BGR → PIL RGB"""
        if len(cv2_image.shape) == 3:
            return Image.fromarray(cv2.cvtColor(cv2_image, cv2.COLOR_BGR2RGB))
        return Image.fromarray(cv2_image)
