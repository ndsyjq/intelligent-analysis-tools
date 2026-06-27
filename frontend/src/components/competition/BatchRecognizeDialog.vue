<template>
  <el-dialog
    v-model="visible"
    title="批量智能识别与比对"
    width="560px"
    :close-on-click-modal="true"
    :show-close="true"
    :before-close="handleBeforeClose"
    destroy-on-close
    @open="handleOpen"
    @closed="handleClosed"
  >
    <el-alert type="warning" :closable="false" show-icon class="tip-alert">
      <template #title>
        <span v-if="scopedMode">仅识别本次上传关联的 {{ candidateIds.length }} 条记录，不会扫描全库。</span>
        <span v-else>手动批量识别会扫描符合条件的全部记录，数据量大时建议分批或按年度筛选。</span>
        后端 {{ DEFAULT_THREADS }} 线程并发调用 FastAPI OCR，一次请求批量完成。
      </template>
    </el-alert>

    <el-form label-width="120px" class="option-form">
      <el-form-item v-if="!scopedMode" label="年度筛选">
        <el-select
          v-model="options.year"
          clearable
          placeholder="全部年度"
          style="width: 180px"
          :disabled="running"
          @change="loadCandidates"
        >
          <el-option v-for="y in yearOptions" :key="y" :label="y" :value="y" />
        </el-select>
        <span v-if="!options.year && candidateIds.length > RECOGNIZE_WARN_THRESHOLD" class="year-hint">
          建议先选年度，避免一次扫描过多记录
        </span>
      </el-form-item>
      <el-form-item v-if="scopedMode" label="识别范围">
        <span class="candidate-text scoped-hint">本批上传关联的记录（{{ candidateIds.length }} 条）</span>
      </el-form-item>
      <el-form-item v-else label="识别范围">
        <el-checkbox v-model="options.skipRecognized" :disabled="running">
          跳过已有识别结果的记录
        </el-checkbox>
      </el-form-item>
      <el-form-item label="待处理">
        <span v-if="loadingCandidates" class="candidate-text">正在统计…</span>
        <span v-else class="candidate-text">
          <strong>{{ candidateIds.length }}</strong> 条记录待识别
          <span v-if="candidateIds.length && estimatedHint" class="estimate-hint">（{{ estimatedHint }}）</span>
        </span>
        <el-button
          v-if="!running"
          type="primary"
          link
          :loading="loadingCandidates"
          @click="loadCandidates"
        >
          刷新
        </el-button>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="showLargeBatchWarning"
      type="warning"
      :closable="false"
      show-icon
      class="scale-alert"
    >
      <template #title>
        当前待处理 {{ candidateIds.length }} 条，全库扫描耗时较长。建议按「年度筛选」缩小范围，或改用「批量上传 → 本批关联后识别」。
      </template>
    </el-alert>

    <div v-if="running || finished" class="progress-section">
      <div class="progress-head">
        <span>{{ progressLabel }}</span>
        <span v-if="running">后端并发处理中…</span>
        <span v-else>{{ progress.current }} / {{ progress.total }}</span>
      </div>
      <el-progress
        v-if="running"
        :percentage="50"
        :indeterminate="true"
        :stroke-width="10"
        :show-text="false"
        color="#5b4b8a"
      />
      <el-progress
        v-else
        :percentage="progressPercent"
        :status="progressStatus"
        :stroke-width="10"
      />
      <div v-if="running" class="progress-current">后端 {{ DEFAULT_THREADS }} 线程并发调用 FastAPI OCR…</div>
      <div v-if="running" class="stop-action">
        <el-button type="danger" size="large" :icon="VideoPause" @click="forceStopAndClose">
          终止并关闭
        </el-button>
      </div>
    </div>

    <div v-if="finished && summary" class="result-summary">
      <el-alert
        v-if="recognizeMeta"
        :type="recognizeMeta.alertType"
        :closable="false"
        show-icon
        class="result-alert"
      >
        <template #title>{{ recognizeMeta.title }}</template>
        <div class="result-alert-body">
          <p>{{ recognizeMeta.description }}</p>
          <p class="result-hint">{{ recognizeMeta.hint }}</p>
        </div>
      </el-alert>

      <el-result
        :icon="resultIcon"
        :title="summaryTitle"
        :sub-title="summarySubTitle"
      />
      <el-table
        v-if="summary.errors.length"
        :data="summary.errors"
        border
        size="small"
        max-height="180"
      >
        <el-table-column prop="studentName" label="姓名" width="90" />
        <el-table-column prop="studentId" label="学号" width="130" />
        <el-table-column prop="message" label="失败原因" min-width="180" show-overflow-tooltip />
      </el-table>
    </div>

    <template #footer>
      <template v-if="running">
        <el-button type="danger" @click="forceStopAndClose">终止并关闭</el-button>
        <el-button plain @click="forceStop">仅终止（保持窗口）</el-button>
      </template>
      <template v-else>
        <el-button @click="visible = false">关闭</el-button>
        <el-button
          v-if="!finished"
          type="primary"
          :disabled="!candidateIds.length || loadingCandidates"
          @click="startBatchRecognize"
        >
          开始批量识别
        </el-button>
      </template>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { VideoPause } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchAwardDetail, fetchRecognizeCandidates, batchRecognize } from '@/api/competition'
