"""
Cloud OCR 提取模块 — 调用云端视觉模型直接提取证书结构化信息

支持的提供商:
    - Kimi (月之暗面) kimi-k2.6 等多模态模型
    - 可扩展其他视觉模型
"""

import base64
import io
import json
import logging
import re
import time
from pathlib import Path
from typing import Any, Dict, List, Optional, Union

from .schemas import CertificateInfo

logger = logging.getLogger("ocr.cloud_ocr")

MAX_IMAGE_SIDE = 2400
MAX_IMAGE_BYTES = 4 * 1024 * 1024

# Cloud OCR 主提取 prompt（10 字段）
EXTRACT_PROMPT = """请仔细观察这张证书图片的每一个角落，提取以下信息。严格按JSON格式输出，不存在的字段填 null 或空数组 []。

{
  "年度": "竞赛举办年度，如'2025年度'。注意：竞赛年度与获奖时间可能不是同一年。如果证书写的是届数（如'第十六届'）而不是年度，就填 null",
  "竞赛名称": "比赛或活动的完整名称",
  "竞赛级别": "判定规则：只有'决赛'或'全国总决赛'才是'国家级'。'省赛'、'全国复赛'、'全国初赛'、'区域赛'、'大区赛'等都是'省级'。根据证书上写明的比赛阶段判断，不要猜测",
  "姓名": "获奖人姓名数组，按证书上排列顺序输出。如['张三', '李四', '王五']。仔细扫描证书的每一个位置——包括顶部标题下方、正文中间、底部签名区、表格内、列表区域、团队成员栏等。很多团队证书的人名会以列表或表格形式集中列出，一定要全部找出来。人名去掉了'同学'、'老师'等称呼后缀。单人证书就输出一个人的数组如['张三']",
  "获奖作品": "获奖的具体作品/项目名称。如果证书上明确标注了作品名或项目名就提取，否则填 null",
  "获奖等级": "奖励等级，如一等奖/二等奖/三等奖/金奖/银奖/铜奖/特等奖/优秀奖",
  "指导教师姓名": "指导教师姓名数组，按证书上的排列顺序输出。如['张老师', '李老师']。没有指导教师就输出 []",
  "竞赛组别": "赛道/组别名称，如'Java软件开发大学B组'、'程序设计挑战赛B组'、'本科组'、'创响无锡类'等",
  "组队名称": "团队/队伍名称，如果证书上有明确的团队名就提取，否则填 null",
  "获奖时间": "证书上的签发日期，格式YYYY-MM-DD或YYYY年MM月"
}

核心规则（务必遵守）：
- 只输出JSON，不要输出任何其他内容
- 【姓名最重要】姓名必须是数组！扫描证书全文——正文中、表格里、底部列表、团队成员区、签名栏附近，把所有获奖学生名字都找出来。即使是5人、10人的大团队也要全部列出。如果实在一个人名都找不到，才填 []
- 竞赛级别严格判断：决赛/总决赛→国家级，省赛/复赛/初赛/区域赛/赛区选拔→省级
- 指导教师姓名必须是数组格式，多个教师按证书顺序排列
- 区分'竞赛组别'（赛道类型）和'获奖作品'（具体项目名），两者不同"""


def is_k2_model(model: str) -> bool:
    lower = model.lower()
    return lower.startswith("kimi-k2") or lower.startswith("k2.")


