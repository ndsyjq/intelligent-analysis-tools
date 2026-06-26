<template>
  <div class="layout">
    <header class="layout-header">
      <div class="header-left">
        <div class="logo-block">
          <span class="logo-mark">实习</span>
          <div class="logo-text">
            <div class="school-name">大连东软信息学院</div>
            <div class="system-name">实习智能分析系统</div>
          </div>
        </div>
      </div>
      <div class="header-right">
        <el-tooltip content="刷新页面">
          <el-button circle text class="header-icon-btn" @click="reloadPage">
            <el-icon><Refresh /></el-icon>
          </el-button>
        </el-tooltip>
        <div class="user-info">
          <el-avatar :size="30" class="user-avatar">管</el-avatar>
          <span class="user-name">教务管理员</span>
        </div>
      </div>
    </header>

    <div class="layout-body">
      <aside class="layout-sidebar">
        <div class="sidebar-title">功能导航</div>
        <el-menu
          :default-active="activeMenu"
          :default-openeds="['internship']"
          router
          class="sidebar-menu"
        >
          <el-sub-menu index="internship">
            <template #title>
              <el-icon><Briefcase /></el-icon>
              <span>实习管理</span>
            </template>
            <el-menu-item index="/internship/import">
              <el-icon><Upload /></el-icon>
              <span>Excel 导入</span>
            </el-menu-item>
            <el-menu-item index="/internship/analytics">
              <el-icon><DataAnalysis /></el-icon>
              <span>数据分析</span>
            </el-menu-item>
          </el-sub-menu>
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
            <el-icon class="tab-icon"><component :is="tab.icon" /></el-icon>
            {{ tab.title }}
          </div>
        </div>

        <div class="page-container">
          <router-view v-slot="{ Component }">
            <transition name="fade" mode="out-in">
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
const activeMenu = computed(() => route.path)

const openTabs = ref([
  { path: '/internship/import', title: 'Excel 导入', icon: 'Upload' },
  { path: '/internship/analytics', title: '数据分析', icon: 'DataAnalysis' }
])

function reloadPage() {
  router.go(0)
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
  padding: 0 24px;
  background: var(--header-bg);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(20, 90, 104, 0.2);
}

.logo-block {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-mark {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.18);
  backdrop-filter: blur(4px);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 1px;
}

.school-name {
  font-size: 14px;
  font-weight: 600;
}

.system-name {
  font-size: 12px;
  opacity: 0.88;
  margin-top: 1px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-btn {
  color: #fff !important;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 12px 4px 4px;
  background: rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  font-size: 13px;
}

.user-avatar {
  background: linear-gradient(135deg, #4db8c9 0%, #2d9aab 100%);
  font-size: 12px;
}

.user-name {
  padding-right: 4px;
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
  flex-shrink: 0;
}

.sidebar-title {
  padding: 16px 20px 8px;
  font-size: 12px;
  color: #909399;
  font-weight: 500;
  letter-spacing: 0.5px;
}

.sidebar-menu {
  border-right: none;
  background: transparent;
  padding: 0 8px 12px;
}

.sidebar-menu :deep(.el-sub-menu__title),
.sidebar-menu :deep(.el-menu-item) {
  border-radius: var(--radius-sm);
  margin-bottom: 2px;
}

.sidebar-menu :deep(.el-menu-item.is-active) {
  background: var(--primary-soft) !important;
  color: var(--primary) !important;
  font-weight: 600;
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
  padding: 10px 16px 0;
  background: #e5edf0;
  border-bottom: 1px solid var(--border);
  overflow-x: auto;
  flex-shrink: 0;
}

.tab-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  background: #d8e4e8;
  border: 1px solid #c5d5db;
  border-bottom: none;
  border-radius: 8px 8px 0 0;
  font-size: 13px;
  color: #5a6b73;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.15s ease, color 0.15s ease;
}

.tab-item:hover {
  background: #ecf2f4;
  color: var(--primary);
}

.tab-item.active {
  background: #fff;
  color: var(--primary);
  font-weight: 600;
  border-color: var(--border);
  box-shadow: 0 -2px 6px rgba(26, 90, 104, 0.06);
}

.tab-icon {
  font-size: 14px;
}

.page-container {
  flex: 1;
  overflow: auto;
  padding: 20px;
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
