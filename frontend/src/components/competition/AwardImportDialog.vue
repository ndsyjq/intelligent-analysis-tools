<template>
  <el-dialog
    v-model="visible"
    title="Excel 批量导入获奖信息"
    width="720px"
    destroy-on-close
    @closed="handleClosed"
  >
    <div class="import-steps">
      <el-alert type="info" :closable="false" show-icon>
        <template #title>
          支持系统导入模板，也支持「学科竞赛获奖名单」导出 Excel（按表头自动匹配列）。
          必填列：年度、竞赛名称、竞赛级别、学号、姓名。
        </template>
      </el-alert>

      <el-alert type="warning" :closable="false" show-icon>
        <template #title>
          Excel 中的「证书文件名」只会写入数据库，不会上传实际文件。
          导入完成后，请在下方批量选择证书图片/PDF，系统会按文件名自动关联到记录。
        </template>
      </el-alert>

      <div class="import-actions">
        <el-button type="primary" plain :loading="downloading" @click="handleDownloadTemplate">
          下载导入模板
        </el-button>
        <el-upload
          :auto-upload="false"
          :show-file-list="false"
          accept=".xlsx,.xls"
          @change="handleFileChange"
        >
          <el-button type="success" plain>选择 Excel 文件</el-button>
        </el-upload>
        <span class="file-name">{{ selectedFileName || '未选择文件' }}</span>
      </div>

      <el-button
        type="primary"
        :loading="importing"
        :disabled="!selectedFile"
        class="import-btn"
        @click="handleImport"
      >
        开始导入
      </el-button>

      <div v-if="importResult && importResult.successCount > 0" class="cert-batch-section">
        <div class="cert-batch-title">批量上传证书素材（可选）</div>
        <div class="cert-batch-desc">
          选择与 Excel 中「证书文件名」一致的 JPG / PNG / PDF，每次最多 {{ MAX_BATCH_CERT_FILES }} 张。
        </div>
        <div class="cert-batch-actions">
          <el-upload
            :auto-upload="false"
            :show-file-list="false"
            accept=".jpg,.jpeg,.png,.pdf"
            multiple
            :limit="MAX_BATCH_CERT_FILES"
            @change="handleCertFilesChange"
            @exceed="handleCertExceed"
          >
            <el-button type="success" plain>选择证书文件</el-button>
          </el-upload>
          <div v-if="certFiles.length" class="cert-file-list">
            <div v-for="(f, idx) in certFiles" :key="idx" class="cert-file-item">
              <span class="file-icon">📄</span>
              <span class="file-name" :title="f.name">{{ f.name }}</span>
            </div>
          </div>
          <span v-else class="file-name">未选择证书文件</span>
          <el-button
            type="primary"
            :loading="uploadingCerts"
            :disabled="!certFiles.length"
            @click="handleBatchUploadCerts"
          >
            关联到导入记录
          </el-button>
        </div>
        <div v-if="certUploadResult" class="cert-upload-result">
          <el-alert
            :type="certResultMeta?.alertType || 'info'"
            :closable="false"
            show-icon
          >
            <template #title>{{ certResultMeta?.title }}</template>
            <p class="cert-result-desc">{{ certResultMeta?.description }}</p>
            <p v-if="certResultMeta?.hint" class="cert-result-hint">{{ certResultMeta?.hint }}</p>
          </el-alert>
          <el-table
            v-if="certUploadResult"
            :data="certFileStatusRows"
            border
            size="small"
            max-height="200"
            class="cert-file-status-table"
          >
            <el-table-column prop="name" label="文件名" min-width="220" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="row.matched ? 'success' : 'danger'" size="small" effect="plain">
                  {{ row.matched ? '已关联' : '未匹配' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>

    <div v-if="importResult" class="import-result">
      <el-result
        :icon="importResult.failCount > 0 ? 'warning' : 'success'"
        :title="resultTitle"
        :sub-title="`共 ${importResult.totalRows} 行，成功 ${importResult.successCount} 条，失败 ${importResult.failCount} 条`"
      />

      <el-table
        v-if="importResult.errors?.length"
        :data="importResult.errors"
        border
        size="small"
        max-height="240"
        class="error-table"
      >
        <el-table-column prop="rowNum" label="Excel行号" width="90" align="center" />
        <el-table-column prop="studentId" label="学号" width="130" align="center" />
        <el-table-column prop="studentName" label="姓名" width="100" align="center" />
        <el-table-column prop="message" label="失败原因" min-width="200" show-overflow-tooltip />
      </el-table>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { downloadImportTemplate, importAwards, batchUploadCertificates, MAX_BATCH_CERT_FILES } from '@/api/competition'
import {
  getUploadResultMeta,
  notifyUploadError,
  notifyUploadResult
} from '@/utils/batchFeedback'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'imported'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const downloading = ref(false)
const importing = ref(false)
const uploadingCerts = ref(false)
const selectedFile = ref(null)
const selectedFileName = ref('')
const certFiles = ref([])
const certUploadResult = ref(null)
const importResult = ref(null)

const certResultMeta = computed(() => getUploadResultMeta(certUploadResult.value))

const certUnmatchedSet = computed(() =>
  new Set(certUploadResult.value?.unmatchedFiles || [])
)

const certFileStatusRows = computed(() => {
  const result = certUploadResult.value
  if (!result) return []
  const allFiles = (result._uploadedNames && result._uploadedNames.length)
    ? result._uploadedNames
    : [...certUnmatchedSet.value]
  return allFiles.map((name) => ({
    name,
    matched: !certUnmatchedSet.value.has(name)
  }))
})

const resultTitle = computed(() => {
  if (!importResult.value) return ''
  if (importResult.value.failCount === 0) return '全部导入成功'
  if (importResult.value.successCount === 0) return '导入失败'
  return '部分导入成功'
})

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
  certFiles.value = []
  certUploadResult.value = null
}

function handleCertFilesChange(_uploadFile, uploadFiles) {
  certFiles.value = uploadFiles.map((item) => item.raw).filter(Boolean).slice(0, MAX_BATCH_CERT_FILES)
  certUploadResult.value = null
}

function handleCertExceed() {
  ElMessage.warning(`每次最多选择 ${MAX_BATCH_CERT_FILES} 张证书，请分批上传`)
}

async function handleBatchUploadCerts() {
  if (!certFiles.value.length) {
    ElMessage.warning('请先选择证书文件')
    return
  }
  uploadingCerts.value = true
  try {
    const fileNames = certFiles.value.map((f) => f.name)
    certUploadResult.value = await batchUploadCertificates(certFiles.value)
    certUploadResult.value._uploadedNames = fileNames
    notifyUploadResult(certUploadResult.value)
    if (certUploadResult.value.matchedCount > 0) {
      emit('imported')
      certFiles.value = []
    }
  } catch (err) {
    notifyUploadError(err)
  } finally {
    uploadingCerts.value = false
  }
}

async function handleImport() {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择 Excel 文件')
    return
  }
  importing.value = true
  try {
    importResult.value = await importAwards(selectedFile.value)
    if (importResult.value.failCount === 0) {
      ElMessage.success(`成功导入 ${importResult.value.successCount} 条记录`)
      emit('imported')
    } else if (importResult.value.successCount > 0) {
      ElMessage.warning(`成功 ${importResult.value.successCount} 条，失败 ${importResult.value.failCount} 条`)
      emit('imported')
    } else {
      ElMessage.error('导入失败，请检查 Excel 内容')
    }
  } finally {
    importing.value = false
  }
}

