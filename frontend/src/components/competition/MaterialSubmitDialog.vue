<template>
  <el-dialog
    v-model="visible"
    :title="isCreate ? '新增获奖信息' : '提交佐证材料'"
    width="960px"
    top="4vh"
    append-to-body
    destroy-on-close
    class="material-dialog"
    @open="fillFormFromRecord"
    @closed="handleClosed"
  >
    <div class="dialog-body">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" class="material-form">
      <div class="form-section">
        <div class="section-head">
          <span class="section-num">01</span>
          <span class="section-title">基本信息</span>
        </div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="年度" prop="year">
            <el-select v-model="form.year" style="width: 100%">
              <el-option v-for="y in yearOptions" :key="y" :label="y" :value="y" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="竞赛名称" prop="competitionName">
            <el-input v-model="form.competitionName" />
          </el-form-item>
        </el-col>

        <el-col :span="12">
          <el-form-item label="竞赛级别" prop="competitionLevel">
            <el-select v-model="form.competitionLevel" style="width: 100%">
              <el-option v-for="item in competitionLevelOptions" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
        </el-col>

        <template v-if="isCreate">
          <el-col :span="12">
            <el-form-item label="学号" prop="studentId">
              <el-input v-model="form.studentId" placeholder="请输入学号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="姓名" prop="studentName">
              <el-input v-model="form.studentName" placeholder="请输入姓名" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="班级">
              <el-input v-model="form.className" placeholder="如 软件24009" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="系所">
              <el-input v-model="form.department" placeholder="如 软件学院" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="层次">
              <el-select v-model="form.educationLevel" style="width: 100%">
                <el-option v-for="item in educationLevelOptions" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="指导教师">
              <el-input v-model="form.instructor" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="竞赛负责人">
              <el-input v-model="form.competitionLeader" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="是否组队">
              <el-select v-model="form.isTeam" style="width: 100%">
                <el-option label="否" :value="false" />
                <el-option label="是" :value="true" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="form.isTeam" :span="12">
            <el-form-item label="组队名称">
              <el-input v-model="form.teamName" />
            </el-form-item>
          </el-col>
        </template>
        <el-col v-else :span="12">
          <el-form-item label="学号/姓名">
            <el-input :model-value="`${form.studentId}/${form.studentName}`" disabled />
          </el-form-item>
        </el-col>

        <el-col :span="24">
          <el-form-item label="作品名称">
            <el-input v-model="form.workName" type="textarea" :rows="2" />
          </el-form-item>
        </el-col>
      </el-row>
      </div>

      <div class="form-section">
        <div class="section-head">
          <span class="section-num">02</span>
          <span class="section-title">获奖信息</span>
        </div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="获奖等级">
            <el-select v-model="form.awardLevel" style="width: 100%" clearable>
              <el-option v-for="item in awardLevelOptions" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="获奖学期">
            <el-select v-model="form.awardSemester" style="width: 100%">
              <el-option v-for="item in semesterOptions" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
        </el-col>

        <el-col :span="12">
          <el-form-item label="获奖时间">
            <el-date-picker
              v-model="form.awardDate"
              type="date"
              value-format="YYYY-MM-DD"
              style="width: 100%"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="奖励等级">
            <el-select v-model="form.rewardLevel" style="width: 100%" clearable>
              <el-option v-for="item in awardLevelOptions" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
        </el-col>

        <el-col :span="12">
          <el-form-item label="创新实践学分">
            <el-input v-model="form.innovationPractice" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="是否主力">
            <el-select v-model="form.isMainMember" style="width: 100%">
              <el-option label="是" :value="true" />
              <el-option label="否" :value="false" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="2" />
          </el-form-item>
        </el-col>
      </el-row>
      </div>

      <div class="form-section form-section-upload">
        <div class="section-head">
          <span class="section-num">03</span>
          <span class="section-title">证明材料与智能识别</span>
        </div>
        <div class="upload-card">
          <div class="upload-card-left">
            <el-icon class="upload-icon"><UploadFilled /></el-icon>
            <div>
              <div class="upload-title">上传竞赛获奖证书</div>
              <div class="upload-desc">
                支持 JPG / PNG / PDF
                <span v-if="isCreate"> · 新增时保存后自动创建记录</span>
                · 识别前会先保存当前表单
              </div>
              <div
                v-if="form.certificateFileName && !selectedFile && certificateAvailable === false"
                class="upload-warn"
              >
                Excel 导入仅保存了文件名「{{ form.certificateFileName }}」，尚未上传实际文件。
                请重新选择文件上传，或在「Excel 导入」中批量上传证书素材。
              </div>
            </div>
          </div>
          <div class="upload-card-actions">
            <el-upload
              :auto-upload="false"
              :show-file-list="false"
              accept=".jpg,.jpeg,.png,.pdf"
              @change="handleFileChange"
            >
              <el-button type="primary" plain>选择文件</el-button>
            </el-upload>
            <el-button
              v-if="selectedFile || form.certificateFileName"
              type="primary"
              class="recognize-btn"
              :loading="recognizing"
              @click="runRecognition"
            >
              <el-icon v-if="!recognizing" class="btn-icon"><MagicStick /></el-icon>
              智能识别证书
            </el-button>
          </div>
          <button
            v-if="selectedFileName || form.certificateFileName"
            type="button"
            class="file-badge"
            @click="openCertificatePreview"
          >
            <el-icon><Document /></el-icon>
            <span>{{ selectedFileName || form.certificateFileName }}</span>
            <el-icon class="preview-hint"><View /></el-icon>
          </button>
        </div>
      </div>
    </el-form>

    <CertificateVerifyPanel
      v-if="verifyResult"
      :compare-items="verifyResult.compareItems || []"
      :extracted="verifyResult.extracted"
      :summary="verifyResult.summary"
      :recognizing="recognizing"
    />
    </div>

    <template #footer>
      <div class="dialog-footer">
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">
          {{ isCreate ? '新增保存' : '保存' }}
        </el-button>
      </div>
    </template>
  </el-dialog>

  <CertificatePreviewDialog
    v-model="previewVisible"
    :file-name="selectedFileName || form.certificateFileName"
    :local-file="selectedFile"
    :award-id="form.id"
  />
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { Document, MagicStick, UploadFilled, View } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import CertificatePreviewDialog from '@/components/competition/CertificatePreviewDialog.vue'
import CertificateVerifyPanel from '@/components/competition/CertificateVerifyPanel.vue'
import {
  createAward,
  fetchVerifyResult,
  recognizeCertificate,
  saveMaterial,
  uploadCertificate
} from '@/api/competition'
import {
  awardLevelOptions,
  competitionLevelOptions,
  educationLevelOptions,
  semesterOptions,
  yearOptions
} from '@/mock/competition'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  mode: { type: String, default: 'edit' },
  record: { type: Object, default: null }
})

