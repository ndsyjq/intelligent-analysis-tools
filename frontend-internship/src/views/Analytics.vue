<template>
  <div class="analytics-page page-card">
    <div class="page-header">
      <h2 class="page-title">实习数据多维分析</h2>
      <p class="page-subtitle">按学期、专业、类型、年级等维度统计实习情况，支持导出 Excel / PDF 报告</p>
    </div>

    <!-- 筛选区 -->
    <section class="page-section">
      <el-card shadow="never" class="section-card">
        <template #header>
          <div class="card-header-row">
            <div class="card-header-title">
              <span class="card-header-icon"><el-icon><Filter /></el-icon></span>
              <span>筛选条件</span>
            </div>
          </div>
        </template>
        <DimensionFilter ref="filterRef" v-model="filters" />
        <div class="toolbar-row">
          <div class="toolbar-group">
            <span class="toolbar-label">查询</span>
            <el-button type="primary" :icon="DataAnalysis" :loading="loading" @click="loadAnalytics">
              开始分析
            </el-button>
            <el-button :icon="RefreshLeft" @click="resetFilters">重置</el-button>
          </div>
          <div class="toolbar-group">
            <span class="toolbar-label">导出</span>
            <el-button type="primary" plain :icon="Document" :loading="exportingWord" @click="handleExportWord">
              质量报告 Word
            </el-button>
            <el-button type="success" plain :icon="Download" :loading="exportingExcel" @click="handleExportExcel">
              Excel
            </el-button>
            <el-button type="warning" plain :icon="Document" :loading="exportingPdf" @click="handleExportPdf">
              PDF
            </el-button>
          </div>
        </div>
      </el-card>
    </section>

    <!-- 空状态 -->
    <div v-if="!loading && !analytics" class="empty-hint">
      <el-icon class="empty-icon"><DataLine /></el-icon>
      <p>暂无分析数据，请调整筛选条件后点击「开始分析」</p>
    </div>

    <template v-if="analytics">
      <!-- 概览指标 -->
      <section class="page-section">
        <div class="section-heading">
          <span class="section-heading-bar" />
          <span class="section-heading-text">数据概览</span>
        </div>
        <el-row :gutter="16" class="summary-row">
          <el-col :xs="24" :sm="8">
            <div class="stat-card animate__animated animate__fadeInUp">
              <div class="stat-inner">
                <div>
                  <div class="label">实习人数</div>
                  <div class="value number-tick">{{ animatedTotalCount }}</div>
                </div>
                <div class="stat-icon icon-count"><el-icon><User /></el-icon></div>
              </div>
            </div>
          </el-col>
          <el-col :xs="24" :sm="8">
            <div class="stat-card animate__animated animate__fadeInUp anim-delay-200">
              <div class="stat-inner">
                <div>
                  <div class="label">总实习天数</div>
                  <div class="value number-tick">{{ animatedTotalDays }}</div>
                </div>
                <div class="stat-icon icon-days"><el-icon><Calendar /></el-icon></div>
              </div>
            </div>
          </el-col>
          <el-col :xs="24" :sm="8">
            <div class="stat-card animate__animated animate__fadeInUp anim-delay-400">
              <div class="stat-inner">
                <div>
                  <div class="label">平均实习天数</div>
                  <div class="value number-tick">{{ animatedAvgDays }}</div>
                </div>
                <div class="stat-icon icon-avg"><el-icon><TrendCharts /></el-icon></div>
              </div>
            </div>
          </el-col>
        </el-row>
      </section>

      <!-- 图表区 -->
      <section v-loading="loading" class="page-section">
        <div class="section-heading">
          <span class="section-heading-bar" />
          <span class="section-heading-text">图表分析</span>
        </div>

        <el-row :gutter="16" class="chart-grid">
          <!-- 专业 Top N -->
          <el-col :span="24">
            <el-card shadow="never" class="chart-card animate__animated animate__fadeInUp">
              <template #header>
                <div class="chart-card-header">
                  <div class="chart-card-title">
                    <span class="chart-card-icon"><el-icon><Histogram /></el-icon></span>
                    <span>按专业统计（Top {{ majorChartCount }} / 共 {{ analytics.byMajor?.length || 0 }}）</span>
                  </div>
                  <span class="chart-card-desc">展示人数最多的前 {{ MAJOR_CHART_TOP_N }} 个专业</span>
                </div>
              </template>
              <StatChart :option="majorBarOption" :height="majorChartHeight" />
            </el-card>
          </el-col>

          <!-- 类型 + 年级 -->
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="chart-card chart-card-fixed animate__animated animate__fadeInUp anim-delay-200">
              <template #header>
                <div class="chart-card-header">
                  <div class="chart-card-title">
                    <span class="chart-card-icon icon-pie"><el-icon><PieChart /></el-icon></span>
                    <span>按实习类型统计</span>
                  </div>
                </div>
              </template>
              <StatChart :option="typePieOption" height="300px" />
            </el-card>
          </el-col>
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="chart-card chart-card-fixed animate__animated animate__fadeInUp anim-delay-300">
              <template #header>
                <div class="chart-card-header">
                  <div class="chart-card-title">
                    <span class="chart-card-icon"><el-icon><Histogram /></el-icon></span>
                    <span>按年级统计</span>
                  </div>
                </div>
              </template>
              <StatChart :option="gradeBarOption" height="300px" />
            </el-card>
          </el-col>

          <!-- 天数分布 + 学期趋势 -->
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="chart-card chart-card-fixed animate__animated animate__fadeInUp anim-delay-400">
              <template #header>
                <div class="chart-card-header">
                  <div class="chart-card-title">
                    <span class="chart-card-icon"><el-icon><Histogram /></el-icon></span>
                    <span>实习天数分布</span>
                  </div>
                </div>
              </template>
              <StatChart :option="durationBarOption" height="300px" />
            </el-card>
          </el-col>
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="chart-card chart-card-fixed animate__animated animate__fadeInUp anim-delay-500">
              <template #header>
                <div class="chart-card-header">
                  <div class="chart-card-title">
                    <span class="chart-card-icon icon-line"><el-icon><TrendCharts /></el-icon></span>
                    <span>按学期统计（平均天数）</span>
                  </div>
                </div>
              </template>
              <StatChart :option="semesterLineOption" height="300px" />
            </el-card>
          </el-col>
        </el-row>
      </section>

      <!-- 明细表格 -->
      <section class="page-section page-section-last">
        <el-card shadow="never" class="section-card">
          <template #header>
            <div class="card-header-row">
              <div class="card-header-title">
                <span class="card-header-icon"><el-icon><Grid /></el-icon></span>
                <span>专业维度明细</span>
                <el-tag size="small" type="info" effect="plain">共 {{ majorTableTotal }} 个专业</el-tag>
              </div>
            </div>
          </template>
          <el-table
            :data="paginatedMajorDetails"
            border
            stripe
            size="small"
            class="detail-table"
            :header-cell-style="headerStyle"
          >
            <el-table-column type="index" label="排名" width="70" align="center" :index="majorIndexMethod" />
            <el-table-column prop="name" label="专业" min-width="220" show-overflow-tooltip />
            <el-table-column prop="count" label="人数" width="100" align="center">
              <template #default="{ row }">
                <span class="cell-highlight">{{ row.count }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="totalDays" label="总天数" width="120" align="center" />
            <el-table-column prop="avgDays" label="平均天数" width="120" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain" type="success">{{ row.avgDays }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="majorTableTotal > majorTablePagination.pageSize" class="pagination-bar">
            <el-pagination
              :current-page="majorTablePagination.pageNum"
              :page-size="majorTablePagination.pageSize"
              :total="majorTableTotal"
              background
              small
              layout="total, prev, pager, next"
              @current-change="handleMajorTablePageChange"
            />
          </div>
        </el-card>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Calendar,
  DataAnalysis,
  DataLine,
  Document,
  Download,
  RefreshLeft,
  TrendCharts,
  User
} from '@element-plus/icons-vue'
import DimensionFilter from '@/components/DimensionFilter.vue'
import StatChart from '@/components/StatChart.vue'
import { useAnimatedNumber } from '@/composables/useAnimatedNumber'
import {
  downloadExportExcel,
  downloadExportPdf,
  downloadExportWord,
  fetchAnalytics
} from '@/api/internship'

