# 智能分析工具

面向高校教务场景的 **竞赛管理** 与 **实习分析** 一体化平台。采用 Spring Boot 统一后端 + 两个独立 Vue 3 前端，模块解耦、可分别部署。

## 功能概览

| 板块 | 典型场景 | 核心能力 |
|------|----------|----------|
| **竞赛** | 学科竞赛获奖审核 | 获奖录入与查询、Excel 批量导入、证书 OCR + 大模型识别、字段比对、智能审核 |
| **实习** | 实习实践质量分析 | Excel 模板导入、多维统计与 ECharts 图表、Excel / PDF / Word 报告导出 |

## 技术栈

| 层级 | 竞赛 | 实习 | 共用 |
|------|------|------|------|
| 前端 | Vue 3 + Element Plus + Vite | Vue 3 + Element Plus + ECharts + Vite | Axios、Vue Router |
| 后端 | — | — | Spring Boot 3.2、MyBatis-Plus、MySQL 8 |
| 智能能力 | OCR API + 大模型（Kimi / OpenAI 兼容） | — | 规则引擎 + LLM 补强 |

## 架构

```
┌─────────────────┐     ┌──────────────────────┐     ┌─────────────────┐
│  frontend/      │     │                      │     │  OCR 服务       │
│  竞赛前端 :5173  │────▶│  backend/ :8080      │────▶│  (可选)         │
└─────────────────┘     │                      │     └─────────────────┘
                        │  /api/competition/** │
┌─────────────────┐     │  /api/internship/**  │     ┌─────────────────┐
│ frontend-       │────▶│                      │────▶│  大模型 API     │
│ internship/     │     │                      │     │  (可选)         │
│ 实习前端 :5174   │     └──────────┬───────────┘     └─────────────────┘
└─────────────────┘                │
                                   ▼
                            MySQL (ai_analysis)
```

两个前端互不依赖，共用同一后端；后端按 `module/competition` 与 `module/internship` 分包，业务逻辑互不混用。

## 目录结构

```
intelligent-analysis-tools/
├── backend/                    # 统一后端
│   ├── src/main/java/.../
│   │   ├── module/competition/ # 竞赛模块（Controller / Service / Mapper）
│   │   ├── module/internship/  # 实习模块
│   │   └── integration/        # OCR、LLM 外部集成
│   └── src/main/resources/
│       ├── application.yml     # 主配置
│       ├── schema.sql          # 竞赛表结构 + 演示数据脚本
│       └── templates/          # Word 报告模板
├── frontend/                   # 竞赛前端 → http://localhost:5173
├── frontend-internship/        # 实习前端 → http://localhost:5174
└── scripts/                    # 辅助脚本
```

## 环境要求

- **JDK** 17+
- **Maven** 3.9+
- **Node.js** 18+（推荐 LTS）
- **MySQL** 8.x

## 快速启动

### 1. 准备数据库

确保 MySQL 已运行。修改 `backend/src/main/resources/application.yml` 中的连接信息（默认 `root` / `123456`，库名 `ai_analysis`）。

首次启动前，在 MySQL 中执行初始化脚本（竞赛演示数据）：

```bash
mysql -u root -p ai_analysis < backend/src/main/resources/schema.sql
mysql -u root -p ai_analysis < backend/src/main/resources/data.sql
```

> 实习相关表（`internship_record` 等）会在后端启动时通过 `InternshipSchemaInitializer` 自动创建，无需手动执行。

### 2. 启动后端

```bash
cd backend
mvn spring-boot:run
```

服务地址：http://localhost:8080

- 竞赛 API：`/api/competition/**`
- 实习 API：`/api/internship/**`

### 3. 启动竞赛前端

```bash
cd frontend
npm install
npm run dev
```

访问 http://localhost:5173

### 4. 启动实习前端

```bash
cd frontend-internship
npm install
npm run dev
```

访问 http://localhost:5174

### 一键联调（三个终端）

```bash
# 终端 1 — 后端
cd backend && mvn spring-boot:run

# 终端 2 — 竞赛
cd frontend && npm run dev

# 终端 3 — 实习
cd frontend-internship && npm run dev
```

前端已通过 Vite 代理将 `/api` 转发至 `http://localhost:8080`，无需额外配置跨域。

## 页面与演示流程

### 竞赛（`:5173`）