const emit = defineEmits(['update:modelValue', 'saved'])

const visible = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const isCreate = computed(() => props.mode === 'create')
const formRef = ref(null)
const form = reactive(createEmptyForm())
const selectedFile = ref(null)
const selectedFileName = ref('')
const recognizing = ref(false)
const saving = ref(false)
const verifyResult = ref(null)
const previewVisible = ref(false)
const certificateAvailable = ref(null)

const rules = {
  year: [{ required: true, message: '请选择年度', trigger: 'change' }],
  competitionName: [{ required: true, message: '请输入竞赛名称', trigger: 'blur' }],
  competitionLevel: [{ required: true, message: '请选择竞赛级别', trigger: 'change' }],
  studentId: [{ required: true, message: '请输入学号', trigger: 'blur' }],
  studentName: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

watch(
  () => props.record,
  (record) => {
    if (props.modelValue && record) {
      applyRecordToForm(record)
    }
  },
  { deep: true }
)

function createEmptyForm() {
  return {
    id: null,
    year: '2026',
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
    awardLevel: '',
    awardSemester: '第二学期',
    awardDate: '',
    rewardLevel: '',
    innovationPractice: '',
    remark: '',
    certificateFileName: '',
    status: 'pending',
    isMainMember: true
  }
}

function normalizeRecord(record) {
  const data = { ...createEmptyForm(), ...record }
  if (data.awardDate != null && data.awardDate !== '') {
    data.awardDate = String(data.awardDate).slice(0, 10)
  }
  if (data.isMainMember == null) {
    data.isMainMember = true
  }
  if (data.isTeam == null) {
    data.isTeam = false
  }
  return data
}

function applyRecordToForm(record) {
  Object.assign(form, normalizeRecord(record))
  selectedFile.value = null
  selectedFileName.value = record.certificateFileName || ''
  certificateAvailable.value = record.certificateAvailable ?? null
}

async function fillFormFromRecord() {
  if (!props.record) {
    if (isCreate.value) {
      applyRecordToForm(createEmptyForm())
    } else {
      ElMessage.warning('未找到记录数据')
    }
    return
  }
  applyRecordToForm(props.record)
  verifyResult.value = null
  if (!isCreate.value && props.record.id && props.record.certificateFileName) {
    try {
      verifyResult.value = await fetchVerifyResult(props.record.id)
    } catch {
      verifyResult.value = null
    }
  }
}

function buildMaterialPayload() {
  return {
    year: form.year,
    competitionName: form.competitionName,
    competitionLevel: form.competitionLevel,
    workName: form.workName,
    awardLevel: form.awardLevel,
    awardSemester: form.awardSemester,
    awardDate: form.awardDate || null,
    rewardLevel: form.rewardLevel,
    innovationPractice: form.innovationPractice,
    remark: form.remark,
    isMainMember: form.isMainMember
  }
}

function buildCreatePayload() {
  return {
    year: form.year,
    competitionName: form.competitionName,
    competitionLevel: form.competitionLevel,
    studentId: form.studentId,
    studentName: form.studentName,
    className: form.className || null,
    department: form.department || null,
    educationLevel: form.educationLevel || null,
    workName: form.workName || null,
    competitionLeader: form.competitionLeader || null,
    instructor: form.instructor || null,
    isTeam: form.isTeam,
    teamName: form.isTeam ? form.teamName || null : null,
    isMainMember: form.isMainMember,
    awardLevel: form.awardLevel || null,
    awardSemester: form.awardSemester || null,
    awardDate: form.awardDate || null,
    rewardLevel: form.rewardLevel || null,
    innovationPractice: form.innovationPractice || null,
    remark: form.remark || null
  }
}

async function validateForm() {
  if (!formRef.value) return true
  if (!isCreate.value) return true
  try {
    await formRef.value.validate()
    return true
  } catch {
    return false
  }
}

async function ensureSaved() {
  if (form.id) {
    await saveMaterial(form.id, buildMaterialPayload())
    return form.id
  }
  if (!(await validateForm())) {
    throw new Error('validation')
  }
  const created = await createAward(buildCreatePayload())
  Object.assign(form, normalizeRecord(created))
  return created.id
}

function handleFileChange(uploadFile) {
  selectedFile.value = uploadFile.raw
  selectedFileName.value = uploadFile.name
  verifyResult.value = null
}

function openCertificatePreview() {
  if (!selectedFile.value && !form.certificateFileName) {
    ElMessage.warning('请先选择或上传证明材料')
    return
  }
  if (!selectedFile.value && !form.id) {
    ElMessage.warning('请先保存记录后再预览已上传的证明材料')
    return
  }
  if (!selectedFile.value && certificateAvailable.value === false) {
    ElMessage.warning('仅导入了证书文件名，请重新上传文件或在「Excel 导入」中批量上传证书素材')
    return
  }
  previewVisible.value = true
}

async function runRecognition() {
  recognizing.value = true
  verifyResult.value = null
  try {
    const id = await ensureSaved()
    if (selectedFile.value) {
      await uploadCertificate(id, selectedFile.value)
    }
    verifyResult.value = await recognizeCertificate(id, selectedFile.value)
    const items = verifyResult.value?.compareItems || []
    const hasDiff = items.some((item) => (item.status || (item.matched === false ? 'mismatch' : 'match')) === 'mismatch')
    ElMessage({
      type: hasDiff ? 'warning' : 'success',
      message: hasDiff ? '识别完成，发现与填报不一致项，请核对' : '识别完成，证书信息与填报一致'
    })
  } catch (err) {
    if (err.message !== 'validation') {
      throw err
    }
  } finally {
    recognizing.value = false
  }
}

async function handleSave() {
  saving.value = true
  try {
    if (isCreate.value && !form.id) {
      if (!(await validateForm())) return
      const created = await createAward(buildCreatePayload())
      Object.assign(form, normalizeRecord(created))
      if (selectedFile.value) {
        const updated = await uploadCertificate(created.id, selectedFile.value)
        form.certificateFileName = updated.certificateFileName
        certificateAvailable.value = updated.certificateAvailable
        selectedFile.value = null
      }
      ElMessage.success('获奖记录已新增')
    } else {
      if (!form.id) {
        ElMessage.warning('记录无效，请关闭后重试')
        return
      }
      await saveMaterial(form.id, buildMaterialPayload())
      if (selectedFile.value) {
        const updated = await uploadCertificate(form.id, selectedFile.value)
        form.certificateFileName = updated.certificateFileName
        certificateAvailable.value = updated.certificateAvailable
        selectedFile.value = null
      }
      ElMessage.success('佐证材料已保存')
    }
    emit('saved')
    visible.value = false
  } finally {
    saving.value = false
  }
}

function handleClosed() {
  Object.assign(form, createEmptyForm())
  verifyResult.value = null
  selectedFile.value = null
  selectedFileName.value = ''
  formRef.value?.clearValidate()
}
</script>

<style scoped>
.material-dialog :deep(.el-dialog__header) {
  margin-right: 0;
  padding: 18px 24px 14px;
  border-bottom: 1px solid #eef1f6;
}

.material-dialog :deep(.el-dialog__title) {
  font-size: 17px;
  font-weight: 700;
  color: #1f2937;
}

.material-dialog :deep(.el-dialog__body) {
  padding: 0;
  max-height: calc(92vh - 120px);
  overflow-y: auto;
}

.material-dialog :deep(.el-dialog__footer) {
  padding: 14px 24px 18px;
  border-top: 1px solid #eef1f6;
}

.dialog-body {
  padding: 20px 24px 24px;
}

.form-section {
  margin-bottom: 20px;
  padding: 16px 18px 4px;
  background: #fff;
  border: 1px solid #e8ecf3;
  border-radius: 12px;
}

.form-section-upload {
  padding-bottom: 16px;
}

.section-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px dashed #e5e7eb;
}

