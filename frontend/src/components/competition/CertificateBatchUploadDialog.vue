<template>
  <el-dialog
    v-model="visible"
    title="批量上传证书并自动关联"
    width="640px"
    destroy-on-close
    @closed="handleClosed"
  >
    <el-alert type="info" :closable="false" show-icon class="tip-alert">
      <template #title>
        按<strong>文件名</strong>与 Excel 中的「证书文件名」自动匹配，每次最多上传
        <strong>{{ MAX_BATCH_CERT_FILES }}</strong> 张，可多次操作直至全部关联完成。
      </template>
    </el-alert>

    <div class="upload-zone">
      <el-upload
        drag
        multiple
        :limit="MAX_BATCH_CERT_FILES"
        :auto-upload="false"
        :show-file-list="false"
        accept=".jpg,.jpeg,.png,.pdf"
        @change="handleFilesChange"
        @exceed="handleExceed"
      >
        <el-icon class="upload-icon"><UploadFilled /></el-icon>
        <div class="upload-text">将证书拖到此处，或点击选择</div>
        <div class="upload-hint">JPG / PNG / PDF，每次最多 {{ MAX_BATCH_CERT_FILES }} 张</div>
      </el-upload>
    </div>

    <div v-if="selectedFiles.length" class="file-summary">
      <div class="file-summary-head">
        已选择 <strong>{{ selectedFiles.length }}</strong> / {{ MAX_BATCH_CERT_FILES }} 张
        <el-button type="primary" link @click="clearFiles">清空</el-button>
      </div>
      <div class="file-list">
        <div v-for="(f, idx) in selectedFiles" :key="idx" class="file-item">
          <span class="file-icon">📄</span>
          <span class="file-name" :title="f.name">{{ f.name }}</span>
        </div>
      </div>
    </div>

    <el-checkbox v-model="autoRecognize" class="auto-recognize">
      关联成功后仅识别<strong>本批关联</strong>的记录（不扫全库，推荐）
    </el-checkbox>

    <el-button
      type="primary"
      class="submit-btn"
      :loading="uploading"
      :disabled="!selectedFiles.length"
      @click="handleUpload"
    >
      {{ uploading ? '上传关联中…' : '开始关联到竞赛记录' }}
    </el-button>

    <div v-if="uploadResult" class="upload-result">
      <el-alert
        v-if="resultMeta"
        :type="resultMeta.alertType"
        :closable="false"
        show-icon
        class="result-alert"
      >
        <template #title>{{ resultMeta.title }}</template>
        <div class="result-alert-body">
          <p>{{ resultMeta.description }}</p>
          <p class="result-hint">{{ resultMeta.hint }}</p>
        </div>
      </el-alert>

      <el-result
        :icon="resultMeta?.icon || 'info'"
        :title="resultTitle"
        :sub-title="resultSubTitle"
      />

      <el-table
        v-if="uploadResult"
        :data="fileStatusRows"
        border
        size="small"
        max-height="260"
        class="file-status-table"
      >
        <el-table-column prop="name" label="文件名" min-width="260" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.matched ? 'success' : 'danger'" size="small" effect="plain">
              {{ row.matched ? '已关联' : '未匹配' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="hasUnmatched" label="处理建议" min-width="180">
          <template #default="{ row }">
            <span v-if="!row.matched" class="unmatched-hint">请改为与 Excel「证书文件名」完全一致后重新上传</span>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="uploadResult.matchedCount > 0" class="result-actions">
        <el-button type="primary" plain @click="clearForNextBatch">继续上传下一批</el-button>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { UploadFilled } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { MAX_BATCH_CERT_FILES, batchUploadCertificates } from '@/api/competition'
import {
  getUploadResultMeta,
  notifyUploadError,
  notifyUploadResult
} from '@/utils/batchFeedback'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'uploaded', 'start-batch-recognize'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const selectedFiles = ref([])
const uploading = ref(false)
const uploadResult = ref(null)
const autoRecognize = ref(false)

const unmatchedSet = computed(() =>
  new Set(uploadResult.value?.unmatchedFiles || [])
)

const hasUnmatched = computed(() => unmatchedSet.value.size > 0)

const fileStatusRows = computed(() => {
  const result = uploadResult.value
  if (!result) return []
  // 从上传时的文件名列表获取全部文件
  const allFiles = (result._uploadedNames && result._uploadedNames.length)
    ? result._uploadedNames
    : [...unmatchedSet.value]
  return allFiles.map((name) => ({
    name,
    matched: !unmatchedSet.value.has(name)
  }))
})

const unmatchedRows = computed(() =>
  (uploadResult.value?.unmatchedFiles || []).map((name) => ({ name }))
)

const resultMeta = computed(() => getUploadResultMeta(uploadResult.value))

const resultTitle = computed(() => {
  if (!uploadResult.value) return ''
  const { matchedCount, unmatchedCount } = uploadResult.value
  if (matchedCount === 0) return '0 条关联成功'
  if (unmatchedCount > 0) return `${matchedCount} 条关联成功`
  return `${matchedCount} 条全部关联成功`
})

const resultSubTitle = computed(() => {
  if (!uploadResult.value) return ''
  const { totalFiles, matchedCount, unmatchedCount } = uploadResult.value
  return `共 ${totalFiles} 个文件，成功关联 ${matchedCount} 条，未匹配 ${unmatchedCount} 个`
})

function handleFilesChange(_uploadFile, uploadFiles) {
  const files = uploadFiles.map((item) => item.raw).filter(Boolean)
  selectedFiles.value = files.slice(0, MAX_BATCH_CERT_FILES)
  uploadResult.value = null
}

function handleExceed() {
  ElMessage.warning(`每次最多选择 ${MAX_BATCH_CERT_FILES} 张证书，请分批上传`)
}

function clearFiles() {
  selectedFiles.value = []
  uploadResult.value = null
}

function clearForNextBatch() {
  selectedFiles.value = []
  uploadResult.value = null
  ElMessage.info(`请继续选择下一批证书（每次最多 ${MAX_BATCH_CERT_FILES} 张）`)
}

async function handleUpload() {
  if (!selectedFiles.value.length) {
    ElMessage.warning('请先选择证书文件')
    return
  }
  uploading.value = true
  try {
    const fileNames = selectedFiles.value.map((f) => f.name)
    uploadResult.value = await batchUploadCertificates(selectedFiles.value)
    uploadResult.value._uploadedNames = fileNames
    notifyUploadResult(uploadResult.value)
    if (uploadResult.value.matchedCount > 0) {
      emit('uploaded')
      selectedFiles.value = []
      if (autoRecognize.value) {
        emit('start-batch-recognize', uploadResult.value.matchedAwardIds || [])
      }
    }
  } catch (err) {
    notifyUploadError(err)
  } finally {
    uploading.value = false
  }
}

function handleClosed() {
  selectedFiles.value = []
  uploadResult.value = null
}
</script>

<style scoped>
.tip-alert {
  margin-bottom: 16px;
}

.upload-zone {
  margin-bottom: 12px;
}

.upload-zone :deep(.el-upload-dragger) {
  border-radius: 12px;
  padding: 28px 20px;
}

.upload-icon {
  font-size: 42px;
  color: #5b4b8a;
  margin-bottom: 8px;
}

.upload-text {
  font-size: 14px;
  color: #374151;
  margin-bottom: 4px;
}

.upload-hint {
  font-size: 12px;
  color: #9ca3af;
}

.file-summary {
  margin-bottom: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 10px 12px;
  background: #f9fafb;
}

.file-summary-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}

.file-list {
  max-height: 150px;
  overflow-y: auto;
}

.file-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 2px 0;
  font-size: 12px;
  color: #4b5563;
}

.file-icon {
  flex-shrink: 0;
  font-size: 14px;
}

.file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.auto-recognize {
  display: block;
  margin-bottom: 14px;
  color: #374151;
}

.submit-btn {
  width: 100%;
  margin-bottom: 8px;
}

.upload-result {
  margin-top: 8px;
}

.result-alert {
  margin-bottom: 12px;
}

.result-alert-body p {
  margin: 0 0 6px;
  line-height: 1.55;
  font-size: 13px;
}

.result-hint {
  color: #64748b;
  font-size: 12px;
}

.result-actions {
  display: flex;
  justify-content: center;
  margin-top: 12px;
}

.file-status-table {
  margin-top: 8px;
}

.unmatched-table {
  margin-top: 8px;
}

.unmatched-hint {
  font-size: 12px;
  color: #909399;
}
</style>
