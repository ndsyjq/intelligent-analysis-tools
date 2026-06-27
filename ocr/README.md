# OCR 证书识别服务

竞赛获奖证书 OCR 微服务，供 Java / Vue 等业务系统通过 HTTP 调用。

**版本：v2.1.0**

## 项目结构

```
ocr/
├── main.py              # 服务入口
├── config.py            # 配置
├── requirements.txt     # 依赖
├── .env.example         # 环境变量模板
├── api/
│   └── ocr_routes.py    # REST 接口
├── ocr_engine/          # OCR 引擎
│   ├── pipeline.py      # 流水线
│   ├── cloud_ocr.py     # 云端视觉识别（默认）
│   ├── rule_engine.py   # 规则归一化
│   └── ...
└── ocr_rules.yaml       # 归一化规则
```

## 快速启动

```bash
pip install -r requirements.txt
copy .env.example .env    # 填入 CLOUD_OCR_API_KEY
python main.py            # http://localhost:8000
```

- Swagger 文档：http://localhost:8000/docs
- 健康检查：http://localhost:8000/api/ocr/health

## 环境变量

| 变量 | 说明 | 默认值 |
|------|------|--------|
| `CLOUD_OCR_API_KEY` | Kimi 等云端 OCR Key | — |
| `CLOUD_OCR_ONLY` | 纯云端模式 | `true` |
| `SERVER_PORT` | 服务端口 | `8000` |

完整列表见 [.env.example](.env.example)。

## API 接口

Base URL：`http://localhost:8000`

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/ocr/recognize` | 上传证书识别 |
| POST | `/api/ocr/match` | 模糊文本比对 |
| POST | `/api/ocr/extract` | 从文本提取字段 |
| GET | `/api/ocr/health` | 健康检查 |

### POST `/api/ocr/recognize`

**请求**：`multipart/form-data`

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `file` | file | ✅ | jpg/png/pdf 等 |
| `cloud_only` | bool | ❌ | 默认 `true`，纯云端识别 |

**响应示例**：

```json
{
  "success": true,
  "structured_info": {
    "competition_year": "2025年度",
    "competition_name": "中国国际大学生创新大赛",
    "competition_level": "国家级",
    "student_name": "张三",
    "award_work": "智慧颐养平台",
    "award_level": "一等奖",
    "teachers": ["王老师", "刘老师"],
    "competition_group": "职教赛道",
    "team_name": "创新队",
    "award_date": "2025年6月"
  },
  "processing_time": 4.2,
  "error_message": null
}
```

**字段说明**：

| JSON 字段 | 说明 |
|-----------|------|
| `competition_year` | 竞赛年度 |
| `competition_name` | 竞赛名称 |
| `competition_level` | 国家级 / 省级 / 校级 |
| `student_name` | 获奖人姓名 |
| `award_work` | 获奖作品 |
| `award_level` | 特等奖 / 一等奖 / 二等奖 / 三等奖 / 优秀奖 |
| `teachers` | 指导教师（数组） |
| `competition_group` | 竞赛组别 |
| `team_name` | 组队名称 |
| `award_date` | 获奖时间 |

### cURL 测试

```bash
curl -X POST http://localhost:8000/api/ocr/recognize \
  -F "file=@certificate.jpg"
```

## Java 后端对接

```
Vue → Java Spring Boot → 本 OCR 服务
```

Vue **不要**直接调 OCR 服务（API Key 不能暴露到前端）。Java 转发文件即可：

```java
// WebClient 转发 multipart
webClient.post()
    .uri("/api/ocr/recognize?cloud_only=true")
    .body(BodyInserters.fromMultipartData("file", file.getResource()))
    .retrieve()
    .bodyToMono(OcrResponse.class)
    .block();
```

建议超时 **120 秒**，生产环境 OCR 服务部署在内网。

## 部署建议

- OCR 服务独立部署，与 Java 后端内网通信
- 配置 `CLOUD_OCR_API_KEY` 后无需安装 PaddleOCR（默认云端模式）
- 如需离线识别，设 `CLOUD_OCR_ONLY=false` 并安装 PaddleOCR 依赖
