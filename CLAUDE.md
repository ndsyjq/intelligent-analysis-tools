# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

智能分析工具 — a university academic management platform with two modules: **Competition Management** (竞赛) and **Internship Analysis** (实习). One Spring Boot 3.2 backend serves two independent Vue 3 + Element Plus + Vite frontends.

## Commands

### Backend (`backend/`)

```bash
# Start development server (port 8080)
cd backend && mvn spring-boot:run

# Package for production (skip tests)
cd backend && mvn -DskipTests package
# Output: backend/target/ai-analysis-1.0.0.jar
```

### Competition Frontend (`frontend/`)

```bash
cd frontend
npm install              # first time only
npm run dev              # dev server → http://localhost:5173
npm run build            # production build → frontend/dist/
```

### Internship Frontend (`frontend-internship/`)

```bash
cd frontend-internship
npm install              # first time only
npm run dev              # dev server → http://localhost:5174
npm run build            # production build → frontend-internship/dist/
```

### Database Setup

```bash
# Competition module — manual initialization with demo data
mysql -u root -p ai_analysis < backend/src/main/resources/schema.sql
mysql -u root -p ai_analysis < backend/src/main/resources/data.sql

# Internship tables are auto-created on backend startup via InternshipSchemaInitializer
```

## Architecture

```
frontend (Vue 3, :5173) ──┐
                            ├──▶ backend/ (Spring Boot, :8080) ──▶ MySQL 8 (ai_analysis)
frontend-internship (:5174)─┘                    │
                                                 ├──▶ OCR Service (optional, :8001)
                                                 └──▶ LLM API (Kimi/OpenAI-compatible)
```

Both frontends use Vite proxy to forward `/api` → `http://localhost:8080`. They share the same backend but are completely independent of each other.

## Backend Package Structure

```
com.edu.aianalysis
├── AiAnalysisApplication           # Spring Boot entry point
├── common/
│   ├── ApiResponse<T>              # Unified response: {code, message, data} — static ok()/fail()
│   ├── PageResult<T>               # Paginated response: {records, total, pageNum, pageSize}
│   ├── BusinessException           # Runtime exception → 500 in GlobalExceptionHandler
│   └── GlobalExceptionHandler      # @RestControllerAdvice — catches BusinessException + Exception
├── config/
│   ├── AppProperties               # @ConfigurationProperties("app") — uploadDir, corsOrigins, etc.
│   ├── MybatisPlusConfig           # MapperScan + pagination interceptor (MySQL)
│   ├── InternshipSchemaInitializer # ApplicationRunner — CREATE TABLE IF NOT EXISTS on startup
│   ├── CorsConfig                  # CORS allowlist from AppProperties
│   ├── JacksonConfig               # Date format, timezone, non_null serialization
│   └── WebClientConfig             # WebClient.Builder bean for HTTP calls
├── integration/
│   ├── llm/
│   │   ├── LlmClient               # OCR text → rule extraction → LLM chat completion fallback
│   │   ├── KimiVisionClient        # Direct vision API (image/PDF) with rate limiting, retries, image resizing
│   │   ├── LlmProperties           # @ConfigurationProperties("llm") — baseUrl, apiKey, model, visionModel
│   │   ├── CertificateExtractResult        # POJO for extracted certificate fields
│   │   ├── CertificateExtractSanitizer     # Post-processing: normalize names, deduplicate, trim
│   │   └── CertificateExtractionPrompt     # Static prompt strings for structured extraction
│   └── ocr/
│       ├── OcrClient               # POST file to OCR service, fallback to mock
│       ├── OcrProperties           # @ConfigurationProperties("ocr") — baseUrl, path, apiKey
│       └── OcrResult               # POJO: {fullText, lines[], confidence, provider, mock}
├── module/competition/
│   ├── controller/CompetitionController   # /api/competition/** REST endpoints
│   ├── entity/CompetitionAward            # Table: competition_award
│   ├── entity/CertificateExtraction       # Table: certificate_extraction (OCR/LLM results)
│   ├── service/CompetitionService         # CRUD, certificate upload, batch upload, audit
│   ├── service/CertificateRecognitionService  # Core pipeline: save → OCR → LLM → compare → persist
│   ├── service/CertificateCompareService  # 10-field fuzzy comparison engine (Levenshtein, regex)
│   ├── service/AwardExcelService          # Excel import/export (Apache POI)
│   └── mapper/                            # MyBatis-Plus BaseMapper
└── module/internship/
    ├── controller/InternshipController     # /api/internship/** REST endpoints
    ├── entity/InternshipRecord             # Table: internship_record
    ├── entity/InternshipImportError        # Table: internship_import_error
    ├── service/InternshipRecordService     # CRUD with Multi-dimension filtering + GradeNormalizer
    ├── service/InternshipAnalyticsService  # Multi-dimension aggregation (by semester/major/type/grade)
    ├── service/InternshipExcelService      # Template download, batch import with validation
    ├── service/InternshipExportService     # Excel (Apache POI) + PDF (OpenPDF) export
    ├── service/InternshipWordReportService # Word report from template with placeholder replacement
    ├── service/InternshipImportErrorService # Import error log queries
    ├── util/GradeNormalizer                # "2024级" ↔ "2024" normalization
    ├── util/WordTemplateUtils              # .docx placeholder replacement + table row filling
    └── mapper/                             # MyBatis-Plus BaseMapper
```

