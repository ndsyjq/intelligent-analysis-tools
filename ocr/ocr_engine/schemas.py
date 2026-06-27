"""
OCR Engine 数据模型定义
"""

from typing import List, Optional, Dict, Any
from pydantic import BaseModel, Field


class PreprocessConfig(BaseModel):
    """图片预处理配置"""

    denoise: bool = Field(True, description="去噪处理")
    correct_skew: bool = Field(True, description="旋转校正")
    remove_shadow: bool = Field(True, description="去阴影")
    remove_stamp: bool = Field(True, description="去红章")
    remove_watermark: bool = Field(False, description="去水印")
    enhance: bool = Field(True, description="图像增强")
    binarize: bool = Field(False, description="二值化（PaddleOCR内部处理，通常不需要）")
    crop_border: bool = Field(True, description="自动裁剪白边")
    max_dimension: int = Field(2048, description="最大边长，超出会等比缩放")


class TextBlock(BaseModel):
    """OCR识别的单个文本块"""

    text: str = Field(..., description="识别文本")
    bbox: List[float] = Field(..., description="边界框 [x1, y1, x2, y2]")
    confidence: float = Field(..., description="置信度 0-1")
    region_type: Optional[str] = Field(None, description="区域类型: title/body/seal/table")


class LayoutRegion(BaseModel):
    """版面分析的区域"""

    type: str = Field(..., description="区域类型: title/text/table/figure/seal/footer/header")
    bbox: List[float] = Field(..., description="边界框 [x1, y1, x2, y2]")
    text_blocks: List[TextBlock] = Field(default_factory=list, description="区域内的文本块")
    confidence: float = Field(1.0, description="区域检测置信度")


class CertificateInfo(BaseModel):
    """证书结构化信息"""

    competition_year: Optional[str] = Field(None, alias="年度", description="竞赛举办年度，非获奖时间年份")
    competition_name: Optional[str] = Field(None, alias="竞赛名称")
    competition_level: Optional[str] = Field(None, alias="竞赛级别", description="国家级/省级")
    student_name: Optional[str] = Field(None, alias="姓名")
    award_work: Optional[str] = Field(None, alias="获奖作品", description="获奖作品/项目名，无则同竞赛名称")
    award_level: Optional[str] = Field(None, alias="获奖等级")
    teachers: List[str] = Field(default_factory=list, alias="指导教师姓名", description="按证书排序的指导教师数组")
    competition_group: Optional[str] = Field(None, alias="竞赛组别", description="赛道/组别名称")
    team_name: Optional[str] = Field(None, alias="组队名称")
    award_date: Optional[str] = Field(None, alias="获奖时间")
    extra: Dict[str, Any] = Field(default_factory=dict, description="额外字段")

    model_config = {"populate_by_name": True}


class OcrResult(BaseModel):
    """OCR完整结果"""

    success: bool = Field(True)
    raw_text: str = Field("", description="原始OCR文本（拼接）")
    text_blocks: List[TextBlock] = Field(default_factory=list, description="所有文本块")
    layout_regions: List[LayoutRegion] = Field(default_factory=list, description="版面区域")
    structured_info: Optional[CertificateInfo] = Field(None, description="结构化提取信息")
    processing_time: float = Field(0.0, description="处理耗时/秒")
    page_count: int = Field(1, description="页数")
    image_size: Optional[List[int]] = Field(None, description="图片尺寸 [w, h]")
    error_message: Optional[str] = Field(None, description="错误信息")


class MatchResult(BaseModel):
    """智能比对结果"""

    is_match: bool = Field(..., description="是否匹配")
    score: float = Field(..., description="匹配分数 0-100")
    normalized_input: str = Field(..., description="标准化后的输入")
    normalized_target: str = Field(..., description="标准化后的目标")
    method: str = Field(..., description="使用的匹配方法")
    details: Dict[str, Any] = Field(default_factory=dict, description="详细信息")


class MatchRequest(BaseModel):
    """比对请求"""

    text1: str = Field(..., description="待比对文本")
    text2: str = Field(..., description="目标文本")
    threshold: float = Field(0.75, description="匹配阈值")
    method: str = Field("token_sort_ratio", description="匹配方法")


class BatchMatchRequest(BaseModel):
    """批量比对请求"""

    text: str = Field(..., description="待比对的源文本")
    candidates: List[str] = Field(..., description="候选文本列表")
    threshold: float = Field(0.75, description="匹配阈值")
    method: str = Field("token_sort_ratio", description="匹配方法")


class ExtractRequest(BaseModel):
    """信息抽取请求"""

    text: str = Field(..., description="OCR原始文本")
    provider: Optional[str] = Field(None, description="LLM提供商，不指定则使用默认")
    template_type: str = Field("certificate", description="模板类型: certificate/generic")
    custom_fields: Optional[List[str]] = Field(None, description="自定义提取字段")


class RuleItem(BaseModel):
    """单条规则"""

    category: str = Field(..., description="规则分类")
    canonical: str = Field(..., description="标准值")
    aliases: List[str] = Field(..., description="别名列表")


class RuleSet(BaseModel):
    """规则集合"""

    rules: List[RuleItem] = Field(default_factory=list)
    version: str = Field("1.0")


class PipelineOptions(BaseModel):
    """流水线选项"""

    preprocess: PreprocessConfig = Field(default_factory=PreprocessConfig)
    enable_layout: bool = Field(True, description="启用版面分析")
    enable_extract: bool = Field(True, description="启用LLM信息抽取")
    enable_rules: bool = Field(True, description="启用规则引擎后处理")
    llm_provider: Optional[str] = Field(None, description="覆盖默认LLM提供商")
    page_range: Optional[List[int]] = Field(None, description="PDF页面范围 [start, end]")
    cloud_first: bool = Field(False, description="Cloud-first模式：云端视觉模型为主，本地兜底")
    cloud_only: bool = Field(False, description="Cloud-only模式：跳过PaddleOCR+LLM，纯云端提取")
