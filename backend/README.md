# 竞赛板块后端

Spring Boot 3 + MyBatis-Plus + MySQL，对接竞赛前端，集成 **OCR API** 与 **大模型 API**。

## 环境要求

- JDK 17+
- Maven 3.9+
- MySQL 8.x

## 快速启动

### 1. 配置 MySQL

默认连接（可在 `application.yml` 修改）：

```yaml
url: jdbc:mysql://localhost:3306/ai_analysis
username: root
password: root
```

启动时会 **自动建库、建表、插入演示数据**（`schema.sql` + `data.sql`）。

### 2. 配置 API Key（可选）

未配置时使用 **mock-ocr + 规则抽取**，仍可完整演示。

```bash
# Windows PowerShell
$env:LLM_API_KEY="your-key"
$env:LLM_BASE_URL="https://api.deepseek.com"
$env:OCR_BASE_URL="http://localhost:8001"
```

### 3. 启动

```bash
cd backend
mvn spring-boot:run
```

服务地址：http://localhost:8080

## 项目结构

```
com.edu.aianalysis
├── common/              # 统一响应、异常
├── config/              # CORS、MyBatis、WebClient
├── integration/
│   ├── ocr/             # OCR API 客户端
│   └── llm/             # 大模型 API 客户端
└── module/competition/
    ├── controller/      # REST 接口
    ├── service/         # 业务逻辑
    ├── mapper/          # 数据访问
    ├── entity/          # 实体
    └── dto/             # 传输对象
```

## API 列表

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/competition/awards` | 查询获奖列表 |
| GET | `/api/competition/awards/{id}` | 详情 |
| GET | `/api/competition/stats` | 审核统计 |
| PUT | `/api/competition/awards/{id}/material` | 保存佐证材料 |
| POST | `/api/competition/awards/{id}/recognize` | 上传证书并 OCR+LLM 识别比对 |
| GET | `/api/competition/awards/{id}/verify` | 获取识别比对结果 |
| PUT | `/api/competition/awards/{id}/audit` | 审核通过/驳回 |

## 识别流水线

1. **OCR API** 提取证书全文（失败则 mock）
2. **规则引擎** 从 OCR 文本抽取 7 项关键字段
3. **大模型 API** 在规则不完整时补强（需配置 API Key）
4. **比对引擎** 与教师填报数据逐项比对
5. 结果写入 `certificate_extraction` 表

## OCR 服务约定

POST `{OCR_BASE_URL}/ocr/recognize`，multipart 字段 `file`，响应示例：

```json
{
  "fullText": "证书全文...",
  "confidence": 0.95,
  "provider": "paddle",
  "lines": [{"text": "一等奖", "confidence": 0.96}]
}
```

## 前后端联调

```bash
# 终端1 - 后端
cd backend && mvn spring-boot:run

# 终端2 - 前端
cd frontend && npm run dev
```

前端已通过 Vite 代理 `/api` → `http://localhost:8080`。