class CloudOCRExtractor:
    """Cloud OCR 提取器 — 调用 Kimi 等视觉模型直接提取证书信息"""

    def __init__(
        self,
        provider: str = "kimi",
        api_key: Optional[str] = None,
        model: Optional[str] = None,
        base_url: Optional[str] = None,
    ):
        import config

        self.provider = provider
        self._provider_config = config.LLM_PROVIDER_CONFIGS.get(provider, {})
        self.api_key = api_key or config.CLOUD_OCR_API_KEY or config.LLM_API_KEY or None
        default_model = self._provider_config.get("model", "kimi-k2.6")
        self.model = model or config.CLOUD_OCR_MODEL or default_model
        self.base_url = (
            base_url
            or config.CLOUD_OCR_BASE_URL
            or self._provider_config.get("base_url", "https://api.moonshot.cn/v1")
        )
        self.max_tokens = config.CLOUD_OCR_MAX_TOKENS
        self.thinking_enabled = config.CLOUD_OCR_THINKING_ENABLED
        self.timeout = config.CLOUD_OCR_TIMEOUT_SECONDS

    @property
    def available(self) -> bool:
        return bool(self.api_key)

    def extract(self, image_path: str) -> Dict[str, Any]:
        """从证书图片直接提取所有字段（主入口）"""
        if not self.available:
            raise RuntimeError("Cloud OCR not configured (no API key)")

        path = Path(image_path)
        temp_image: Optional[Path] = None
        try:
            if path.suffix.lower() == ".pdf":
                temp_image = self._pdf_first_page_to_jpeg(path)
                path = temp_image
            image_b64 = self._encode_image(str(path))
            response_json = self._call_vision_api(image_b64)
            logger.info("Cloud OCR extracted: %s", response_json)
            return response_json
        finally:
            if temp_image is not None and temp_image.exists():
                try:
                    temp_image.unlink()
                except OSError:
                    pass

    def extract_certificate(self, image_path: str) -> CertificateInfo:
        """提取并返回 CertificateInfo 对象"""
        data = self.extract(image_path)

        teachers_raw = data.get("指导教师姓名", [])
        if isinstance(teachers_raw, str):
            teachers = [t.strip() for t in teachers_raw.replace("、", ",").split(",") if t.strip()]
        elif isinstance(teachers_raw, list):
            teachers = [str(t).strip() for t in teachers_raw if t]
        else:
            teachers = []

        info = CertificateInfo(
            competition_year=_first_str(data.get("年度")),
            competition_name=_first_str(data.get("竞赛名称")),
            competition_level=_first_str(data.get("竞赛级别")),
            student_name=_join_names(data.get("姓名")),
            award_work=_first_str(data.get("获奖作品")),
            award_level=_first_str(data.get("获奖等级")),
            teachers=teachers,
            competition_group=_first_str(data.get("竞赛组别")),
            team_name=_first_str(data.get("组队名称")),
            award_date=_first_str(data.get("获奖时间")),
        )
        if not info.award_work and info.competition_name:
            info.award_work = info.competition_name
        if not info.competition_year and info.award_date:
            m = re.search(r"(\d{4})", str(info.award_date))
            if m:
                info.competition_year = m.group(1) + "年度"
        info.extra["cloud_model"] = self.model
        return info

    def _encode_image(self, image_path: str) -> str:
        """Encode image to base64 data URL, with resize/compress for large files."""
        path = Path(image_path)
        if not path.exists():
            raise FileNotFoundError(f"Image not found: {image_path}")

        suffix = path.suffix.lower()
        mime_map = {
            ".jpg": "image/jpeg",
            ".jpeg": "image/jpeg",
            ".png": "image/png",
            ".bmp": "image/bmp",
            ".webp": "image/webp",
            ".tiff": "image/tiff",
        }
        mime = mime_map.get(suffix, "image/jpeg")

        raw = path.read_bytes()
        prepared = self._prepare_image_bytes(raw, mime)
        data = base64.b64encode(prepared).decode("utf-8")
        out_mime = "image/jpeg" if prepared != raw and mime != "image/png" else mime
        return f"data:{out_mime};base64,{data}"

    def _pdf_first_page_to_jpeg(self, pdf_path: Path) -> Path:
        """将 PDF 第一页渲染为 JPEG，供视觉模型识别扫描件证书。"""
        try:
            import fitz
        except ImportError as exc:
            raise ImportError("PyMuPDF required for PDF. pip install PyMuPDF") from exc

        doc = fitz.open(pdf_path)
        try:
            if doc.page_count == 0:
                raise ValueError(f"PDF 无有效页面: {pdf_path}")
            page = doc[0]
            zoom = 300 / 72
            pix = page.get_pixmap(matrix=fitz.Matrix(zoom, zoom), alpha=False)
            temp_path = pdf_path.parent / f"cloud_{pdf_path.stem}_{int(time.time())}.jpg"
            pix.save(str(temp_path))
            logger.info("PDF 第一页已转为图片: %s", temp_path.name)
            return temp_path
        finally:
            doc.close()

    def _prepare_image_bytes(self, raw: bytes, mime: str) -> bytes:
        """Resize/compress large images to stay within API limits."""
        if len(raw) <= MAX_IMAGE_BYTES:
            try:
                from PIL import Image

                image = Image.open(io.BytesIO(raw))
                if max(image.size) <= MAX_IMAGE_SIDE:
                    return raw
            except Exception:
                return raw

        try:
            from PIL import Image

            image = Image.open(io.BytesIO(raw))
            if image.mode not in ("RGB", "L"):
                image = image.convert("RGB")

            width, height = image.size
            max_side = max(width, height)
            if max_side > MAX_IMAGE_SIDE:
                scale = MAX_IMAGE_SIDE / max_side
                width = int(width * scale)
                height = int(height * scale)
                image = image.resize((width, height), Image.Resampling.LANCZOS)

            buf = io.BytesIO()
            fmt = "PNG" if mime == "image/png" else "JPEG"
            save_kwargs = {"optimize": True}
            if fmt == "JPEG":
                save_kwargs["quality"] = 85
            image.save(buf, format=fmt, **save_kwargs)
            return buf.getvalue()
        except Exception as ex:
            logger.warning("Image prepare failed, using original: %s", ex)
            return raw

    def _call_vision_api(self, image_b64: str) -> Dict[str, Any]:
        """Call Kimi/Moonshot vision API with K2-series compatibility."""
        try:
            from openai import OpenAI
        except ImportError as exc:
            raise ImportError("openai library required. pip install openai") from exc

        client = OpenAI(api_key=self.api_key, base_url=self.base_url, timeout=self.timeout)

        messages = [
            {
                "role": "user",
                "content": [
                    {"type": "image_url", "image_url": {"url": image_b64}},
                    {"type": "text", "text": EXTRACT_PROMPT},
                ],
            }
        ]

        if is_k2_model(self.model):
            response = client.chat.completions.create(
                model=self.model,
                messages=messages,
                max_tokens=self.max_tokens,
                extra_body={
                    "thinking": {
                        "type": "enabled" if self.thinking_enabled else "disabled",
                    }
                },
            )
        else:
            response = client.chat.completions.create(
                model=self.model,
                messages=messages,
                temperature=0.1,
                max_tokens=self.max_tokens,
            )

        content = response.choices[0].message.content or ""
        return self._extract_json(content)

    @staticmethod
    def _extract_json(content: str) -> Dict[str, Any]:
        """Extract JSON from LLM response"""
        try:
            return json.loads(content)
        except json.JSONDecodeError:
            pass

        match = re.search(r"```(?:json)?\s*\n?(.*?)\n?```", content, re.DOTALL)
        if match:
            try:
                return json.loads(match.group(1))
            except json.JSONDecodeError:
                pass

        match = re.search(r"\{.*\}", content, re.DOTALL)
        if match:
            try:
                return json.loads(match.group(0))
            except json.JSONDecodeError:
                pass

        logger.warning("Failed to parse JSON from cloud OCR: %s...", content[:200])
        return {"raw_output": content}

    @staticmethod
    def _compare_award(local: Optional[str], cloud: Optional[str]) -> Optional[bool]:
        if not local or not cloud:
            return None
        return local.replace(" ", "").strip() == cloud.replace(" ", "").strip()


