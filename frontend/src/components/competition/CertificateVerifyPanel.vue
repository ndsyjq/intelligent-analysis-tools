<template>
  <div class="verify-panel" :class="{ 'verify-panel--embedded': embedded }">
    <div class="panel-top">
      <div class="panel-title-wrap">
        <div class="panel-icon">
          <el-icon><DocumentChecked /></el-icon>
        </div>
        <div class="panel-title-block">
          <div class="panel-title">证书识别与比对结果</div>
          <div v-if="extracted" class="panel-subtitle">
            <span v-if="extracted.visionUsed" class="vision-badge">智能视觉识别</span>
            <span>{{ friendlyProvider(extracted.ocrProvider) }}</span>
            <span class="dot">·</span>
            <span>{{ formatTime(extracted.processTimeMs) }}</span>
            <span class="dot">·</span>
            <span>识别可信度 {{ formatConfidence(extracted.ocrConfidence) }}</span>
          </div>
        </div>
      </div>

      <div class="stat-row">
        <div class="stat-chip stat-match">
          <span class="stat-num">{{ matchCount }}</span>
          <span class="stat-label">一致</span>
        </div>
        <div class="stat-chip stat-mismatch">
          <span class="stat-num">{{ mismatchCount }}</span>
          <span class="stat-label">不一致</span>
        </div>
        <div class="stat-chip stat-unknown">
          <span class="stat-num">{{ unrecognizedCount }}</span>
          <span class="stat-label">无法识别</span>
        </div>
      </div>
    </div>

    <div class="status-banner" :class="bannerClass">
      <el-icon class="banner-icon"><component :is="bannerIcon" /></el-icon>
      <span>{{ bannerText }}</span>
    </div>

    <div class="compare-section">
      <div class="section-head">
        <span class="section-title">逐项比对明细</span>
        <span class="section-count">共 {{ compareItems.length }} 项</span>
      </div>

      <div class="compare-list">
        <div
          v-for="(row, idx) in compareItems"
          :key="row.label"
          class="compare-card animate__animated animate__fadeInLeft"
          :class="[`compare-card--${resolveStatus(row)}`, `anim-delay-${(idx % 5 + 1) * 100}`]"
        >
          <div class="compare-card-head">
            <span class="compare-field">{{ row.label }}</span>
            <span class="status-pill" :class="resolveStatus(row)">{{ statusLabel(row) }}</span>
          </div>
          <div class="compare-values">
            <div class="value-block">
              <div class="value-label">教师填报</div>
              <div class="value-text">{{ row.form || '—' }}</div>
            </div>
            <div class="value-divider" />
            <div class="value-block value-block--cert">
              <div class="value-label">证书识别</div>
              <div class="value-text">{{ row.cert || '—' }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div v-if="extracted" class="extract-section">
      <div class="section-head collapsible" @click="detailExpanded = !detailExpanded">
        <span class="section-title">证书信息提取明细</span>
        <el-icon class="collapse-icon" :class="{ expanded: detailExpanded }"><ArrowDown /></el-icon>
      </div>
      <el-collapse-transition>
        <div v-show="detailExpanded" class="extract-body">
          <div class="extract-grid">
            <div v-for="item in extractFields" :key="item.label" class="extract-item">
              <div class="extract-label">{{ item.label }}</div>
              <div class="extract-value" :title="item.value">{{ item.value || '—' }}</div>
            </div>
          </div>
          <div v-if="extracted.rawText" class="raw-text-block">
            <div class="raw-text-title">证书原文内容</div>
            <pre class="raw-text-content">{{ extracted.rawText }}</pre>
          </div>
        </div>
      </el-collapse-transition>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ArrowDown, CircleCheck, DocumentChecked, InfoFilled, WarningFilled } from '@element-plus/icons-vue'

const props = defineProps({
  compareItems: { type: Array, default: () => [] },
  extracted: { type: Object, default: null },
  summary: { type: Object, default: null },
  recognizing: { type: Boolean, default: false },
  embedded: { type: Boolean, default: false }
})

const detailExpanded = ref(false)

const matchCount = computed(() => props.compareItems.filter((item) => resolveStatus(item) === 'match').length)
const mismatchCount = computed(() => props.compareItems.filter((item) => resolveStatus(item) === 'mismatch').length)
const unrecognizedCount = computed(() => props.compareItems.filter((item) => resolveStatus(item) === 'unrecognized').length)

const bannerClass = computed(() => {
  if (mismatchCount.value > 0) return 'banner-warning'
  if (unrecognizedCount.value > 0) return 'banner-info'
  return 'banner-success'
})

const bannerIcon = computed(() => {
  if (mismatchCount.value > 0) return WarningFilled
  if (unrecognizedCount.value > 0) return InfoFilled
  return CircleCheck
})

const bannerText = computed(() => {
  if (mismatchCount.value > 0) {
    return `发现 ${mismatchCount.value} 项信息与填报不一致，请审核确认`
  }
  if (unrecognizedCount.value > 0) {
    return `有 ${unrecognizedCount.value} 项证书信息无法识别，请人工核对`
  }
  return '证书关键信息与教师填报完全一致'
})

const extractFields = computed(() => {
  const e = props.extracted
  if (!e) return []
  return [
    { label: '参赛者', value: e.participantName },
    { label: '学号', value: e.studentId },
    { label: '获奖等级', value: e.awardLevel },
    { label: '竞赛名称', value: e.competitionName },
    { label: '竞赛级别', value: e.competitionLevel },
    { label: '获奖作品', value: e.workName },
    { label: '竞赛组别', value: e.competitionGroup },
    { label: '组队名称', value: e.teamName },
    { label: '指导教师', value: e.supervisor },
    { label: '获奖年度', value: e.awardYear },
    { label: '获奖时间', value: e.awardDate }
  ]
})

