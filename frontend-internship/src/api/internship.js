import axios from 'axios'
import request from '@/utils/request'

export function fetchRecords(params) {
  return request.get('/internship/records', { params })
}

export function fetchImportErrors(params) {
  return request.get('/internship/import/errors', { params })
}

export function fetchAnalytics(params) {
  return request.get('/internship/analytics', { params })
}

export function fetchFilterOptions(field) {
  return request.get(`/internship/filters/${field}`)
}

export async function downloadImportTemplate() {
  const res = await axios.get('/api/internship/import/template', { responseType: 'blob' })
  const url = URL.createObjectURL(res.data)
  const link = document.createElement('a')
  link.href = url
  link.download = '实习信息导入模板.xlsx'
  link.click()
  URL.revokeObjectURL(url)
}

export function importRecords(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/internship/import', formData)
}

export async function downloadExportExcel(params) {
  const res = await axios.get('/api/internship/export/excel', {
    params,
    responseType: 'blob'
  })
  const url = URL.createObjectURL(res.data)
  const link = document.createElement('a')
  link.href = url
  link.download = '实习数据分析.xlsx'
  link.click()
  URL.revokeObjectURL(url)
}

export async function downloadExportPdf(params) {
  const res = await axios.get('/api/internship/export/pdf', {
    params,
    responseType: 'blob'
  })
  const url = URL.createObjectURL(res.data)
  const link = document.createElement('a')
  link.href = url
  link.download = '实习数据分析报告.pdf'
  link.click()
  URL.revokeObjectURL(url)
}

export async function downloadExportWord(params) {
  const res = await axios.get('/api/internship/export/word', {
    params,
    responseType: 'blob'
  })
  const url = URL.createObjectURL(res.data)
  const link = document.createElement('a')
  link.href = url
  link.download = '实习实践质量报告.docx'
  link.click()
  URL.revokeObjectURL(url)
}