def _first_str(val: Any) -> Optional[str]:
    if isinstance(val, list):
        return str(val[0]).strip() if val else None
    if val is None:
        return None
    text = str(val).strip()
    return text or None


def _join_names(val: Any) -> Optional[str]:
    if isinstance(val, list):
        names = [str(n).strip() for n in val if n and str(n).strip()]
        return "、".join(names) if names else None
    return _first_str(val)


class CloudOCRVerifier(CloudOCRExtractor):
    """兼容旧接口的验证器"""

    def verify(self, image_path: str, local_award: Optional[str] = None) -> Dict[str, Any]:
        if not self.available:
            logger.warning("Cloud OCR not configured (no API key)")
            return {"cloud_award_level": None, "match": False, "error": "No API key"}

        try:
            data = self.extract(image_path)
        except Exception as e:
            logger.warning("Cloud OCR verification failed: %s", e)
            return {"cloud_award_level": None, "match": False, "error": str(e)}

        cloud_award = data.get("获奖等级")
        cloud_name = data.get("姓名")
        cloud_competition = data.get("竞赛名称")
        cloud_date = data.get("获奖时间")
        match = self._compare_award(local_award, cloud_award) if local_award else None

        return {
            "cloud_award_level": cloud_award,
            "cloud_student_name": cloud_name,
            "cloud_competition": cloud_competition,
            "cloud_date": cloud_date,
            "match": match,
            "raw_response": data,
        }


def create_extractor(api_key: Optional[str] = None) -> CloudOCRExtractor:
    import config

    return CloudOCRExtractor(
        provider=config.CLOUD_OCR_PROVIDER,
        api_key=api_key or config.CLOUD_OCR_API_KEY or None,
        model=config.CLOUD_OCR_MODEL or None,
        base_url=config.CLOUD_OCR_BASE_URL or None,
    )


def create_verifier(api_key: Optional[str] = None) -> CloudOCRVerifier:
    import config

    return CloudOCRVerifier(
        provider=config.CLOUD_OCR_PROVIDER,
        api_key=api_key or config.CLOUD_OCR_API_KEY or None,
        model=config.CLOUD_OCR_MODEL or None,
        base_url=config.CLOUD_OCR_BASE_URL or None,
    )