function handleClosed() {
  selectedFile.value = null
  selectedFileName.value = ''
  certFiles.value = []
  certUploadResult.value = null
  importResult.value = null
}
</script>

<style scoped>
.import-steps {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.import-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.file-name {
  color: #606266;
  font-size: 13px;
}

.import-btn {
  width: fit-content;
}

.cert-batch-section {
  margin-top: 4px;
  padding: 14px 16px;
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 10px;
}

.cert-batch-title {
  font-size: 14px;
  font-weight: 600;
  color: #334155;
  margin-bottom: 6px;
}

.cert-batch-desc {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 12px;
}

.cert-batch-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.cert-upload-result {
  margin-top: 10px;
}

.cert-result-desc {
  margin: 4px 0;
  font-size: 13px;
  line-height: 1.5;
}

.cert-result-hint {
  margin: 0;
  font-size: 12px;
  color: #64748b;
}

.cert-file-list {
  max-height: 120px;
  overflow-y: auto;
  margin: 4px 0;
  padding: 4px 8px;
  background: #f9fafb;
  border-radius: 6px;
  border: 1px solid #e5e7eb;
}

.cert-file-item {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #4b5563;
  padding: 1px 0;
}

.cert-file-status-table {
  margin-top: 8px;
}

.cert-unmatched-table {
  margin-top: 8px;
}

.import-result {
  margin-top: 8px;
}

.error-table {
  margin-top: 12px;
}
</style>
