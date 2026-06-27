import axios from 'axios'
import request from '@/utils/request'

export function fetchAwards(params) {
  return request.get('/competition/awards', { params })
}

export function fetchAwardDetail(id) {
  return request.get(`/competition/awards/${id}`)
}

export function createAward(data) {
  return request.post('/competition/awards', data)
}

export function fetchAwardStats() {
  return request.get('/competition/stats')
}

export function saveMaterial(id, data) {
  return request.put(`/competition/awards/${id}/material`, data)
}

export function uploadCertificate(id, file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post(`/competition/awards/${id}/certificate`, formData)
}

export async function fetchCertificateBlob(id) {
  const res = await axios.get(`/api/competition/awards/${id}/certificate`, {
    responseType: 'blob'
  })
  const blob = res.data
  if (blob.type?.includes('application/json')) {
    const text = await blob.text()
    const json = JSON.parse(text)
    throw new Error(json.message || '加载失败')
  }
  return blob
}

export const MAX_BATCH_CERT_FILES = 20

export function batchUploadCertificates(files) {
  if (files.length > MAX_BATCH_CERT_FILES) {
    return Promise.reject(new Error(`每次最多上传 ${MAX_BATCH_CERT_FILES} 张证书`))
  }
  const formData = new FormData()
  for (const file of files) {
    formData.append('files', file)
  }
  return request.post('/competition/awards/certificates/batch', formData, {
    timeout: 180000
  })
}

export function fetchRecognizeCandidates(params) {
  return request.get('/competition/awards/recognize/candidates', { params })
}

export function recognizeCertificate(id, file, config = {}) {
  const formData = new FormData()
  if (file) {
    formData.append('file', file)
  }
  return request.post(`/competition/awards/${id}/recognize`, formData, {
    timeout: 300000,
    ...config
  })
}

/** 批量并发识别 — 一次请求，后端线程池并行处理 */
export function batchRecognize(params = {}, threads = 5) {
  return request.post('/competition/awards/recognize/batch', params, {
    params: { threads },
    timeout: 600000  // 10 分钟总超时
  })
}

export function fetchVerifyResult(id) {
  return request.get(`/competition/awards/${id}/verify`)
}

export function auditAward(id, action, remark = '') {
  return request.put(`/competition/awards/${id}/audit`, { action, remark })
}

export async function downloadImportTemplate() {
  const res = await axios.get('/api/competition/awards/import/template', {
    responseType: 'blob'
  })
  const url = URL.createObjectURL(res.data)
  const link = document.createElement('a')
  link.href = url
  link.download = '获奖信息导入模板.xlsx'
  link.click()
  URL.revokeObjectURL(url)
}

export function importAwards(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/competition/awards/import', formData)
}