| 路由 | 页面 | 说明 |
|------|------|------|
| `/competition/award-entry` | 录入获奖信息 | 查询、更改材料、证书识别 |
| `/competition/award-query` | 获奖信息查询 | 多条件检索 |
| `/competition/verify-audit` | 证书智能审核 | 审核统计、比对详情、通过/驳回 |

**推荐演示路径：**

1. 进入「录入获奖信息」→ 点击某行「更改材料」
2. 上传竞赛证书 → 点击「智能识别证书」
3. 查看 OCR + 大模型抽取结果与填报字段比对
4. 进入「证书智能审核」完成批量审核

### 实习（`:5174`）

| 路由 | 页面 | 说明 |
|------|------|------|
| `/internship/import` | Excel 导入 | 模板下载、批量导入、错误记录查询 |
| `/internship/analytics` | 数据分析 | 学期/专业/类型/年级多维筛选，图表展示，导出报告 |

**推荐演示路径：**

1. 下载导入模板 → 填写实习数据 → 上传导入
2. 进入「数据分析」→ 切换维度查看 ECharts 图表
3. 导出 Excel / PDF / Word（实习实践质量报告）

## API 速查

### 竞赛 `/api/competition`

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/awards` | 分页查询获奖列表 |
| POST | `/awards` | 新增获奖记录 |
| GET | `/awards/import/template` | 下载 Excel 导入模板 |
| POST | `/awards/import` | 批量导入 |
| GET | `/stats` | 审核统计 |
| POST | `/awards/{id}/recognize` | 上传证书并 OCR + LLM 识别比对 |
| GET | `/awards/{id}/verify` | 获取识别比对结果 |
| PUT | `/awards/{id}/audit` | 审核通过 / 驳回 |

### 实习 `/api/internship`

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/records` | 分页查询实习记录 |
| GET | `/analytics` | 多维统计分析 |
| GET | `/filters/{field}` | 筛选项（学期、专业等） |
| GET | `/import/template` | 下载导入模板 |
| POST | `/import` | Excel 批量导入 |
| GET | `/import/errors` | 导入错误记录 |
| GET | `/export/excel` | 导出 Excel |
| GET | `/export/pdf` | 导出 PDF 报告 |
| GET | `/export/word` | 导出 Word 质量报告 |

完整接口说明见 [`backend/README.md`](backend/README.md)。

## 配置说明

### 数据库

`backend/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/ai_analysis?createDatabaseIfNotExist=true
    username: root
    password: 123456   # 按本地环境修改
```

### OCR 与大模型（可选）

未配置 API Key 时，OCR 可回退到 **mock 模式**（`ocr.mock-when-unavailable: true`），竞赛识别流程仍可本地演示。

**方式一：环境变量（推荐）**

```powershell
# Windows PowerShell
$env:LLM_API_KEY="your-key"
$env:LLM_BASE_URL="https://api.moonshot.cn/v1"
$env:OCR_BASE_URL="http://localhost:8001"
```

**方式二：本地配置文件**

复制并编辑 `backend/src/main/resources/application-local.yml`（已在 `.gitignore` 中，不会提交）：

```yaml
llm:
  api-key: sk-xxx
ocr:
  base-url: http://localhost:8001
```

### 竞赛识别流水线

```
上传证书 → OCR 提取全文 → 规则引擎抽取字段 → LLM 补强（可选）→ 与填报数据比对 → 写入审核结果
```

## 生产构建

```bash
# 后端打包
cd backend && mvn -DskipTests package
# 产物：backend/target/ai-analysis-1.0.0.jar

# 竞赛前端
cd frontend && npm run build
# 产物：frontend/dist/

# 实习前端
cd frontend-internship && npm run build
# 产物：frontend-internship/dist/
```

部署时将两个 `dist/` 目录分别托管至 Nginx 等静态服务器，并将 `/api` 反向代理至后端 `8080` 端口即可。

## 子项目文档

| 文档 | 内容 |
|------|------|
| [`backend/README.md`](backend/README.md) | 后端结构、竞赛 API 详情、OCR 协议约定 |
| [`frontend/README.md`](frontend/README.md) | 竞赛前端页面与演示说明 |
| [`frontend-internship/README.md`](frontend-internship/README.md) | 实习前端功能说明 |

## 注意事项

- `application-local.yml`、`.env` 等含密钥的文件请勿提交至 Git
- `backend/uploads/` 为证书上传目录，已在 `.gitignore` 中忽略
- Word 报告依赖 `backend/src/main/resources/templates/internship-quality-report-template.docx`，修改模板时需同步更新 `InternshipWordReportService` 中的占位符键
