"""
大模型信息抽取模块 — 从 OCR 文本提取结构化信息

支持的 LLM:
    - DeepSeek (deepseek-chat) — 默认
    - Qwen (通义千问)
    - GLM (智谱清言)
    - OpenAI 兼容 API

使用 OpenAI 兼容接口，支持任意兼容服务
"""

import json
import logging
import time
from typing import Any, Dict, List, Optional

from .schemas import CertificateInfo

logger = logging.getLogger("ocr.info_extractor")


class LLMExtractor:
    """基于大语言模型的结构化信息抽取器"""

    # 证书信息抽取的默认 prompt 模板
    CERTIFICATE_SYSTEM_PROMPT = """你是一个专业的证书信息抽取助手。你的任务是从OCR识别的文本中，准确提取证书的结构化信息。

## 核心原则
**严格按照证书实际内容提取，没有明确出现的信息一律填 null，严禁猜测或从无关文本推断。**

## 提取规则
1. **竞赛名称**: 比赛或活动的完整名称（证书上明确写明的比赛名称）
2. **学号**: 仅当证书上明确标注"学号"二字时才提取，不要将"证书编号"、"证件号码"、"身份证号"等当作学号
3. **姓名**: 证书上显示的获奖人姓名
4. **作品名称**: 获奖的具体赛项/赛道/奖项名称。包括但不限于：
   - 竞赛的细分赛道名称（如"Java软件开发"、"程序设计挑战赛B组"、"嵌入式设计与开发"）
   - 赛项名称（如"开发者测试个人赛"、"数学建模A题"）
   - 奖项的具体类别（如"全国大学生英语词汇大赛"对应的奖项名称）
   - 从文本中识别出的比赛组别/方向/科目等具体描述
   - 如果实在没有明确的赛项/赛道信息，可以填 null
5. **奖励等级**: 如一等奖、二等奖、三等奖、优秀奖、金奖、银奖、铜奖、特等奖
   - 如果看到"国家一等奖"、"全国一等奖"等，奖项等级统一为"一等奖"
   - 归一化映射：国家X等奖→X等奖，全国X等奖→X等奖
   - **断裂文本推理**：OCR可能将奖项拆分为多行（如"二"和"等奖"分在两行），请根据上下文合并
   - **单字补全**：如果只检测到"金"/"银"/"铜"等单字，且上文有"荣获"/"获得"/"授予"，应补全为"金奖"/"银奖"/"铜奖"
   - **等级+等奖合并**：如果检测到"组二"/"组三"等后面紧跟"等奖"，合并为"二等奖"/"三等奖"
   - 示例：OCR文本"荣获：\\n金\\n特颁此证" → 奖励等级为"金奖"
   - 示例：OCR文本"大学组二\\n...\\n等奖" → 奖励等级为"二等奖"
6. **获奖时间**: 证书签发日期，格式 YYYY-MM-DD 或 YYYY年MM月 或 YYYY年MM月DD日

## 输出格式
请严格按照以下JSON格式输出，如果某项不存在请填 null:
```json
{
  "竞赛名称": "...",
  "学号": "...",
  "姓名": "...",
  "作品名称": "...",
  "奖励等级": "...",
  "获奖时间": "..."
}
```

## 重要提示
- 只输出 JSON，不要输出任何其他内容
- 姓名不要包含"同学"、"老师"等称呼前缀
- 证书中没有的信息直接填 null，不要用相似字段替代
- 如果文本中有多个姓名，优先选择最可能是获奖者的那个"""

    GENERIC_SYSTEM_PROMPT = """你是一个专业的信息抽取助手。请从文本中提取用户指定的信息字段。
请严格按照要求的JSON格式输出。如果某项信息不存在请填 null。
只输出 JSON，不要输出其他内容。"""

    def __init__(
        self,
        provider: str = "deepseek",
        api_key: Optional[str] = None,
        base_url: Optional[str] = None,
        model: Optional[str] = None,
    ):
        """
        Args:
            provider: LLM 提供商 (deepseek/qwen/glm/openai)
            api_key: API 密钥
            base_url: API 基础 URL（覆盖默认）
            model: 模型名称（覆盖默认）
        """
        from config import LLM_PROVIDER_CONFIGS, LLM_API_KEY

        self.provider = provider
        self._provider_config = LLM_PROVIDER_CONFIGS.get(provider, {})

        self.api_key = api_key or LLM_API_KEY or None
        self.base_url = base_url or self._provider_config.get("base_url", "")
        self.model = model or self._provider_config.get("model", "deepseek-chat")

    @property
    def available(self) -> bool:
        """检查 LLM 是否可用"""
        return bool(self.api_key)

    def configure(
        self,
        api_key: str,
        provider: Optional[str] = None,
        base_url: Optional[str] = None,
        model: Optional[str] = None,
    ):
        """动态配置 LLM 连接参数"""
        self.api_key = api_key
        if provider:
            self.provider = provider
            from config import LLM_PROVIDER_CONFIGS
            self._provider_config = LLM_PROVIDER_CONFIGS.get(provider, {})
            if not base_url:
                self.base_url = self._provider_config.get("base_url", "")
            if not model:
                self.model = self._provider_config.get("model", "deepseek-chat")
        if base_url:
            self.base_url = base_url
        if model:
            self.model = model

    # ── 主入口 ────────────────────────────────

    def extract_certificate_info(
        self,
        text: str,
        image_description: Optional[str] = None,
        max_retries: int = 2,
    ) -> CertificateInfo:
        """
        从 OCR 文本中提取证书结构化信息
        Args:
            text: OCR 识别的原始文本
            image_description: 可选的图片描述（版面分析结果）
            max_retries: LLM 调用失败重试次数
        Returns:
            结构化证书信息
        """
        if not self.available:
            raise RuntimeError(
                "LLM 未配置。请设置环境变量 LLM_API_KEY 或调用 configure() 方法"
            )

        user_prompt = f"请从以下证书OCR文本中提取结构化信息：\n\n```\n{text}\n```"
        if image_description:
            user_prompt += f"\n\n补充信息（版面分析）：\n{image_description}"

        for attempt in range(max_retries + 1):
            try:
                response_json = self._call_llm(
                    system_prompt=self.CERTIFICATE_SYSTEM_PROMPT,
                    user_prompt=user_prompt,
                )
                return self._parse_certificate_response(response_json)
            except Exception as e:
                if attempt < max_retries:
                    logger.warning(
                        f"LLM 调用失败 (attempt {attempt + 1}/{max_retries + 1}): {e}，重试中..."
                    )
                    time.sleep(1.0 * (attempt + 1))
                else:
                    logger.error(f"LLM 调用最终失败: {e}")
                    raise

    def extract_generic(
        self,
        text: str,
        fields: List[str],
        system_prompt: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        通用信息提取
        Args:
            text: 输入文本
            fields: 需要提取的字段列表
            system_prompt: 自定义系统提示
        Returns:
            提取的键值对
        """
        if not self.available:
            raise RuntimeError("LLM 未配置")

        field_schema = {f: "..." for f in fields}
        schema_json = json.dumps(field_schema, ensure_ascii=False, indent=2)

        sp = system_prompt or self.GENERIC_SYSTEM_PROMPT
        up = (
            f"请从以下文本中提取指定信息：\n\n"
            f"文本：\n```\n{text}\n```\n\n"
            f"请按以下JSON格式输出（null表示不存在）：\n```json\n{schema_json}\n```"
        )

        response_json = self._call_llm(sp, up)
        return response_json

    # ── LLM 调用 ──────────────────────────────

    def _call_llm(self, system_prompt: str, user_prompt: str) -> Dict[str, Any]:
        """调用 LLM API"""
        try:
            from openai import OpenAI
        except ImportError:
            raise ImportError("openai 库未安装。请运行: pip install openai")

        client = OpenAI(
            api_key=self.api_key,
            base_url=self.base_url,
        )

        response = client.chat.completions.create(
            model=self.model,
            messages=[
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
            temperature=0.1,
            max_tokens=1024,
            extra_body={"response_format": {"type": "json_object"}}
            if "glm" not in self.provider and "qwen" not in self.provider
            else {},
        )

        content = response.choices[0].message.content
        return self._extract_json(content or "")

    # ── JSON 解析 ─────────────────────────────

    @staticmethod
    def _extract_json(content: str) -> Dict[str, Any]:
        """从 LLM 输出中提取 JSON"""
        # 尝试直接解析
        try:
            return json.loads(content)
        except json.JSONDecodeError:
            pass

        # 尝试提取 ```json ... ``` 代码块中的内容
        import re
        match = re.search(r"```(?:json)?\s*\n?(.*?)\n?```", content, re.DOTALL)
        if match:
            try:
                return json.loads(match.group(1))
            except json.JSONDecodeError:
                pass

        # 尝试找到第一个 { 和最后一个 }
        match = re.search(r"\{.*\}", content, re.DOTALL)
        if match:
            try:
                return json.loads(match.group(0))
            except json.JSONDecodeError:
                pass

        logger.warning(f"无法从 LLM 输出中解析 JSON: {content[:200]}...")
        return {"raw_output": content}

    @staticmethod
    def _parse_certificate_response(data: Dict[str, Any]) -> CertificateInfo:
        """解析 LLM 返回的证书 JSON"""
        # 兼容旧字段名映射
        student_name = data.get("姓名") or data.get("学生姓名")
        competition_name = data.get("竞赛名称")
        award_level = data.get("奖励等级") or data.get("奖项等级")
        student_id = data.get("学号")
        work_name = data.get("作品名称")
        award_date = data.get("获奖时间") or data.get("日期")
        return CertificateInfo(
            competition_name=competition_name,
            student_id=student_id,
            student_name=student_name,
            work_name=work_name,
            award_level=award_level,
            award_date=award_date,
            extra={k: v for k, v in data.items()
                   if k not in ("竞赛名称", "学号", "姓名", "作品名称", "奖励等级", "获奖时间",
                                "学生姓名", "奖项等级", "日期", "指导教师", "学校", "主办单位")},
        )


# ── 模块级便捷函数 ──────────────────────────────

def create_extractor(
    provider: str = "deepseek",
    api_key: Optional[str] = None,
) -> LLMExtractor:
    """创建信息抽取器实例"""
    import os
    if api_key is None:
        api_key = os.getenv("LLM_API_KEY", "")
    return LLMExtractor(provider=provider, api_key=api_key)
