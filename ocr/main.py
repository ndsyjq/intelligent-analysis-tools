"""
FastAPI OCR 证书识别系统

启动方式:
    python main.py
    或
    uvicorn main:app --host 0.0.0.0 --port 8000 --reload

API 文档:
    http://localhost:8000/docs
    http://localhost:8000/redoc
"""

import logging

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from api.ocr_routes import router as ocr_router

# 配置日志
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
    datefmt="%Y-%m-%d %H:%M:%S",
)
logger = logging.getLogger("main")

# ── FastAPI 应用 ─────────────────────────────────

app = FastAPI(
    title="OCR 证书识别系统",
    description="""
## 功能模块

### 📷 OCR 证书识别
上传证书图片/PDF，自动预处理 + OCR 识别 + 版面分析 + 结构化提取

- 支持 JPG/PNG/PDF 等格式
- 预处理：去噪、旋转校正、去阴影、去红章、增强
- OCR：PaddleOCR 中文识别
- 版面分析：PP-Structure 文档区域检测
- 信息抽取：大模型提取姓名/竞赛/奖项等结构化字段

### 🔍 智能比对
模糊匹配文本，处理 "张三" vs "张 三" 等场景

### 📐 规则引擎
可配置的文本标准化规则（奖项归一化、竞赛名称统一等）

### 🤖 支持的大模型
- DeepSeek (deepseek-chat)
- Qwen (通义千问)
- GLM (智谱清言)
- OpenAI 兼容 API
""",
    version="2.1.0",
    docs_url="/docs",
    redoc_url="/redoc",
)

# ── CORS ─────────────────────────────────────────

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ── 注册路由 ────────────────────────────────────

app.include_router(ocr_router)

# ── 根路由 ──────────────────────────────────────


@app.get("/")
async def root():
    """API 根路径"""
    return {
        "service": "OCR 证书识别系统",
        "version": "2.1.0",
        "docs": "/docs",
        "endpoints": {
            "ocr_recognize": "POST /api/ocr/recognize",
            "smart_match": "POST /api/ocr/match",
            "extract_info": "POST /api/ocr/extract",
            "get_rules": "GET /api/ocr/rules",
            "update_rules": "POST /api/ocr/rules",
            "health": "GET /api/ocr/health",
            "llm_providers": "GET /api/ocr/llm/providers",
        },
    }


# ── 启动入口 ────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    from config import SERVER_HOST, SERVER_PORT

    logger.info(f"启动 OCR 证书识别系统 http://{SERVER_HOST}:{SERVER_PORT}")
    logger.info(f"API 文档: http://{SERVER_HOST}:{SERVER_PORT}/docs")

    uvicorn.run(
        "main:app",
        host=SERVER_HOST,
        port=SERVER_PORT,
        reload=True,
        log_level="info",
    )
