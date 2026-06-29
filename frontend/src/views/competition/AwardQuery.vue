<template>
  <div class="award-query page-card">
    <h2 class="page-title">获奖信息查询</h2>

    <div class="toolbar">
      <el-form :inline="true" :model="filters">
        <el-form-item label="年度">
          <el-select v-model="filters.year" clearable placeholder="全部" style="width: 110px">
            <el-option label="全部" value="" />
            <el-option v-for="y in yearOptions" :key="y" :label="y" :value="y" />
          </el-select>
        </el-form-item>
        <el-form-item label="竞赛名称">
          <el-input v-model="filters.competitionName" placeholder="竞赛名称" clearable style="width: 220px" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="filters.studentName" placeholder="学生姓名" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" :loading="loading" @click="handleSearch">查询</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-table v-loading="loading" :data="records" border stripe size="small" :header-cell-style="headerStyle">
      <el-table-column type="index" :index="rowIndex" label="序号" width="55" align="center" />
      <el-table-column prop="year" label="年度" width="70" align="center" />
      <el-table-column prop="competitionName" label="竞赛名称" min-width="220" show-overflow-tooltip />
      <el-table-column prop="studentId" label="学号" width="120" align="center" />
      <el-table-column prop="studentName" label="姓名" width="80" align="center" />
      <el-table-column prop="awardLevel" label="奖励级别" width="90" align="center" />
      <el-table-column prop="instructor" label="指导教师" width="100" align="center" />
      <el-table-column label="状态" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="resolveStatusLabel(row).type" size="small">
            {{ resolveStatusLabel(row).label }}
          </el-tag>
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
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { fetchAwards } from '@/api/competition'
import { resolveStatusLabel, yearOptions } from '@/mock/competition'

const records = ref([])
const loading = ref(false)
const pagination = reactive({
  pageNum: 1,
  pageSize: 20,
  total: 0
})

const filters = reactive({
  year: '',
  competitionName: '',
  studentName: ''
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

function handleSearch() {
  pagination.pageNum = 1
  loadRecords()
}

function handlePageSizeChange() {
  pagination.pageNum = 1
  loadRecords()
}

function rowIndex(index) {
  return (pagination.pageNum - 1) * pagination.pageSize + index + 1
}

onMounted(loadRecords)
</script>

<style scoped>
.award-query {
  padding: 20px 16px 24px;
}

.toolbar {
  margin-bottom: 12px;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
