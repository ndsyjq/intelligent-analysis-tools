# 实习智能分析 — 独立前端

与竞赛板块完全分离的 Vue 3 前端，对接同一后端的 `/api/internship/**` 接口。

## 启动

```bash
cd frontend-internship
npm install
npm run dev
```

访问 http://localhost:5174

## 功能

- **Excel 导入**：模板下载、批量导入、自动解析表头、自动计算实习天数
- **数据分析**：按学期/专业/类型/年级多维统计，ECharts 图表展示
- **结果导出**：Excel、PDF

## 与竞赛前端的关系

| 项目 | 端口 | API 前缀 |
|------|------|----------|
| `frontend/`（竞赛） | 5173 | `/api/competition/*` |
| `frontend-internship/`（实习） | 5174 | `/api/internship/*` |

后端统一运行在 `http://localhost:8080`。
