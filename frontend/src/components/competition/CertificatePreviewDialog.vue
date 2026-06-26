<template>
  <el-dialog
    v-model="visible"
    :title="fileName || '证明材料预览'"
    width="860px"
    top="5vh"
    append-to-body
    destroy-on-close
    class="cert-preview-dialog"
    @closed="handleClosed"
  >
    <div v-loading="loading" class="preview-body">
      <template v-if="previewUrl">
        <img v-if="isImage" :src="previewUrl" :alt="fileName" class="preview-image" />
        <iframe v-else-if="isPdf" :src="previewUrl" class="preview-pdf" title="PDF 预览" />
        <div v-else class="preview-fallback">
          <el-icon class="fallback-icon"><Document /></el-icon>
          <p>当前文件类型暂不支持在线预览</p>
          <el-button type="primary" @click="downloadFile">下载查看</el-button>
        </div>
      </template>
      <el-empty v-else-if="!loading" :description="errorMessage || '无法加载证明材料'" />
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="previewUrl" type="primary" plain @click="downloadFile">下载</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { Document } from '@element-plus/icons-vue'
import { fetchCertificateBlob } from '@/api/competition'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  fileName: { type: String, default: '' },
  localFile: { type: Object, default: null },
  awardId: { type: [Number, String], default: null }
})

const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const loading = ref(false)
const previewUrl = ref('')
const previewBlob = ref(null)
const errorMessage = ref('')

const lowerName = computed(() => (props.fileName || '').toLowerCase())
const isImage = computed(() => /\.(jpg|jpeg|png|webp)$/i.test(lowerName.value))
const isPdf = computed(() => lowerName.value.endsWith('.pdf'))

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      loadPreview()
    }
  }
)

async function loadPreview() {
  cleanupUrl()
  previewBlob.value = null
  errorMessage.value = ''
  loading.value = true
  try {
    if (props.localFile) {
      previewBlob.value = props.localFile
      previewUrl.value = URL.createObjectURL(props.localFile)
      return
    }
    if (!props.awardId) {
      errorMessage.value = '请先保存记录后再预览'
      return
    }
    const blob = await fetchCertificateBlob(props.awardId)
    previewBlob.value = blob
    previewUrl.value = URL.createObjectURL(blob)
  } catch (err) {
    errorMessage.value = err.message || '证明材料加载失败，请确认文件已上传'
  } finally {
    loading.value = false
  }
}

function downloadFile() {
  if (!previewUrl.value) return
  const link = document.createElement('a')
  link.href = previewUrl.value
  link.download = props.fileName || 'certificate'
  link.click()
}

function cleanupUrl() {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = ''
  }
}

function handleClosed() {
  cleanupUrl()
  previewBlob.value = null
  errorMessage.value = ''
}
</script>

<style scoped>
.cert-preview-dialog :deep(.el-dialog__body) {
  padding: 12px 20px 8px;
}

.preview-body {
  min-height: 420px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8fafc;
  border-radius: 10px;
  border: 1px solid #e5e7eb;
  overflow: hidden;
}

.preview-image {
  max-width: 100%;
  max-height: 70vh;
  object-fit: contain;
  display: block;
}

.preview-pdf {
  width: 100%;
  height: 70vh;
  border: none;
  background: #fff;
}

.preview-fallback {
  text-align: center;
  color: #6b7280;
  padding: 40px;
}

.fallback-icon {
  font-size: 48px;
  color: #9ca3af;
  margin-bottom: 12px;
}
</style>
