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
        每张唯一证书约 1 次 Kimi 调用；同一证书多人共用时会自动复用识别结果。
        识别过程中可随时点击「终止并关闭」停止后续调用。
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
        <span>{{ progress.current }} / {{ progress.total }}</span>
      </div>
      <el-progress
        :percentage="progressPercent"
        :status="progressStatus"
        :stroke-width="10"
        striped
        :striped-flow="running"
      />
      <div v-if="running" class="progress-current">正在处理 ID {{ progress.currentId }}…</div>
      <div v-if="running" class="stop-action">
        <el-button type="danger" size="large" :icon="VideoPause" @click="forceStopAndClose">
          终止并关闭（停止后续 Kimi 调用）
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
import { fetchAwardDetail, fetchRecognizeCandidates, recognizeCertificate } from '@/api/competition'
import { getRecognizeResultMeta, notifyRecognizeResult } from '@/utils/batchFeedback'
import { yearOptions } from '@/mock/competition'

/** 与后端 llm.request-interval-ms 大致对齐，用于耗时估算 */
const RECOGNIZE_INTERVAL_MS = 15000
const MAX_RETRIES_ON_RATE_LIMIT = 3
/** 超过此数量提示缩小范围（不设硬上限） */
const RECOGNIZE_WARN_THRESHOLD = 20
/** 超过此数量开始识别前需二次确认 */
const RECOGNIZE_CONFIRM_THRESHOLD = 50

let batchAbortController = null
let batchRunId = 0

function createAbortError() {
  const error = new Error('批量识别已终止')
  error.name = 'AbortError'
  return error
}

function isAbortError(err) {
  return err?.name === 'AbortError'
    || err?.name === 'CanceledError'
    || err?.code === 'ERR_CANCELED'
}