const loading = ref(false)
const exportingExcel = ref(false)
const exportingPdf = ref(false)
const exportingWord = ref(false)
const analytics = ref(null)
const filterRef = ref(null)

// 统计数字滚动动画
const animatedTotalCount = useAnimatedNumber(computed(() => analytics.value?.totalCount ?? 0), { duration: 1000, delay: 0 })
const animatedTotalDays = useAnimatedNumber(computed(() => analytics.value?.totalDays ?? 0), { duration: 1000, delay: 150 })
const animatedAvgDays = useAnimatedNumber(computed(() => analytics.value?.avgDays ?? 0), { duration: 1000, delay: 300 })

const headerStyle = {
  background: '#f1f5f9',
  color: '#4b5563',
  fontWeight: 600
}

const filters = reactive({
  semester: '',
  major: '',
  grade: '',
  internshipType: '',
  studentId: '',
  studentName: ''
})

const majorTablePagination = reactive({
  pageNum: 1,
  pageSize: 10
})

const MAJOR_CHART_TOP_N = 15

const chartColors = ['#0d9488', '#14b8a6', '#2dd4bf', '#5eead4', '#f59e0b', '#ef4444']

const barGradient = {
  type: 'linear',
  x: 0, y: 0, x2: 1, y2: 0,
  colorStops: [
    { offset: 0, color: '#0d9488' },
    { offset: 1, color: '#2dd4bf' }
  ]
}

