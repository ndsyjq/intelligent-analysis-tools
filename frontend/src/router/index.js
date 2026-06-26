import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '@/layout/MainLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: MainLayout,
      redirect: '/competition/award-entry',
      children: [
        {
          path: 'competition/award-entry',
          name: 'AwardEntry',
          component: () => import('@/views/competition/AwardEntry.vue'),
          meta: { title: '录入获奖信息', breadcrumb: '学生竞赛 / 录入获奖信息' }
        },
        {
          path: 'competition/award-query',
          name: 'AwardQuery',
          component: () => import('@/views/competition/AwardQuery.vue'),
          meta: { title: '获奖信息查询', breadcrumb: '学生竞赛 / 获奖信息查询' }
        },
        {
          path: 'competition/verify-audit',
          name: 'VerifyAudit',
          component: () => import('@/views/competition/VerifyAudit.vue'),
          meta: { title: '证书智能审核', breadcrumb: '学生竞赛 / 证书智能审核' }
        }
      ]
    }
  ]
})

export default router