function cancellableSleep(ms, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(createAbortError())
      return
    }
    const timer = setTimeout(resolve, ms)
    const onAbort = () => {
      clearTimeout(timer)
      reject(createAbortError())
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

function isRateLimitError(err) {
  const msg = err?.message || ''
  return msg.includes('429') || msg.includes('过于频繁') || msg.includes('繁忙')
    || msg.toLowerCase().includes('too many requests') || msg.toLowerCase().includes('overloaded')
}

async function recognizeWithRetry(id, signal) {
  let lastError = null
  for (let attempt = 1; attempt <= MAX_RETRIES_ON_RATE_LIMIT; attempt++) {
    if (signal?.aborted) {
      throw createAbortError()
    }
    try {
      return await recognizeCertificate(id, null, { signal })
    } catch (err) {
      if (isAbortError(err)) {
        throw err
      }
      lastError = err
      if (isRateLimitError(err) && attempt < MAX_RETRIES_ON_RATE_LIMIT) {
        await cancellableSleep(RECOGNIZE_INTERVAL_MS * attempt, signal)
        continue
      }
      throw err
    }
  }
  throw lastError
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
  const minMinutes = Math.max(1, Math.ceil((count * RECOGNIZE_INTERVAL_MS) / 60000))
  const parts = [`约 ${minMinutes} 分钟起`]
  parts.push('每张唯一证书约 1 次 Kimi 调用')
  if (count > 1) {
    parts.push('共用证书会自动复用')
  }
  return parts.join('，')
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

function isBatchCancelled(runId) {
  return runId !== batchRunId
}

function forceStop() {
  if (!running.value) {
    return
  }
  batchRunId++
  batchAbortController?.abort()
  batchAbortController = null
  running.value = false
  progress.currentId = null
  ElMessage.warning('已终止，后续记录不会再调用 Kimi')
}

function forceStopAndClose() {
  forceStop()
  visible.value = false
}

function handleBeforeClose(done) {
  if (running.value) {
    forceStop()
  }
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
    const params = {
      skipRecognized: options.skipRecognized
    }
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

function finishBatch(result, runId) {
  if (runId !== batchRunId && !result.cancelled) {
    return
  }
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

async function startBatchRecognize() {
  if (!candidateIds.value.length) {
    ElMessage.warning('没有可识别的记录，请先批量上传证书')
    return
  }

  if (!scopedMode.value && candidateIds.value.length >= RECOGNIZE_CONFIRM_THRESHOLD) {
    const minutes = Math.ceil((candidateIds.value.length * RECOGNIZE_INTERVAL_MS) / 60000)
    try {
      await ElMessageBox.confirm(
        `即将识别 ${candidateIds.value.length} 条记录，预计至少 ${minutes} 分钟（受 Kimi 限流影响可能更长）。\n\n建议：先按年度筛选缩小范围，或分批上传后使用「本批关联后识别」。\n\n确定继续全量识别吗？`,
        '批量识别规模较大',
        { type: 'warning', confirmButtonText: '继续识别', cancelButtonText: '取消' }
      )
    } catch {
      return
    }
  }

  batchRunId++
  const runId = batchRunId
  batchAbortController?.abort()
  batchAbortController = new AbortController()
  const signal = batchAbortController.signal

  running.value = true
  finished.value = false
  summary.value = null
  progress.total = candidateIds.value.length
  progress.current = 0

  const result = {
    successCount: 0,
    failCount: 0,
    passedCount: 0,
    diffCount: 0,
    cancelled: false,
    remainingCount: 0,
    errors: []
  }

  try {
    for (let index = 0; index < candidateIds.value.length; index++) {
      if (isBatchCancelled(runId) || signal.aborted) {
        result.cancelled = true
        result.remainingCount = candidateIds.value.length - index
        break
      }

      const id = candidateIds.value[index]
      progress.currentId = id
      let reusedResult = false
      try {
        const verify = await recognizeWithRetry(id, signal)
        reusedResult = !!verify.reused
        if (isBatchCancelled(runId)) {
          result.cancelled = true
          result.remainingCount = candidateIds.value.length - index - 1
          break
        }
        result.successCount++
        const hasDiff = (verify.compareItems || []).some(
          (item) => (item.status || (item.matched === false ? 'mismatch' : 'match')) === 'mismatch'
        )
        if (hasDiff) {
          result.diffCount++
        } else {
          result.passedCount++
        }
        if (reusedResult) {
          result.reusedCount = (result.reusedCount || 0) + 1
        }
      } catch (err) {
        if (isAbortError(err) || isBatchCancelled(runId)) {
          result.cancelled = true
          result.remainingCount = candidateIds.value.length - index
          break
        }
        result.failCount++
        let studentName = '—'
        let studentId = String(id)
        try {
          const detail = await fetchAwardDetail(id)
          studentName = detail.studentName || studentName
          studentId = detail.studentId || studentId
        } catch {
          // ignore
        }
        const message = isRateLimitError(err)
          ? 'Kimi 服务繁忙或限流，请等待 1~2 分钟后再试'
          : err.message || '识别失败'
        result.errors.push({
          awardId: id,
          studentName,
          studentId,
          message
        })
      } finally {
        if (isBatchCancelled(runId)) {
          result.cancelled = true
          result.remainingCount = Math.max(result.remainingCount, candidateIds.value.length - index - 1)
          progress.current++
          break
        }
        progress.current++
        if (index < candidateIds.value.length - 1 && !reusedResult) {
            try {
              await cancellableSleep(RECOGNIZE_INTERVAL_MS, signal)
            } catch (err) {
              if (isAbortError(err) || isBatchCancelled(runId)) {
                result.cancelled = true
                result.remainingCount = candidateIds.value.length - index - 1
              } else {
                throw err
              }
              break
            }
        }
      }
    }
  } catch (err) {
    if (isAbortError(err) || isBatchCancelled(runId)) {
      result.cancelled = true
      result.remainingCount = Math.max(0, candidateIds.value.length - progress.current)
    } else {
      throw err
    }
  } finally {
    finishBatch(result, runId)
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