.section-num {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: linear-gradient(135deg, #5b4b8a 0%, #7c6bae 100%);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}

.section-title {
  font-size: 14px;
  font-weight: 700;
  color: #374151;
}

.material-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.material-form :deep(.el-form-item__label) {
  color: #6b7280;
  font-weight: 500;
}

.material-form :deep(.el-input__wrapper),
.material-form :deep(.el-textarea__inner),
.material-form :deep(.el-select__wrapper) {
  border-radius: 8px;
}

.upload-card {
  padding: 16px 18px;
  background: linear-gradient(135deg, #f8f7fc 0%, #f3f6ff 100%);
  border: 1px dashed #c7d2fe;
  border-radius: 10px;
}

.upload-card-left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.upload-icon {
  font-size: 28px;
  color: #5b4b8a;
  margin-top: 2px;
}

.upload-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  margin-bottom: 4px;
}

.upload-desc {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.5;
}

.upload-warn {
  margin-top: 8px;
  padding: 8px 10px;
  font-size: 12px;
  line-height: 1.5;
  color: #b45309;
  background: #fffbeb;
  border: 1px solid #fcd34d;
  border-radius: 8px;
}

.upload-card-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.recognize-btn {
  background: linear-gradient(135deg, #5b4b8a 0%, #7c6bae 100%);
  border: none;
}

.recognize-btn:hover {
  background: linear-gradient(135deg, #4a3d72 0%, #6b5b95 100%);
}

.btn-icon {
  margin-right: 4px;
}

.file-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding: 6px 12px;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 999px;
  font-size: 12px;
  color: #4b5563;
  max-width: 100%;
  cursor: pointer;
  transition: all 0.2s;
}

.file-badge:hover {
  border-color: #5b4b8a;
  color: #5b4b8a;
  background: #f8f7fc;
  box-shadow: 0 2px 8px rgba(91, 75, 138, 0.12);
}

.file-badge span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.preview-hint {
  font-size: 14px;
  color: #9ca3af;
  flex-shrink: 0;
}

.file-badge:hover .preview-hint {
  color: #5b4b8a;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
