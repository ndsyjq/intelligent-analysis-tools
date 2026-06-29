<template>
  <div class="award-entry page-card animate__animated animate__fadeInUp">
    <h2 class="page-title">学生获奖信息录入</h2>

    <div class="toolbar">
      <el-form :inline="true" :model="filters" class="filter-form">
        <el-form-item label="年度">
          <el-select v-model="filters.year" clearable placeholder="全部" style="width: 110px">
            <el-option label="全部" value="" />
            <el-option v-for="y in yearOptions" :key="y" :label="y" :value="y" />
          </el-select>
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="filters.studentName" placeholder="学生姓名" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="学号">
          <el-input v-model="filters.studentId" placeholder="学号" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" :loading="loading" @click="handleSearch">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
          <el-button type="success" :icon="Plus" @click="openCreateDialog">新增获奖记录</el-button>
          <el-button type="warning" :icon="Upload" @click="importDialogVisible = true">Excel 批量导入</el-button>
          <el-button type="primary" plain :icon="Picture" @click="certBatchDialogVisible = true">
            批量上传证书
          </el-button>
          <el-button type="primary" :icon="MagicStick" @click="openBatchRecognize">
            批量智能识别
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-table
      v-loading="loading"
      :data="records"
      border
      stripe
      size="small"
      class="award-table"
      :header-cell-style="headerStyle"
    >
      <el-table-column type="index" :index="rowIndex" label="序号" width="55" align="center" fixed="left" />
      <el-table-column prop="year" label="年度" width="70" align="center" />
      <el-table-column prop="competitionName" label="竞赛名称" min-width="220" show-overflow-tooltip />
      <el-table-column prop="competitionLevel" label="竞赛级别" width="80" align="center" />
      <el-table-column prop="studentId" label="学号" width="120" align="center" />
      <el-table-column prop="studentName" label="姓名" width="80" align="center" />
      <el-table-column prop="className" label="班级" width="110" align="center" />
      <el-table-column prop="department" label="系所" width="120" align="center" show-overflow-tooltip />
      <el-table-column prop="educationLevel" label="层次" width="70" align="center" />
      <el-table-column prop="workName" label="参赛作品名称" min-width="150" show-overflow-tooltip />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <span :class="statusClass(row)">{{ resolveStatusLabel(row).label }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="competitionLeader" label="竞赛负责人" width="100" align="center" />
      <el-table-column prop="instructor" label="指导教师" width="90" align="center" />
      <el-table-column label="是否组队" width="80" align="center">
        <template #default="{ row }">{{ row.isTeam ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column prop="teamName" label="组队名称" width="90" align="center" />
      <el-table-column label="是否主力" width="100" align="center">
        <template #default="{ row }">
          <el-select
            v-model="row.isMainMember"
            size="small"
            style="width: 72px"
            :loading="row._savingMainMember"
            @change="saveMainMember(row)"
          >
            <el-option label="是" :value="true" />
            <el-option label="否" :value="false" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column prop="awardLevel" label="奖励级别" width="90" align="center" />
      <el-table-column label="操作" width="110" align="center" fixed="right">
        <template #default="{ row }">
          <el-button class="op-btn-change" size="small" @click="openMaterialDialog(row)">
            更改材料
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="pagination.total > 0" class="pagination-bar">
      <el-pagination
        v-model:current-page="pagination.pageNum"
        v-model:page-size="pagination.pageSize"
        :total="pagination.total"
        :page-sizes="[10, 20, 50, 100]"
        background
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="loadRecords"
        @size-change="handlePageSizeChange"
      />
    </div>
    <el-empty v-if="!loading && records.length === 0" description="暂无数据，可点击「新增获奖记录」或导入 Excel" />

    <MaterialSubmitDialog
      v-if="dialogVisible"
      v-model="dialogVisible"
      :mode="dialogMode"
      :record="currentRecord"
      @saved="handleSaved"
    />

    <AwardImportDialog v-model="importDialogVisible" @imported="handleImported" />
    <CertificateBatchUploadDialog
      v-model="certBatchDialogVisible"
      @uploaded="handleImported"
      @start-batch-recognize="openBatchRecognizeAuto"
    />
    <BatchRecognizeDialog
      v-model="batchRecognizeVisible"
      :auto-start="batchRecognizeAutoStart"
      :scope-award-ids="batchRecognizeScopeIds"
      @finished="handleImported"
      @closed="handleBatchRecognizeClosed"
    />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { MagicStick, Picture, Plus, Search, Upload } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import AwardImportDialog from '@/components/competition/AwardImportDialog.vue'
import BatchRecognizeDialog from '@/components/competition/BatchRecognizeDialog.vue'
import CertificateBatchUploadDialog from '@/components/competition/CertificateBatchUploadDialog.vue'
import MaterialSubmitDialog from '@/components/competition/MaterialSubmitDialog.vue'
import { fetchAwardDetail, fetchAwards, saveMaterial } from '@/api/competition'
import { isMissingCertificate, resolveStatusLabel, statusMap, yearOptions } from '@/mock/competition'

const records = ref([])
const loading = ref(false)
const pagination = reactive({
  pageNum: 1,
  pageSize: 20,
  total: 0
})
const dialogVisible = ref(false)
const importDialogVisible = ref(false)
const certBatchDialogVisible = ref(false)
const batchRecognizeVisible = ref(false)
const batchRecognizeAutoStart = ref(false)
const batchRecognizeScopeIds = ref(null)
const dialogMode = ref('edit')
const currentRecord = ref(null)

const filters = reactive({
  year: '',
  studentName: '',
  studentId: ''
})

const headerStyle = {
  background: '#f5f7fa',
  color: '#606266',
  fontWeight: 600
}

async function loadRecords() {
  loading.value = true
  try {
    const data = await fetchAwards({
      ...filters,
      pageNum: pagination.pageNum,
      pageSize: pagination.pageSize
    })
    records.value = data.records || []
    pagination.total = data.total || 0
    pagination.pageNum = data.pageNum || pagination.pageNum
    pagination.pageSize = data.pageSize || pagination.pageSize
  } finally {
    loading.value = false
  }
}

function rowIndex(index) {
  return (pagination.pageNum - 1) * pagination.pageSize + index + 1
}

function handlePageSizeChange() {
  pagination.pageNum = 1
  loadRecords()
}

function statusLabel(status) {
  return statusMap[status]?.label ?? status
}

function statusClass(row) {
  const status = row.status
  if (status === 'passed') return 'status-pass'
  if (status === 'pending' && isMissingCertificate(row)) return 'status-fail'
  if (status === 'pending') return 'status-pending'
  if (status === 'diff') return 'status-fail'
  return ''
}

function resetFilters() {
  filters.year = ''
  filters.studentName = ''
  filters.studentId = ''
  pagination.pageNum = 1
  loadRecords()
}

function createEmptyRecord() {
  return {
    year: filters.year,
    competitionName: '',
    competitionLevel: '',
    studentId: '',
    studentName: '',
    className: '',
    department: '',
    educationLevel: '本科',
    workName: '',
    competitionLeader: '',
    instructor: '',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '',
    awardSemester: '第二学期',
    awardDate: '',
    rewardLevel: '',
    innovationPractice: '',
    remark: '',
    status: 'pending'
  }
}

function openCreateDialog() {
  dialogMode.value = 'create'
  currentRecord.value = createEmptyRecord()
  dialogVisible.value = true
}

async function openMaterialDialog(row) {
  dialogMode.value = 'edit'
  currentRecord.value = normalizeRow(row)
  dialogVisible.value = true
  try {
    currentRecord.value = normalizeRow(await fetchAwardDetail(row.id))
  } catch {
    // 列表数据仍可回填表单
  }
}

function normalizeRow(row) {
  const data = { ...row }
  if (data.awardDate != null && data.awardDate !== '') {
    data.awardDate = String(data.awardDate).slice(0, 10)
  }
  return data
}

async function saveMainMember(row) {
  row._savingMainMember = true
  try {
    await saveMaterial(row.id, { isMainMember: row.isMainMember })
    ElMessage.success('是否主力已保存')
  } catch {
    loadRecords()
  } finally {
    row._savingMainMember = false
  }
}

function handleSearch() {
  pagination.pageNum = 1
  loadRecords()
}

function handleSaved() {
  loadRecords()
}

function handleImported() {
  pagination.pageNum = 1
  loadRecords()
}

function openBatchRecognize() {
  batchRecognizeAutoStart.value = false
  batchRecognizeScopeIds.value = null
  batchRecognizeVisible.value = true
}

function openBatchRecognizeAuto(awardIds) {
  batchRecognizeScopeIds.value = Array.isArray(awardIds) && awardIds.length ? awardIds : null
  batchRecognizeAutoStart.value = true
  batchRecognizeVisible.value = true
}

function handleBatchRecognizeClosed() {
  batchRecognizeAutoStart.value = false
  batchRecognizeScopeIds.value = null
}

watch(dialogVisible, (visible) => {
  if (!visible) {
    currentRecord.value = null
    dialogMode.value = 'edit'
  }
})

onMounted(loadRecords)
</script>

<style scoped>
.award-entry {
  padding: 20px 16px 24px;
  min-height: calc(100vh - 120px);
}

.toolbar {
  margin-bottom: 12px;
}

.filter-form :deep(.el-form-item) {
  margin-bottom: 8px;
}

.award-table {
  width: 100%;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
