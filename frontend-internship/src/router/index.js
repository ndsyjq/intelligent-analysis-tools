import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '@/layout/MainLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: MainLayout,
      redirect: '/internship/import',
      children: [
        {
          path: 'internship/import',
          name: 'InternshipImport',
          component: () => import('@/views/Import.vue'),
          meta: { title: 'Excel 导入', breadcrumb: '学生实习 / Excel 导入' }
        },
        {
          path: 'internship/analytics',
          name: 'InternshipAnalytics',
          component: () => import('@/views/Analytics.vue'),
          meta: { title: '数据分析', breadcrumb: '学生实习 / 数据分析' }
        }
      ]
    }
  ]
})

export default router
