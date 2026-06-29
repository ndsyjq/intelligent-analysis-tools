<template>
  <div class="layout">
    <header class="layout-header">
      <div class="header-left">
        <div class="logo-block">
          <span class="logo-mark">东软</span>
          <div class="logo-text">
            <div class="school-name">大连东软信息学院</div>
            <div class="system-name">竞赛管理系统 · 智能审核</div>
          </div>
        </div>
      </div>
      <div class="header-right">
        <el-tooltip content="刷新">
          <el-button circle text class="header-icon-btn" @click="reloadPage">
            <el-icon><Refresh /></el-icon>
          </el-button>
        </el-tooltip>
        <span class="role-label">当前角色：</span>
        <el-select v-model="currentRole" size="small" class="role-select">
          <el-option label="指导教师" value="teacher" />
          <el-option label="教务审核员" value="auditor" />
        </el-select>
        <div class="user-info">
          <el-avatar :size="28" class="user-avatar">管</el-avatar>
          <span>管理员</span>
        </div>
      </div>
    </header>

    <div class="layout-body">
      <aside class="layout-sidebar">
        <el-menu
          :default-active="activeMenu"
          :default-openeds="['competition']"
          router
          class="sidebar-menu"
        >
          <el-sub-menu index="competition">
            <template #title>
              <el-icon><Trophy /></el-icon>
              <span>学生竞赛</span>
            </template>
            <el-menu-item index="/competition/award-entry">录入获奖信息</el-menu-item>
            <el-menu-item index="/competition/award-query">获奖信息查询</el-menu-item>
            <el-menu-item index="/competition/verify-audit">证书智能审核</el-menu-item>
          </el-sub-menu>
          <el-tooltip content="功能开发中，敬请期待" placement="right">
            <el-menu-item index="/competition/award-entry" disabled>
              <el-icon><Folder /></el-icon>
              <span>文件管理（即将上线）</span>
            </el-menu-item>
          </el-tooltip>
          <el-tooltip content="功能开发中，敬请期待" placement="right">
            <el-menu-item index="/competition/award-entry" disabled>
              <el-icon><DataAnalysis /></el-icon>
              <span>统计报表（即将上线）</span>
            </el-menu-item>
          </el-tooltip>
        </el-menu>
      </aside>

      <main class="layout-main">
        <div class="tabs-bar">
          <div
            v-for="tab in openTabs"
            :key="tab.path"
            class="tab-item"
            :class="{ active: route.path === tab.path }"
            @click="router.push(tab.path)"
          >
            {{ tab.title }}
            <el-icon
              v-if="tab.closable"
              class="tab-close"
              @click.stop="closeTab(tab.path)"
            >
              <Close />
            </el-icon>
          </div>
        </div>

        <div class="page-container">
          <router-view v-slot="{ Component }">
            <transition
              name="animate__animated animate__fadeIn"
              mode="out-in"
              enter-active-class="animate__animated animate__fadeInUp animate__faster"
              leave-active-class="animate__animated animate__fadeOutDown animate__faster"
            >
              <component :is="Component" />
            </transition>
          </router-view>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const currentRole = ref('teacher')

const activeMenu = computed(() => route.path)

const openTabs = ref([
  { path: '/competition/award-entry', title: '录入获奖信息', closable: true },
  { path: '/competition/award-query', title: '获奖信息查询', closable: true },
  { path: '/competition/verify-audit', title: '证书智能审核', closable: true }
])

function reloadPage() {
  router.go(0)
}

function closeTab(path) {
  if (route.path === path) {
    router.push('/competition/award-entry')
  }
  openTabs.value = openTabs.value.filter((tab) => tab.path !== path || !tab.closable)
}
</script>

<style scoped>
.layout {
  height: 100vh;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.layout-header {
  height: 56px;
  padding: 0 20px;
  background: var(--header-bg);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
}

.logo-block {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-mark {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.15);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
}

.school-name {
  font-size: 14px;
  font-weight: 600;
}

.system-name {
  font-size: 12px;
  opacity: 0.85;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-btn {
  color: #fff !important;
}

.role-label {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.85);
}

.role-select {
  width: 120px;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.user-avatar {
  background: linear-gradient(135deg, var(--primary) 0%, var(--primary-light) 100%);
  font-size: 12px;
}

.layout-body {
  flex: 1;
  display: flex;
  min-height: 0;
}

.layout-sidebar {
  width: 210px;
  background: var(--sidebar-bg);
  border-right: 1px solid var(--border);
  overflow-y: auto;
}

.sidebar-menu {
  border-right: none;
  background: transparent;
}

.layout-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--page-bg);
}

.tabs-bar {
  display: flex;
  align-items: flex-end;
  gap: 4px;
  padding: 8px 12px 0;
  background: #e5e7eb;
  border-bottom: 1px solid var(--border);
  overflow-x: auto;
}

.tab-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  background: #e9ecf1;
  border: 1px solid #d1d5db;
  border-bottom: none;
  border-radius: 8px 8px 0 0;
  font-size: 13px;
  color: #6b7280;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.tab-item:hover {
  background: #f3f4f6;
  color: var(--primary);
}

.tab-item.active {
  background: #fff;
  color: var(--primary);
  font-weight: 600;
}

.tab-close {
  font-size: 12px;
}

.page-container {
  flex: 1;
  overflow: auto;
  padding: 16px;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.15s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