function resolveStatus(row) {
  if (row.status) return row.status
  if (row.matched === true) return 'match'
  if (row.matched === false) return 'mismatch'
  return 'unrecognized'
}

function statusLabel(row) {
  const status = resolveStatus(row)
  if (status === 'match') return '一致'
  if (status === 'mismatch') return '不一致'
  return '无法识别'
}

function formatTime(ms) {
  if (ms == null) return '—'
  return `${(ms / 1000).toFixed(1)}s`
}

function formatConfidence(value) {
  if (value == null) return '—'
  return `${(value * 100).toFixed(0)}%`
}

function friendlyProvider(name) {
  if (!name) return '—'
  const map = {
    'PaddleOCR': '文字识别',
    'kimi-k2.6': '智能视觉识别',
    'mock-ocr': '智能识别'
  }
  return map[name] || name
}
</script>

<style scoped>
.verify-panel {
  margin-top: 16px;
  padding: 18px;
  background: #fff;
  border: 1px solid #e8ecf3;
  border-radius: 14px;
}

.verify-panel--embedded {
  margin-top: 0;
  padding: 20px;
  border: 1px solid rgba(255, 255, 255, 0.85);
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.96);
  box-shadow:
    0 12px 32px rgba(79, 63, 120, 0.08),
    0 2px 8px rgba(15, 23, 42, 0.03);
}

.panel-top {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-bottom: 14px;
}

.panel-title-wrap {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.panel-icon {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background: linear-gradient(135deg, var(--primary) 0%, var(--primary-light) 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
}

.panel-title {
  font-size: 15px;
  font-weight: 700;
  color: #1f2937;
  line-height: 1.4;
}

.panel-subtitle {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
}

.vision-badge {
  display: inline-block;
  padding: 1px 8px;
  margin-right: 2px;
  border-radius: 999px;
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
}

.dot {
  color: #d1d5db;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.stat-chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 10px 8px;
  border-radius: 10px;
  border: 1px solid transparent;
}

.stat-num {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.1;
}

.stat-label {
  margin-top: 2px;
  font-size: 12px;
}

.stat-match {
  background: #f0fdf4;
  border-color: #bbf7d0;
  color: #15803d;
}

.stat-mismatch {
  background: #fef2f2;
  border-color: #fecaca;
  color: #b91c1c;
}

.stat-unknown {
  background: #f8fafc;
  border-color: #e2e8f0;
  color: #64748b;
}

.status-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
  margin-bottom: 16px;
}

.banner-icon {
  font-size: 16px;
  flex-shrink: 0;
}

.banner-success {
  background: #f0fdf4;
  color: #15803d;
  border: 1px solid #bbf7d0;
}

.banner-warning {
  background: #fffbeb;
  color: #b45309;
  border: 1px solid #fde68a;
}

.banner-info {
  background: #eff6ff;
  color: #1d4ed8;
  border: 1px solid #bfdbfe;
}

.compare-section {
  margin-bottom: 4px;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-head.collapsible {
  cursor: pointer;
  user-select: none;
  padding: 6px 0;
}

.section-title {
  font-size: 13px;
  font-weight: 700;
  color: #374151;
}

.section-count {
  font-size: 12px;
  color: #9ca3af;
}

.compare-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.compare-card {
  border: 1px solid #e5e7eb;
  border-radius: 12px;
  overflow: hidden;
  background: #fff;
}

.compare-card--match {
  border-left: 3px solid #22c55e;
}

.compare-card--mismatch {
  border-left: 3px solid #ef4444;
  background: #fffcfc;
}

.compare-card--unrecognized {
  border-left: 3px solid #94a3b8;
  background: #fafbfc;
}

.compare-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 14px 8px;
  border-bottom: 1px solid #f1f5f9;
}

.compare-field {
  font-size: 13px;
  font-weight: 700;
  color: #334155;
}

.status-pill {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  flex-shrink: 0;
}

.status-pill.match {
  background: #dcfce7;
  color: #15803d;
}

.status-pill.mismatch {
  background: #fee2e2;
  color: #b91c1c;
}

.status-pill.unrecognized {
  background: #e2e8f0;
  color: #475569;
}

.compare-values {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  gap: 0;
}

.value-block {
  padding: 10px 14px 12px;
  min-width: 0;
}

.value-block--cert {
  background: rgba(79, 107, 237, 0.04);
}

.value-label {
  font-size: 11px;
  color: #94a3b8;
  margin-bottom: 4px;
  font-weight: 500;
}

.value-text {
  font-size: 13px;
  color: #1e293b;
  line-height: 1.55;
  word-break: break-word;
}

.value-block--cert .value-text {
  color: var(--primary);
  font-weight: 500;
}

.value-divider {
  width: 1px;
  background: #f1f5f9;
}

.extract-section {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid #eef1f6;
}

.collapse-icon {
  transition: transform 0.2s;
  color: #9ca3af;
}

.collapse-icon.expanded {
  transform: rotate(180deg);
}

.extract-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.extract-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.raw-text-block {
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 12px;
}

.raw-text-title {
  font-size: 12px;
  font-weight: 600;
  color: #6b7280;
  margin-bottom: 8px;
}

.raw-text-content {
  margin: 0;
  max-height: 160px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 12px;
  line-height: 1.6;
  color: #374151;
  font-family: inherit;
}

.extract-item {
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 8px 10px;
  min-width: 0;
}

.extract-label {
  font-size: 11px;
  color: #9ca3af;
  margin-bottom: 3px;
}

.extract-value {
  font-size: 13px;
  color: #1f2937;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