import { getRecognizeResultMeta, notifyRecognizeResult } from '@/utils/batchFeedback'
import { yearOptions } from '@/mock/competition'

/** 超过此数量提示缩小范围（不设硬上限） */
const RECOGNIZE_WARN_THRESHOLD = 20
/** 超过此数量开始识别前需二次确认 */
const RECOGNIZE_CONFIRM_THRESHOLD = 50
/** 后端默认并发线程数 */
const DEFAULT_THREADS = 5

let batchAbortController = null

function isAbortError(err) {
  return err?.name === 'CanceledError' || err?.code === 'ERR_CANCELED'
}

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  autoStart: { type: Boolean, default: false },
  /** 限定仅识别这些记录 ID（批量上传后传入） */
  scopeAwardIds: { type: Array, default: null }
})

const scopedMode = computed(() => Array.isArray(props.scopeAwardIds) && props.scopeAwardIds.length > 0)

const emit = defineEmits(['update:modelValue', 'finished', 'closed'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const options = reactive({
  year: '',
  skipRecognized: true
})

const loadingCandidates = ref(false)
const candidateIds = ref([])
const running = ref(false)
const finished = ref(false)
const progress = reactive({
  current: 0,
  total: 0,
  currentId: null
})
const summary = ref(null)

const recognizeMeta = computed(() => getRecognizeResultMeta(summary.value))

const showLargeBatchWarning = computed(() =>
  !scopedMode.value
  && !loadingCandidates.value
  && candidateIds.value.length > RECOGNIZE_WARN_THRESHOLD
)

const estimatedHint = computed(() => {
  const count = candidateIds.value.length
  if (!count) return ''
  return `${count} 条 — 后端 ${DEFAULT_THREADS} 线程并发，约 1~3 分钟`
})

const progressPercent = computed(() => {
  if (!progress.total) return 0
  return Math.round((progress.current / progress.total) * 100)
})

const progressStatus = computed(() => {
  if (running.value) return undefined
  if (summary.value?.cancelled) return 'warning'
  if (summary.value?.failCount > 0) return 'warning'
  return 'success'
})

const progressLabel = computed(() => {
  if (running.value) return '批量识别进度'
  if (summary.value?.cancelled) return '已终止'
  if (finished.value) return '识别完成'
  return '准备就绪'
})

const resultIcon = computed(() => {
  if (!summary.value) return 'info'
  if (summary.value.cancelled) return 'warning'
  if (summary.value.failCount > 0) {
    return summary.value.successCount > 0 ? 'warning' : 'error'
  }
  return 'success'
})

const summaryTitle = computed(() => {
  if (!summary.value) return ''
  if (summary.value.cancelled) return '批量识别已终止'
  if (summary.value.failCount > 0) return '批量识别已完成（部分失败）'
  return '批量识别全部成功'
})

const summarySubTitle = computed(() => {
  if (!summary.value) return ''
  const s = summary.value
  if (s.cancelled) {
    return `已完成 ${s.successCount} 条（一致 ${s.passedCount}，不一致 ${s.diffCount}），失败 ${s.failCount} 条，剩余 ${s.remainingCount} 条未处理`
  }
  return `成功 ${s.successCount} 条（一致 ${s.passedCount}，不一致 ${s.diffCount}），失败 ${s.failCount} 条`
})

function forceStop() {
  if (!running.value) return
  batchAbortController?.abort()
  batchAbortController = null
  running.value = false
  progress.currentId = null
  ElMessage.warning('已终止批量识别请求')
}

function forceStopAndClose() {
  forceStop()
  visible.value = false
}

function handleBeforeClose(done) {
  if (running.value) forceStop()
  done()
}

async function handleOpen() {
  await loadCandidates()
  if (props.autoStart && candidateIds.value.length) {
    startBatchRecognize()
  } else if (props.autoStart && !candidateIds.value.length) {
    ElMessage.warning('没有可识别的记录，请确认证书已上传')
  }
}

async function loadCandidates() {
  loadingCandidates.value = true
  try {
    const params = { skipRecognized: options.skipRecognized }
    if (scopedMode.value) {
      params.awardIds = props.scopeAwardIds
    } else if (options.year) {
      params.year = options.year
    }
    const data = await fetchRecognizeCandidates(params)
    candidateIds.value = data.awardIds || []
  } finally {
    loadingCandidates.value = false
  }
}

async function startBatchRecognize() {
  if (!candidateIds.value.length) {
    ElMessage.warning('没有可识别的记录，请先批量上传证书')
    return
  }

  if (!scopedMode.value && candidateIds.value.length >= RECOGNIZE_CONFIRM_THRESHOLD) {
    try {
      await ElMessageBox.confirm(
        `即将识别 ${candidateIds.value.length} 条记录，后端 ${DEFAULT_THREADS} 线程并发处理。\n\n确定继续吗？`,
        '批量识别规模较大',
        { type: 'warning', confirmButtonText: '继续识别', cancelButtonText: '取消' }
      )
    } catch { return }
  }

  // 构建请求参数（与 candidates 查询一致）
  const params = { skipRecognized: options.skipRecognized }
  if (scopedMode.value) {
    params.awardIds = props.scopeAwardIds
  } else if (options.year) {
    params.year = options.year
  }

  batchAbortController?.abort()
  batchAbortController = new AbortController()

  running.value = true
  finished.value = false
  summary.value = null
  progress.total = candidateIds.value.length
  progress.current = 0
  progress.currentId = null

  const result = {
    successCount: 0, failCount: 0, passedCount: 0, diffCount: 0,
    cancelled: false, remainingCount: 0, errors: []
  }

  try {
    const signal = batchAbortController.signal
    const response = await batchRecognize(params, DEFAULT_THREADS)

    if (signal.aborted) {
      result.cancelled = true
      result.remainingCount = candidateIds.value.length
      return
    }

    const items = response.items || []
    progress.current = items.length
    progress.total = items.length

    for (const item of items) {
      if (item.success && item.verifyResult) {
        result.successCount++
        const hasDiff = (item.verifyResult.compareItems || []).some(
          (i) => (i.status || (i.matched === false ? 'mismatch' : 'match')) === 'mismatch'
        )
        if (hasDiff) result.diffCount++
        else result.passedCount++
        if (item.verifyResult.reused) result.reusedCount = (result.reusedCount || 0) + 1
      } else {
        result.failCount++
        let studentName = '—'
        let studentId = String(item.awardId)
        try {
          const detail = await fetchAwardDetail(item.awardId)
          studentName = detail.studentName || studentName
          studentId = detail.studentId || studentId
        } catch { /* ignore */ }
        result.errors.push({
          awardId: item.awardId,
          studentName,
          studentId,
          message: item.error || '识别失败'
        })
      }
    }
  } catch (err) {
    if (isAbortError(err)) {
      result.cancelled = true
      result.remainingCount = candidateIds.value.length - progress.current
    } else {
      ElMessage.error('批量识别请求失败: ' + (err.message || '未知错误'))
      result.failCount = candidateIds.value.length - result.successCount
    }
  } finally {
    running.value = false
    progress.currentId = null
    batchAbortController = null

    if (visible.value) {
      finished.value = true
      summary.value = result
      loadCandidates()
    }
    emit('finished', result)
    if (result.successCount > 0 || result.failCount > 0 || result.cancelled) {
      notifyRecognizeResult(result)
    }
  }
}

function handleClosed() {
  batchAbortController?.abort()
  batchAbortController = null
  running.value = false
  finished.value = false
  summary.value = null
  progress.current = 0
  progress.total = 0
  progress.currentId = null
  candidateIds.value = []
  emit('closed')
}
</script>

<style scoped>
.tip-alert {
  margin-bottom: 16px;
}

.option-form {
  margin-bottom: 8px;
}

.option-form :deep(.el-form-item) {
  margin-bottom: 12px;
}

.candidate-text {
  font-size: 14px;
  color: #374151;
  margin-right: 8px;
}

.year-hint {
  display: block;
  margin-top: 6px;
  font-size: 12px;
  color: #e6a23c;
}

.estimate-hint {
  color: #64748b;
  font-size: 12px;
  font-weight: normal;
}

.scale-alert {
  margin-bottom: 12px;
}

.progress-section {
  margin: 16px 0 8px;
  padding: 14px 16px;
  background: #f8fafc;
  border-radius: 12px;
  border: 1px solid #e5e7eb;
}

.progress-head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: #64748b;
  margin-bottom: 10px;
}

.scoped-hint {
  color: #5b4b8a;
  font-size: 13px;
}

.progress-current {
  margin-top: 8px;
  font-size: 12px;
  color: #5b4b8a;
}

.stop-action {
  margin-top: 14px;
  display: flex;
  justify-content: center;
}

.stop-action .el-button {
  width: 100%;
  font-weight: 600;
}

.result-summary {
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
</style>