const barGradientVertical = {
  type: 'linear',
  x: 0, y: 0, x2: 0, y2: 1,
  colorStops: [
    { offset: 0, color: '#14b8a6' },
    { offset: 1, color: '#0d9488' }
  ]
}

function buildVerticalBarOption(data, valueKey = 'count') {
  const names = data?.map((d) => d.name) || []
  const values = data?.map((d) => d[valueKey]) || []
  const rotate = names.length > 4 ? 30 : 0
  return {
    color: chartColors,
    tooltip: {
      trigger: 'axis',
      backgroundColor: 'rgba(255,255,255,0.96)',
      borderColor: '#cbd5e1',
      textStyle: { color: '#374151' }
    },
    grid: { left: 48, right: 24, bottom: rotate ? 44 : 32, top: 40 },
    xAxis: {
      type: 'category',
      data: names,
      axisLabel: {
        rotate,
        interval: 0,
        color: '#4b5563',
        formatter: (value) => (value.length > 10 ? `${value.slice(0, 10)}…` : value)
      },
      axisLine: { lineStyle: { color: '#e5e7eb' } }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#e5e7eb', type: 'dashed' } },
      axisLabel: { color: '#6b7280' }
    },
    series: [{
      type: 'bar',
      data: values,
      barMaxWidth: 48,
      itemStyle: { borderRadius: [6, 6, 0, 0], color: barGradientVertical },
      label: { show: true, position: 'top', color: '#4b5563', fontSize: 11 }
    }]
  }
}

function buildHorizontalBarOption(data, valueKey = 'count', topN = MAJOR_CHART_TOP_N) {
  const sliced = (data || []).slice(0, topN)
  const names = sliced.map((d) => d.name)
  const values = sliced.map((d) => d[valueKey])

  return {
    color: chartColors,
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: 'rgba(255,255,255,0.96)',
      borderColor: '#cbd5e1',
      textStyle: { color: '#374151' },
      formatter: (params) => {
        const item = params[0]
        return `${item.name}<br/>人数：<b>${item.value}</b>`
      }
    },
    grid: { left: 12, right: 24, top: 8, bottom: 8, containLabel: true },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#e5e7eb', type: 'dashed' } },
      axisLabel: { color: '#6b7280' }
    },
    yAxis: {
      type: 'category',
      data: names,
      inverse: true,
      axisLabel: {
        color: '#4b5563',
        width: 160,
        overflow: 'truncate',
        formatter: (value) => (value.length > 16 ? `${value.slice(0, 16)}…` : value)
      },
      axisLine: { show: false },
      axisTick: { show: false }
    },
    series: [{
      type: 'bar',
      data: values,
      barMaxWidth: 20,
      itemStyle: { borderRadius: [0, 4, 4, 0], color: barGradient },
      label: { show: true, position: 'right', color: '#4b5563', fontSize: 11 }
    }]
  }
}

function buildGradeBarOption(data) {
  const option = buildVerticalBarOption(data)
  option.xAxis.axisLabel.rotate = 0
  option.grid.bottom = 32
  return option
}

function buildBarOption(data, valueKey = 'count') {
  return buildVerticalBarOption(data, valueKey)
}

function buildPieOption(data) {
  return {
    color: chartColors,
    tooltip: {
      trigger: 'item',
      formatter: '{b}: {c} ({d}%)',
      backgroundColor: 'rgba(255,255,255,0.96)',
      borderColor: '#cbd5e1'
    },
    legend: { bottom: 0, textStyle: { color: '#606266' } },
    series: [{
      type: 'pie',
      radius: ['42%', '68%'],
      center: ['50%', '45%'],
      itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
      label: { color: '#606266' },
      data: (data || []).map((d) => ({ name: d.name, value: d.count }))
    }]
  }
}

