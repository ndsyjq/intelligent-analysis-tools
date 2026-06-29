<template>
  <div class="import-page page-card animate__animated animate__fadeInUp">
    <div class="page-header">
      <h2 class="page-title">实习信息 Excel 导入</h2>
      <p class="page-subtitle">下载标准模板、批量上传实习数据，系统自动解析表头并计算实习天数</p>
    </div>

    <el-card shadow="never" class="section-card upload-card animate__animated animate__fadeInUp anim-delay-200" :class="{ 'is-collapsed': !uploadExpanded }">
      <template #header>
        <div class="card-header-row upload-header" @click="uploadExpanded = !uploadExpanded">
          <div class="card-header-title">
            <span class="card-header-icon"><el-icon><UploadFilled /></el-icon></span>
            <span>批量导入</span>
            <span v-if="!uploadExpanded" class="collapse-hint">点击展开</span>
            <el-tag v-if="selectedFileName && !uploadExpanded" size="small" type="info" effect="plain" class="header-file-tag">
              {{ selectedFileName }}
            </el-tag>
            <el-tag v-if="importResult && !uploadExpanded" size="small" :type="importResult.failCount > 0 ? 'warning' : 'success'" effect="plain">
              成功 {{ importResult.successCount }} / 失败 {{ importResult.failCount }}
            </el-tag>
          </div>
          <el-icon class="collapse-arrow" :class="{ expanded: uploadExpanded }">
            <ArrowDown />
          </el-icon>
        </div>
      </template>

      <el-collapse-transition>
        <div v-show="uploadExpanded" class="upload-card-body">
      <el-alert type="info" :closable="false" show-icon class="tip-alert">
        支持 .xlsx / .xls 格式，系统会自动识别表头并解析字段，根据起止日期自动计算实习天数。
      </el-alert>

      <el-upload
        drag
        :auto-upload="false"
        :show-file-list="false"
        accept=".xlsx,.xls"
        @change="handleFileChange"
        class="upload-zone-wrapper"
      >
        <div class="upload-zone" :class="{ 'has-file': selectedFile }">
          <div class="upload-zone-icon">
            <el-icon><UploadFilled /></el-icon>
          </div>
          <div class="upload-zone-title">
            {{ selectedFile ? '已选择文件，可开始导入' : '拖拽 Excel 文件到此处，或点击上传' }}
          </div>
          <div class="upload-zone-desc">
            建议先下载标准模板填写，确保字段格式正确 · 支持 .xlsx / .xls
          </div>
          <div class="upload-actions-row">
            <el-button type="primary" plain :loading="downloading" @click.stop="handleDownloadTemplate">
              <el-icon class="btn-icon"><Download /></el-icon>
              下载导入模板
            </el-button>
            <el-button
              type="success"
              :loading="importing"
              :disabled="!selectedFile"
              @click.stop="handleImport"
            >
              <el-icon class="btn-icon"><Upload /></el-icon>
              开始导入
            </el-button>
          </div>
          <div v-if="selectedFileName" class="file-badge-wrap">
            <span class="file-badge">
              <el-icon><Document /></el-icon>
              <span class="file-name-text">{{ selectedFileName }}</span>
            </span>
          </div>
        </div>
      </el-upload>

      <div v-if="importResult" class="import-result animate__animated animate__fadeInUp">
        <div class="result-summary" :class="{ 'has-error': importResult.failCount > 0 }">
          <div class="result-stat stat-success">
            <div class="stat-num">{{ importResult.successCount }}</div>
            <div class="stat-label">导入成功</div>
          </div>
          <div class="result-stat stat-fail">
            <div class="stat-num">{{ importResult.failCount }}</div>
            <div class="stat-label">导入失败</div>
          </div>
          <div class="result-stat stat-total">
            <div class="stat-num">{{ importResult.totalRows }}</div>
            <div class="stat-label">Excel 总行数</div>
          </div>
          <div class="result-meta">
            <el-tag size="small" effect="plain">批次 {{ importResult.batchId }}</el-tag>
            <span v-if="importResult.failCount === 0" class="result-tip success-tip">全部导入成功</span>
            <span v-else class="result-tip warn-tip">部分行校验未通过，请修正后重新导入</span>
          </div>
        </div>

        <div v-if="importResult.errors?.length" class="error-panel">
          <div class="error-panel-header">
            <span class="error-panel-title">
              <el-icon><WarningFilled /></el-icon>
              失败明细
            </span>
            <el-tag type="danger" size="small" effect="light">{{ importResult.failCount }} 条</el-tag>
          </div>
          <el-table
            :data="paginatedErrors"
            border
            stripe
            size="small"
            class="error-table"
            :header-cell-style="headerStyle"
          >
            <el-table-column prop="rowNum" label="行号" width="80" align="center" />
            <el-table-column prop="studentId" label="学号" width="140" />
            <el-table-column prop="studentName" label="姓名" width="100" />
            <el-table-column prop="message" label="失败原因" min-width="240" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="error-msg">{{ row.message }}</span>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="importResult.errors.length > errorPagination.pageSize" class="error-pagination">
            <el-pagination
              :current-page="errorPagination.pageNum"
              :page-size="errorPagination.pageSize"
              :total="importResult.errors.length"
              background
              small
              layout="total, prev, pager, next"
              @current-change="handleErrorPageChange"
            />
          </div>
        </div>
      </div>
        </div>
      </el-collapse-transition>
    </el-card>

    <el-card shadow="never" class="section-card record-card">
      <template #header>
        <div class="card-header-row">
          <div class="card-header-title">
            <span class="card-header-icon"><el-icon><List /></el-icon></span>
            <span>导入记录</span>
          </div>
          <el-button size="small" :icon="Refresh" :loading="loading || failLoading" @click="refreshAll">
            刷新
          </el-button>
        </div>
      </template>

      <el-tabs v-model="activeTab" class="record-tabs">
        <el-tab-pane name="success">
          <template #label>
            <span class="tab-label">
              导入成功
              <el-tag v-if="total > 0" size="small" type="success" effect="plain">{{ total }}</el-tag>
            </span>
          </template>

          <DimensionFilter v-model="filters">
            <template #actions>
              <el-button type="primary" :icon="Search" :loading="loading" @click="handleQuery">查询</el-button>
              <el-button :icon="RefreshLeft" @click="resetFilters">重置</el-button>
            </template>
          </DimensionFilter>

          <el-table
            v-loading="loading"
            :data="records"
            border
            stripe
            size="small"
            class="record-table"
            :header-cell-style="headerStyle"
          >
            <el-table-column type="index" label="序号" width="55" align="center" :index="indexMethod" />
            <el-table-column prop="semester" label="学期" width="120" />
            <el-table-column prop="studentId" label="学号" width="120" />
            <el-table-column prop="studentName" label="姓名" width="90" />
            <el-table-column prop="major" label="专业" width="140" show-overflow-tooltip />
            <el-table-column prop="grade" label="年级" width="90" align="center" />
            <el-table-column prop="internshipType" label="实习类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain" type="primary">{{ row.internshipType || '—' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="companyName" label="实习单位" min-width="160" show-overflow-tooltip />
            <el-table-column label="起止日期" width="200">
              <template #default="{ row }">
                <span class="date-range">{{ row.startDate }} ~ {{ row.endDate }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="durationDays" label="天数" width="70" align="center">
              <template #default="{ row }">
                <span class="duration-badge">{{ row.durationDays }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="instructor" label="指导教师" width="100" />
          </el-table>
          <div v-if="total > 0" class="pagination-bar">
            <el-pagination
              :current-page="pagination.pageNum"
              :page-size="pagination.pageSize"
              :page-sizes="[10, 20, 50, 100]"
              :total="total"
              background
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
          <el-empty v-if="!loading && total === 0" description="暂无成功导入的记录" :image-size="80" />
        </el-tab-pane>

        <el-tab-pane name="failed">
          <template #label>
            <span class="tab-label">
              导入失败
              <el-tag v-if="failTotal > 0" size="small" type="danger" effect="plain">{{ failTotal }}</el-tag>
            </span>
          </template>

          <el-form :inline="true" :model="failFilters" class="fail-filter-form">
            <el-form-item label="批次号">
              <el-input v-model="failFilters.batchId" clearable placeholder="导入批次" style="width: 180px" />
            </el-form-item>
            <el-form-item label="学号">
              <el-input v-model="failFilters.studentId" clearable placeholder="学号" style="width: 140px" />
            </el-form-item>
            <el-form-item label="姓名">
              <el-input v-model="failFilters.studentName" clearable placeholder="姓名" style="width: 120px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :icon="Search" :loading="failLoading" @click="handleFailQuery">查询</el-button>
              <el-button :icon="RefreshLeft" @click="resetFailFilters">重置</el-button>
            </el-form-item>
          </el-form>

          <el-table
            v-loading="failLoading"
            :data="failRecords"
            border
            stripe
            size="small"
            class="record-table fail-record-table"
            :header-cell-style="failHeaderStyle"
          >
            <el-table-column type="index" label="序号" width="55" align="center" :index="failIndexMethod" />
            <el-table-column prop="importBatchId" label="批次号" width="150" show-overflow-tooltip />
            <el-table-column prop="sourceFile" label="来源文件" min-width="160" show-overflow-tooltip />
            <el-table-column prop="rowNum" label="Excel行号" width="100" align="center" />
            <el-table-column prop="studentId" label="学号" width="130" />
            <el-table-column prop="studentName" label="姓名" width="100" />
            <el-table-column prop="errorMessage" label="失败原因" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="error-msg">{{ row.errorMessage }}</span>
              </template>
            </el-table-column>
            <el-table-column label="导入时间" width="170" align="center">
              <template #default="{ row }">
                <span class="time-text">{{ formatDateTime(row.createdAt) }}</span>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="failTotal > 0" class="pagination-bar">
            <el-pagination
              :current-page="failPagination.pageNum"
              :page-size="failPagination.pageSize"
              :page-sizes="[10, 20, 50, 100]"
              :total="failTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="handleFailPageChange"
              @size-change="handleFailSizeChange"
            />
          </div>
          <el-empty v-if="!failLoading && failTotal === 0" description="暂无导入失败记录" :image-size="80" />
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, FolderOpened, Refresh, RefreshLeft, Search, Upload, ArrowDown } from '@element-plus/icons-vue'
import DimensionFilter from '@/components/DimensionFilter.vue'
import { downloadImportTemplate, fetchImportErrors, fetchRecords, importRecords } from '@/api/internship'
import { formatDateTime } from '@/utils/date'

const uploadExpanded = ref(true)
const activeTab = ref('success')
const records = ref([])
const total = ref(0)
const loading = ref(false)
const failRecords = ref([])
const failTotal = ref(0)
const failLoading = ref(false)
const downloading = ref(false)
const importing = ref(false)
const selectedFile = ref(null)
const selectedFileName = ref('')
const importResult = ref(null)

const pagination = reactive({
  pageNum: 1,
  pageSize: 20
})

const errorPagination = reactive({
  pageNum: 1,
  pageSize: 10
})

const failPagination = reactive({
  pageNum: 1,
  pageSize: 20
})

const failFilters = reactive({
  batchId: '',
  studentId: '',
  studentName: ''
})

const paginatedErrors = computed(() => {
  const errors = importResult.value?.errors
  if (!errors?.length) return []
  const start = (errorPagination.pageNum - 1) * errorPagination.pageSize
  return errors.slice(start, start + errorPagination.pageSize)
})

const headerStyle = {
  background: '#f1f5f9',
  color: '#4b5563',
  fontWeight: 600
}

const failHeaderStyle = {
  background: '#fef2f2',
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

async function loadFailRecords() {
  failLoading.value = true
  try {
    const result = await fetchImportErrors({ ...failFilters, ...failPagination })
    failRecords.value = result.records ?? []
    failTotal.value = result.total ?? 0
  } finally {
    failLoading.value = false
  }
}

async function refreshAll() {
  await Promise.all([loadRecords(), loadFailRecords()])
}

async function loadRecords() {
  loading.value = true
  try {
    const result = await fetchRecords({ ...filters, ...pagination })
    records.value = result.records ?? []
    total.value = result.total ?? 0
  } finally {
    loading.value = false
  }
}

function indexMethod(index) {
  return (pagination.pageNum - 1) * pagination.pageSize + index + 1
}

function failIndexMethod(index) {
  return (failPagination.pageNum - 1) * failPagination.pageSize + index + 1
}

function handleFailQuery() {
  failPagination.pageNum = 1
  loadFailRecords()
}

function handleFailPageChange(page) {
  failPagination.pageNum = page
  loadFailRecords()
}

function handleFailSizeChange(size) {
  failPagination.pageSize = size
  failPagination.pageNum = 1
  loadFailRecords()
}

function resetFailFilters() {
  Object.assign(failFilters, {
    batchId: '',
    studentId: '',
    studentName: ''
  })
  failPagination.pageNum = 1
  loadFailRecords()
}

function handleQuery() {
  pagination.pageNum = 1
  loadRecords()
}

function handlePageChange(page) {
  pagination.pageNum = page
  loadRecords()
}

function handleErrorPageChange(page) {
  errorPagination.pageNum = page
}

function handleSizeChange(size) {
  pagination.pageSize = size
  pagination.pageNum = 1
  loadRecords()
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
  pagination.pageNum = 1
  loadRecords()
}

async function handleDownloadTemplate() {
  downloading.value = true
  try {
    await downloadImportTemplate()
    ElMessage.success('模板已下载')
  } finally {
    downloading.value = false
  }
}

function handleFileChange(uploadFile) {
  selectedFile.value = uploadFile.raw
  selectedFileName.value = uploadFile.name
  importResult.value = null
  uploadExpanded.value = true
}

async function handleImport() {
  if (!selectedFile.value) return
  importing.value = true
  try {
    importResult.value = await importRecords(selectedFile.value)
    uploadExpanded.value = true
    errorPagination.pageNum = 1
    if (importResult.value.failCount === 0) {
      ElMessage.success(`成功导入 ${importResult.value.successCount} 条`)
    } else {
      ElMessage.warning(`成功 ${importResult.value.successCount} 条，失败 ${importResult.value.failCount} 条`)
    }
    pagination.pageNum = 1
    await Promise.all([loadRecords(), loadFailRecords()])
    if (importResult.value.failCount > 0) {
      activeTab.value = 'failed'
      if (importResult.value.batchId) {
        failFilters.batchId = importResult.value.batchId
        failPagination.pageNum = 1
        await loadFailRecords()
      }
    }
  } finally {
    importing.value = false
  }
}

onMounted(() => {
  refreshAll()
})
</script>

<style scoped>
.import-page {
  padding: 24px;
}

.upload-card.is-collapsed :deep(.el-card__body) {
  padding: 0;
}

.upload-header {
  cursor: pointer;
  user-select: none;
}

.upload-header:hover .collapse-hint {
  color: var(--primary);
}

.collapse-hint {
  margin-left: 8px;
  font-size: 12px;
  font-weight: normal;
  color: var(--text-secondary);
}

.header-file-tag {
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.collapse-arrow {
  font-size: 16px;
  color: #6b7280;
  transition: transform 0.25s ease;
}

.collapse-arrow.expanded {
  transform: rotate(180deg);
}

.upload-card-body {
  padding: 0;
}

.tip-alert {
  margin-bottom: 16px;
  border-radius: var(--radius-sm);
}

/* ===== 拖拽上传区域 ===== */
.upload-zone-wrapper {
  width: 100%;
}

.upload-zone-wrapper :deep(.el-upload) {
  width: 100%;
}

.upload-zone-wrapper :deep(.el-upload-dragger) {
  width: 100%;
  padding: 0;
  border: none;
  border-radius: var(--radius);
  background: transparent;
}

/* 拖拽悬停时的高亮效果 */
.upload-zone-wrapper :deep(.el-upload-dragger.is-dragover) {
  border: 2px dashed var(--primary);
  background: var(--primary-soft);
}

.upload-zone-wrapper :deep(.el-upload-dragger.is-dragover) .upload-zone {
  border-color: var(--primary);
  background: var(--primary-soft);
}

.file-badge-wrap {
  margin-top: 16px;
  display: flex;
  justify-content: center;
}

.import-result {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px dashed var(--border);
}

.result-summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 16px;
  border-radius: var(--radius-sm);
  background: linear-gradient(135deg, #ecfdf5 0%, #f8fafc 100%);
  border: 1px solid #a7f3d0;
}

.result-summary.has-error {
  background: linear-gradient(135deg, #fffbeb 0%, #f8fafc 100%);
  border-color: #fde68a;
}

.result-stat {
  text-align: center;
  padding: 12px 8px;
  border-radius: var(--radius-sm);
  background: rgba(255, 255, 255, 0.85);
}

.stat-num {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.stat-label {
  margin-top: 4px;
  font-size: 13px;
  color: var(--text-secondary);
}

.stat-success .stat-num { color: #10b981; }
.stat-fail .stat-num { color: #ef4444; }
.stat-total .stat-num { color: var(--primary); }

.result-meta {
  grid-column: 1 / -1;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 4px;
}

.result-tip {
  font-size: 13px;
}

.success-tip { color: #10b981; }
.warn-tip { color: #f59e0b; }

.error-panel {
  margin-top: 16px;
  padding: 16px;
  border-radius: var(--radius-sm);
  background: #fef2f2;
  border: 1px solid #fecaca;
}

.error-panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.error-panel-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 600;
  color: #ef4444;
}

.error-table {
  width: 100%;
}

.error-msg {
  color: #ef4444;
}

.time-text {
  font-size: 13px;
  color: #6b7280;
  font-variant-numeric: tabular-nums;
}

.error-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.record-tabs :deep(.el-tabs__header) {
  margin-bottom: 16px;
}

.tab-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.fail-filter-form {
  margin-bottom: 4px;
  padding: 12px 16px 4px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  border-radius: var(--radius-sm);
}

.fail-filter-form :deep(.el-form-item) {
  margin-bottom: 12px;
}

.fail-record-table {
  margin-top: 12px;
}

.record-count {
  margin-left: 4px;
  font-weight: normal;
}

.record-table {
  margin-top: 16px;
  width: 100%;
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.date-range {
  font-size: 12px;
  color: #6b7280;
}

.duration-badge {
  display: inline-block;
  min-width: 28px;
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
  font-size: 12px;
}

.btn-icon {
  margin-right: 4px;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #e5e7eb;
}
</style>
