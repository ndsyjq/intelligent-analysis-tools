# 智能分析工具

Spring Boot 统一后端 + **两个独立前端**（竞赛 / 实习）。

## 目录

```
智能分析工具/
├── backend/               # 统一后端（竞赛 + 实习 API 分模块）
├── frontend/              # 竞赛前端 → :5173
└── frontend-internship/   # 实习前端 → :5174
```

## 启动

### 1. MySQL

确保 MySQL 8 已运行，修改 `backend/src/main/resources/application.yml` 中的数据库密码。

### 2. 后端

```bash
cd backend
mvn spring-boot:run
```

- 竞赛 API：`/api/competition/**`
- 实习 API：`/api/internship/**`

### 3. 竞赛前端

```bash
cd frontend
npm install
npm run dev
```

访问 http://localhost:5173

### 4. 实习前端

```bash
cd frontend-internship
npm install
npm run dev
```

访问 http://localhost:5174

## 模块说明

| 板块 | 前端 | 核心能力 |
|------|------|----------|
| 竞赛 | `frontend/` | 获奖录入、证书 OCR 识别、智能审核 |
| 实习 | `frontend-internship/` | Excel 导入、多维分析、图表、导出 |

两个前端互不依赖，可独立部署；后端按 `module/competition` 与 `module/internship` 分包，互不混用。