function buildLineOption(data) {
  const names = data?.map((d) => d.name) || []
  const values = data?.map((d) => d.avgDays) || []
  return {
    color: chartColors,
    tooltip: {
      trigger: 'axis',
      backgroundColor: 'rgba(255,255,255,0.96)',
      borderColor: '#cbd5e1'
    },
    grid: { left: 48, right: 24, bottom: 32, top: 32 },
    xAxis: {
      type: 'category',
      data: names,
      axisLine: { lineStyle: { color: '#e5e7eb' } },
      axisLabel: { color: '#606266' }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#e5e7eb', type: 'dashed' } },
      axisLabel: { color: '#6b7280' }
    },
    series: [{
      type: 'line',
      data: values,
      smooth: true,
      symbolSize: 8,
      lineStyle: { width: 3 },
      areaStyle: {
        color: {
          type: 'linear',
          x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [
            { offset: 0, color: 'rgba(26, 122, 140, 0.25)' },
            { offset: 1, color: 'rgba(26, 122, 140, 0.02)' }
          ]
        }
      }
    }]
  }
}

const majorBarOption = computed(() => buildHorizontalBarOption(analytics.value?.byMajor))
const typePieOption = computed(() => buildPieOption(analytics.value?.byType))
const gradeBarOption = computed(() => buildGradeBarOption(analytics.value?.byGrade))
const durationBarOption = computed(() => buildBarOption(analytics.value?.byDurationRange))
const semesterLineOption = computed(() => buildLineOption(analytics.value?.bySemester))

const majorChartCount = computed(() =>
  Math.min(analytics.value?.byMajor?.length || 0, MAJOR_CHART_TOP_N)
)

const majorChartHeight = computed(() => {
  const count = majorChartCount.value
  return `${Math.max(280, count * 34 + 40)}px`
})

const majorTableTotal = computed(() => analytics.value?.byMajor?.length || 0)

const paginatedMajorDetails = computed(() => {
  const list = analytics.value?.byMajor || []
  const start = (majorTablePagination.pageNum - 1) * majorTablePagination.pageSize
  return list.slice(start, start + majorTablePagination.pageSize)
})

function majorIndexMethod(index) {
  return (majorTablePagination.pageNum - 1) * majorTablePagination.pageSize + index + 1
}

function handleMajorTablePageChange(page) {
  majorTablePagination.pageNum = page
}

async function loadAnalytics() {
  loading.value = true
  try {
    analytics.value = await fetchAnalytics({ ...filters })
    majorTablePagination.pageNum = 1
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  Object.assign(filters, {
    semester: '',
    major: '',
    grade: '',
    internshipType: '',
    studentId: '',
    studentName: ''
  })
  loadAnalytics()
}

async function handleExportWord() {
  exportingWord.value = true
  try {
    await downloadExportWord({ ...filters })
    ElMessage.success('Word 质量报告已导出')
  } finally {
    exportingWord.value = false
  }
}

async function handleExportExcel() {
  exportingExcel.value = true
  try {
    await downloadExportExcel({ ...filters })
    ElMessage.success('Excel 已导出')
  } finally {
    exportingExcel.value = false
  }
}

async function handleExportPdf() {
  exportingPdf.value = true
  try {
    await downloadExportPdf({ ...filters })
    ElMessage.success('PDF 已导出')
  } finally {
    exportingPdf.value = false
  }
}

onMounted(loadAnalytics)
</script>

<style scoped>
.analytics-page {
  padding: 24px;
}

.page-section {
  margin-bottom: 20px;
}

.page-section-last {
  margin-bottom: 0;
}

.section-heading {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}

.section-heading-bar {
  width: 4px;
  height: 16px;
  border-radius: 2px;
  background: linear-gradient(180deg, var(--primary) 0%, var(--primary-light) 100%);
}

.section-heading-text {
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 4px;
  padding-top: 16px;
  border-top: 1px solid #e5e7eb;
}

.toolbar-group {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.toolbar-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-right: 4px;
}

.summary-row .el-col {
  margin-bottom: 12px;
}

.chart-grid .el-col {
  margin-bottom: 16px;
}

.chart-card {
  height: 100%;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  box-shadow: var(--shadow-sm);
}

.chart-card-fixed {
  min-height: 380px;
}

.chart-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.chart-card-title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.chart-card-icon {
  width: 26px;
  height: 26px;
  border-radius: var(--radius-sm);
  background: var(--primary-soft);
  color: var(--primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
}

.chart-card-icon.icon-pie {
  background: #fef3c7;
  color: #d97706;
}

.chart-card-icon.icon-line {
  background: #d1fae5;
  color: #059669;
}

.chart-card-desc {
  font-size: 12px;
  color: var(--text-secondary);
  font-weight: normal;
}

.detail-table {
  width: 100%;
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #e5e7eb;
}

.cell-highlight {
  font-weight: 600;
  color: var(--primary);
}
</style>