## Key Architectural Patterns

### Competition Recognition Pipeline

```
Upload Certificate → OCR (Kimi Vision or external OCR service)
    → Rule Engine (regex extraction of 7 fields with 0.65 confidence)
    → LLM Augmentation (chat completion, only if fields incomplete, 0.88 confidence)
    → Sanitizer (normalize names, merge duplicates, trim whitespace)
    → Compare Service (10-field fuzzy comparison: Levenshtein ≤ 0.72 threshold)
    → Persist to certificate_extraction table
    → Return VerifyResponse with compareItems + summary
```

**Fallback chain**: Kimi Vision (preferred) → OCR + LLM text → Mock OCR with rule extraction (no API key needed)

**Reuse optimization**: If the same certificate file is shared across multiple awards, `tryReuseSiblingExtraction()` skips re-recognition and only re-runs comparison.

### Internship Data Flow

```
Excel Template Download → User fills data → Batch Import (with validation)
    → Store valid records, log errors → Analytics (multi-dimension aggregation)
    → Export: Excel (multi-sheet), PDF (OpenPDF with Chinese font), Word (.docx template)
```

### API Response Convention

All endpoints return `ApiResponse<T>` with static factory methods:
- Success: `ApiResponse.ok(data)` — code=200, wraps data
- Error: `ApiResponse.fail(message)` — code=500
- Frontend `request.js` interceptor unwraps `res.data` on code=200, shows `ElMessage.error` on non-200

### Database Strategy

- Competition tables (`competition_award`, `certificate_extraction`) defined in `schema.sql` + demo data in `data.sql`
- Internship tables (`internship_record`, `internship_import_error`) auto-created via `InternshipSchemaInitializer` using `CREATE TABLE IF NOT EXISTS`
- MyBatis-Plus with `map-underscore-to-camel-case: true`, `id-type: auto`

## Configuration

Main config: `backend/src/main/resources/application.yml`

Local overrides (not committed): `backend/src/main/resources/application-local.yml` — imported via `spring.config.import: optional:classpath:application-local.yml`

Secrets via environment variables (recommended):
- `LLM_API_KEY`, `LLM_BASE_URL`, `LLM_MODEL`, `LLM_VISION_MODEL` — LLM/Kimi config
- `OCR_BASE_URL`, `OCR_API_KEY` — OCR service config

When no API keys are configured, OCR falls back to mock mode (`ocr.mock-when-unavailable: true`), but LLM does not mock by default.

## Frontend Structure

Both frontends share the same pattern:

```
src/
├── api/           # Axios API call functions (one file per module)
├── components/    # Reusable components (competition frontend has competition/ subdir)
├── layout/        # MainLayout.vue with sidebar navigation
├── mock/          # Static config (options, mock data, comparison logic — competition only)
├── router/        # Vue Router with lazy-loaded views
├── styles/        # Global CSS
├── utils/         # request.js — Axios instance with interceptor
└── views/         # Page-level components (competition: competition/ subdir)
```

### Frontend API Differences

- **Competition frontend**: `request.js` timeout=60s, imports mock functions from `@/mock/competition.js` for frontend-only demo
- **Internship frontend**: `request.js` timeout=120s, no mock layer — fully backend-driven

## Word Report Template

`backend/src/main/resources/templates/internship-quality-report-template.docx` — placeholder-based template for Word export. `InternshipWordReportService` replaces placeholders like `"2.学年学期："`, `"专业对口实习岗位____人"`, etc., and fills tables via `WordTemplateUtils.fillTableRows()`. When modifying the template, keep placeholder keys in sync with the service code.

## Key Files to Update Together

- Adding a competition API field: Entity → DTO → Mapper → Service (toResponse/copyMaterial) → Controller → Frontend API + View
- Adding an internship dimension: `InternshipAnalyticsService.analyze()` → `InternshipAnalyticsResponse.DimensionStat` → Frontend analytics view + export services
- Changing the Word template placeholders: Template file + `InternshipWordReportService.fillDocument()` replacements map
