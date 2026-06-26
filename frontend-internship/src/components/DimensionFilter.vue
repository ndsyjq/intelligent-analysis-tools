<template>
  <div class="filter-panel">
    <el-form :inline="true" :model="filters" class="filter-form">
      <el-form-item label="学期">
        <el-select v-model="filters.semester" clearable placeholder="全部" style="width: 160px">
          <el-option v-for="item in options.semester" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="专业">
        <el-select v-model="filters.major" clearable placeholder="全部" style="width: 160px">
          <el-option v-for="item in options.major" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="年级">
        <el-select v-model="filters.grade" clearable placeholder="全部" style="width: 120px">
          <el-option v-for="item in options.grade" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="实习类型">
        <el-select v-model="filters.internshipType" clearable placeholder="全部" style="width: 140px">
          <el-option v-for="item in options.internshipType" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item label="学号">
        <el-input v-model="filters.studentId" clearable placeholder="学号" style="width: 140px" />
      </el-form-item>
      <el-form-item label="姓名">
        <el-input v-model="filters.studentName" clearable placeholder="姓名" style="width: 120px" />
      </el-form-item>
      <el-form-item class="filter-actions-item">
        <div class="filter-actions">
          <slot name="actions" />
        </div>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { fetchFilterOptions } from '@/api/internship'

const filters = defineModel({ type: Object, required: true })

const options = reactive({
  semester: [],
  major: [],
  grade: [],
  internshipType: []
})

async function loadOptions() {
  const [semester, major, grade, internshipType] = await Promise.all([
    fetchFilterOptions('semester'),
    fetchFilterOptions('major'),
    fetchFilterOptions('grade'),
    fetchFilterOptions('internshipType')
  ])
  options.semester = semester
  options.major = major
  options.grade = grade
  options.internshipType = internshipType
}

onMounted(loadOptions)

defineExpose({ reloadOptions: loadOptions })
</script>

<style scoped>
.filter-form :deep(.el-form-item) {
  margin-bottom: 12px;
  margin-right: 16px;
}

.filter-actions-item {
  display: flex;
  align-items: flex-end;
}

.filter-actions-item :deep(.el-form-item__content) {
  flex-wrap: wrap;
}
</style>
