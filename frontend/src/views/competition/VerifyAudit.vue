<template>
  <div class="verify-audit page-card">
    <h2 class="page-title">证书智能审核</h2>

    <div class="summary-row">
      <el-row :gutter="16">
        <el-col :span="6">
          <div class="stat-card pending">
            <div class="stat-value">{{ stats.pending }}</div>
            <div class="stat-label">待审核</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="stat-card diff">
            <div class="stat-value">{{ stats.diff }}</div>
            <div class="stat-label">信息不一致</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="stat-card passed">
            <div class="stat-value">{{ stats.passed }}</div>
            <div class="stat-label">审核通过</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="stat-card total">
            <div class="stat-value">{{ stats.total }}</div>
            <div class="stat-label">总计</div>
          </div>
        </el-col>
      </el-row>
    </div>

    <div class="toolbar">
      <el-form :inline="true" :model="filters">
        <el-form-item label="年度">
          <el-select v-model="filters.year" clearable placeholder="全部" style="width: 110px">
            <el-option label="全部" value="" />
            <el-option v-for="y in yearOptions" :key="y" :label="y" :value="y" />
          </el-select>
        </el-form-item>
        <el-form-item label="审核状态">
          <el-select v-model="filters.status" clearable placeholder="全部" style="width: 140px">
            <el-option label="待审核" value="pending" />
            <el-option label="信息不一致" value="diff" />
            <el-option label="审核通过" value="passed" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" :loading="loading" @click="handleSearch">查询</el-button>
          <el-button type="primary" :icon="MagicStick" @click="batchRecognizeVisible = true">
            批量智能识别
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-table v-loading="loading" :data="auditList" border stripe size="small" :header-cell-style="headerStyle">
      <el-table-column type="index" :index="rowIndex" label="序号" width="55" align="center" />
      <el-table-column prop="studentName" label="姓名" width="80" align="center" />
      <el-table-column prop="studentId" label="学号" width="120" align="center" />
      <el-table-column prop="competitionName" label="竞赛名称" min-width="200" show-overflow-tooltip />
      <el-table-column prop="awardLevel" label="填报等级" width="90" align="center" />
      <el-table-column prop="certificateFileName" label="证明材料" min-width="160" show-overflow-tooltip />
      <el-table-column label="审核状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMap[row.status]?.type">{{ statusMap[row.status]?.label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" align="center" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" link @click="openReview(row)">查看比对</el-button>
          <el-button type="success" link @click="approve(row)">通过</el-button>
          <el-button type="danger" link @click="reject(row)">驳回</el-button>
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
        @current-change="loadData"
        @size-change="handlePageSizeChange"
      />
    </div>

    <el-drawer
      v-model="drawerVisible"
      size="680px"
      :show-close="true"
      :with-header="false"
      class="review-drawer"
      destroy-on-close
    >
      <template v-if="currentRow">
        <div class="review-hero">
          <div class="review-hero-gradient">
            <div class="review-hero-top">
              <div class="review-hero-brand">
                <span class="review-hero-kicker">智能证书审核</span>
                <h3 class="review-hero-title">识别 · 比对 · 审核</h3>
              </div>
              <div class="review-hero-actions">
                <span class="hero-status" :class="statusToneClass">
                  <span class="hero-status-dot" />
                  {{ statusMap[currentRow.status]?.label }}
                </span>
                <button type="button" class="review-close" aria-label="关闭" @click="drawerVisible = false">
                  <el-icon><Close /></el-icon>
                </button>
              </div>
            </div>
          </div>

          <div class="review-profile-card">
            <div class="profile-left">
              <div class="profile-avatar-shell">
                <div class="profile-avatar">{{ currentRow.studentName?.slice(0, 1) || '学' }}</div>
              </div>
              <div class="profile-copy">
                <div class="profile-name-line">
                  <span class="profile-name">{{ currentRow.studentName }}</span>
                  <span class="profile-sep" />
                  <span class="profile-id">{{ currentRow.studentId }}</span>
                </div>
                <div class="profile-detail-line">
                  <span v-if="currentRow.awardLevel" class="profile-award-chip">{{ currentRow.awardLevel }}</span>
                  <span class="profile-competition" :title="currentRow.competitionName">
                    {{ currentRow.competitionName }}
                  </span>
                </div>
              </div>
            </div>

            <button
              v-if="currentRow.certificateFileName"
              type="button"
              class="profile-cert-card"
              @click="openCertificatePreview"
            >
              <div class="cert-card-icon">
                <el-icon><Document /></el-icon>
              </div>
              <div class="cert-card-body">
                <span class="cert-card-label">证明材料</span>
                <span class="cert-card-name">{{ currentRow.certificateFileName }}</span>
              </div>
              <span class="cert-card-cta">预览</span>
            </button>
            <div v-else class="profile-cert-empty">暂未上传证书</div>
          </div>
        </div>

        <div class="drawer-body">
          <CertificateVerifyPanel
            v-if="currentCompare"
            embedded
            :compare-items="currentCompare.compareItems"
            :extracted="currentCompare.extracted"
            :summary="currentCompare.summary"
          />
        </div>

        <div class="drawer-footer">
          <el-button class="footer-btn" @click="drawerVisible = false">关闭</el-button>
          <el-button class="footer-btn footer-btn-reject" @click="reject(currentRow)">驳回</el-button>
          <el-button class="footer-btn footer-btn-pass" type="primary" @click="approve(currentRow)">
            确认通过
          </el-button>
        </div>
      </template>
    </el-drawer>

    <CertificatePreviewDialog
      v-model="previewVisible"
      :file-name="currentRow?.certificateFileName || ''"
      :award-id="currentRow?.id"
    />

    <BatchRecognizeDialog v-model="batchRecognizeVisible" @finished="loadData" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Close, Document, MagicStick, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import BatchRecognizeDialog from '@/components/competition/BatchRecognizeDialog.vue'
import CertificatePreviewDialog from '@/components/competition/CertificatePreviewDialog.vue'
import CertificateVerifyPanel from '@/components/competition/CertificateVerifyPanel.vue'
import { auditAward, fetchAwardStats, fetchAwards, fetchVerifyResult } from '@/api/competition'
import { statusMap, yearOptions } from '@/mock/competition'

const records = ref([])
const stats = ref({ pending: 0, diff: 0, passed: 0, total: 0 })
const loading = ref(false)
const auditList = ref([])
const pagination = reactive({
  pageNum: 1,
  pageSize: 20,
  total: 0
})

const filters = reactive({
  year: '',
  status: ''
})

const drawerVisible = ref(false)
const previewVisible = ref(false)
const batchRecognizeVisible = ref(false)
const currentRow = ref(null)
const currentCompare = ref(null)

const headerStyle = {
  background: '#f5f7fa',
  color: '#606266',
  fontWeight: 600
}

const statusToneClass = computed(() => {
  const status = currentRow.value?.status
  if (status === 'passed') return 'hero-status--passed'
  if (status === 'diff') return 'hero-status--diff'
  if (status === 'pending') return 'hero-status--pending'
  return 'hero-status--default'
})

async function loadData() {
  loading.value = true
  try {
    const [list, stat] = await Promise.all([
      fetchAwards({
        year: filters.year,
        status: filters.status,
        pageNum: pagination.pageNum,
        pageSize: pagination.pageSize
      }),
      fetchAwardStats()
    ])
    records.value = list.records || []
    auditList.value = list.records || []
    pagination.total = list.total || 0
    pagination.pageNum = list.pageNum || pagination.pageNum
    pagination.pageSize = list.pageSize || pagination.pageSize
    stats.value = stat
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.pageNum = 1
  loadData()
}

function handlePageSizeChange() {
  pagination.pageNum = 1
  loadData()
}

function rowIndex(index) {
  return (pagination.pageNum - 1) * pagination.pageSize + index + 1
}

async function openReview(row) {
  currentRow.value = row
  try {
    currentCompare.value = await fetchVerifyResult(row.id)
    drawerVisible.value = true
  } catch {
    ElMessage.warning('暂无识别结果，请先在录入页上传证书并识别')
  }
}

function openCertificatePreview() {
  if (!currentRow.value?.id) return
  if (currentRow.value.certificateAvailable === false) {
    ElMessage.warning('证书文件尚未上传，无法预览')
    return
  }
  previewVisible.value = true
}

async function approve(row) {
  await auditAward(row.id, 'approve')
  ElMessage.success(`已通过：${row.studentName}`)
  drawerVisible.value = false
  loadData()
}

async function reject(row) {
  await auditAward(row.id, 'reject')
  ElMessage.warning(`已驳回：${row.studentName}`)
  drawerVisible.value = false
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.verify-audit {
  padding: 20px 16px 24px;
}

.summary-row {
  margin-bottom: 16px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 16px;
  text-align: center;
}

.stat-card.pending { border-top: 3px solid #e6a23c; }
.stat-card.diff { border-top: 3px solid #f56c6c; }
.stat-card.passed { border-top: 3px solid #67c23a; }
.stat-card.total { border-top: 3px solid var(--primary); }

.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #303133;
}

.stat-label {
  margin-top: 4px;
  color: #909399;
  font-size: 13px;
}

.toolbar {
  margin-bottom: 12px;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.review-drawer :deep(.el-drawer) {
  background: #f4f6fb;
}

.review-drawer :deep(.el-drawer__body) {
  padding: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: #f4f6fb;
}

.review-hero {
  flex-shrink: 0;
  position: relative;
  padding-bottom: 8px;
}

.review-hero-gradient {
  padding: 22px 24px 36px;
  background:
    radial-gradient(circle at 100% 0%, rgba(255, 255, 255, 0.14) 0%, transparent 42%),
    linear-gradient(135deg, #4a3d72 0%, #5b4b8a 48%, #7c6bae 100%);
}

.review-hero-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.review-hero-brand {
  min-width: 0;
}

.review-hero-kicker {
  display: block;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  color: rgba(255, 255, 255, 0.68);
  margin-bottom: 6px;
}

.review-hero-title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #fff;
  letter-spacing: 0.06em;
  line-height: 1.3;
}

.review-hero-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.hero-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  backdrop-filter: blur(8px);
  border: 1px solid rgba(255, 255, 255, 0.22);
}

.hero-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}

.hero-status--passed {
  background: rgba(16, 185, 129, 0.18);
  color: #ecfdf5;
}

.hero-status--passed .hero-status-dot {
  background: #34d399;
  box-shadow: 0 0 8px rgba(52, 211, 153, 0.8);
}

.hero-status--diff {
  background: rgba(239, 68, 68, 0.18);
  color: #fff1f2;
}

.hero-status--diff .hero-status-dot {
  background: #fb7185;
  box-shadow: 0 0 8px rgba(251, 113, 133, 0.8);
}

.hero-status--pending {
  background: rgba(245, 158, 11, 0.18);
  color: #fffbeb;
}

.hero-status--pending .hero-status-dot {
  background: #fbbf24;
  box-shadow: 0 0 8px rgba(251, 191, 36, 0.8);
}

.hero-status--default {
  background: rgba(255, 255, 255, 0.12);
  color: rgba(255, 255, 255, 0.92);
}

.hero-status--default .hero-status-dot {
  background: rgba(255, 255, 255, 0.8);
}

.review-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.08);
  color: rgba(255, 255, 255, 0.88);
  cursor: pointer;
  transition: all 0.22s ease;
}

.review-close:hover {
  background: rgba(255, 255, 255, 0.16);
  border-color: rgba(255, 255, 255, 0.32);
  transform: translateY(-1px);
}

.review-profile-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin: -22px 20px 0;
  padding: 18px 20px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid rgba(255, 255, 255, 0.8);
  border-radius: 18px;
  box-shadow:
    0 18px 40px rgba(79, 63, 120, 0.12),
    0 2px 8px rgba(15, 23, 42, 0.04);
  backdrop-filter: blur(12px);
}

.profile-left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  flex: 1;
}

.profile-avatar-shell {
  position: relative;
  flex-shrink: 0;
}

.profile-avatar-shell::after {
  content: '';
  position: absolute;
  inset: -4px;
  border-radius: 50%;
  background: linear-gradient(135deg, rgba(91, 75, 138, 0.35), rgba(124, 107, 174, 0.15));
  z-index: 0;
}

.profile-avatar {
  position: relative;
  z-index: 1;
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: linear-gradient(145deg, #5b4b8a 0%, #8b7cb8 100%);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 18px rgba(91, 75, 138, 0.28);
}

.profile-copy {
  min-width: 0;
  flex: 1;
}

.profile-name-line {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.profile-name {
  font-size: 17px;
  font-weight: 700;
  color: #111827;
  letter-spacing: 0.02em;
}

.profile-sep {
  width: 1px;
  height: 14px;
  background: #e5e7eb;
}

.profile-id {
  font-size: 12px;
  color: #94a3b8;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  letter-spacing: 0.04em;
}

.profile-detail-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  min-width: 0;
}

.profile-award-chip {
  flex-shrink: 0;
  padding: 2px 10px;
  border-radius: 999px;
  background: linear-gradient(135deg, #f8f7fc 0%, #f1effa 100%);
  border: 1px solid #ddd6fe;
  color: #5b4b8a;
  font-size: 11px;
  font-weight: 700;
}

.profile-competition {
  font-size: 13px;
  color: #64748b;
  line-height: 1.5;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-cert-card {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  max-width: 190px;
  padding: 10px 12px;
  border: 1px solid #ece8f5;
  border-radius: 14px;
  background: linear-gradient(180deg, #ffffff 0%, #faf9fd 100%);
  cursor: pointer;
  transition: all 0.22s ease;
  text-align: left;
}

.profile-cert-card:hover {
  border-color: #c4b5fd;
  box-shadow: 0 10px 24px rgba(91, 75, 138, 0.12);
  transform: translateY(-1px);
}

.cert-card-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(135deg, #5b4b8a 0%, #7c6bae 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  flex-shrink: 0;
}

.cert-card-body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cert-card-label {
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: #94a3b8;
  text-transform: uppercase;
}

.cert-card-name {
  font-size: 12px;
  font-weight: 600;
  color: #334155;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cert-card-cta {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 700;
  color: #5b4b8a;
}

.profile-cert-empty {
  flex-shrink: 0;
  padding: 10px 14px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px dashed #dbeafe;
  color: #94a3b8;
  font-size: 12px;
}

.drawer-body {
  flex: 1;
  overflow-y: auto;
  padding: 18px 20px 20px;
}

.drawer-footer {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 16px 20px 20px;
  border-top: 1px solid rgba(226, 232, 240, 0.9);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(10px);
}

.footer-btn {
  min-width: 88px;
  border-radius: 10px;
}

.footer-btn-reject {
  --el-button-text-color: #dc2626;
  --el-button-border-color: #fecaca;
  --el-button-bg-color: #fff;
  --el-button-hover-text-color: #b91c1c;
  --el-button-hover-border-color: #fca5a5;
  --el-button-hover-bg-color: #fef2f2;
}

.footer-btn-pass {
  min-width: 108px;
  border: none;
  background: linear-gradient(135deg, #5b4b8a 0%, #7c6bae 100%);
  box-shadow: 0 8px 20px rgba(91, 75, 138, 0.24);
}

.footer-btn-pass:hover {
  background: linear-gradient(135deg, #4a3d72 0%, #6b5b95 100%);
}
</style>
