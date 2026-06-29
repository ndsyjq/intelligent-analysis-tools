import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api',
  timeout: 120000
})

request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res.code !== 200) {
      ElMessage.error(res.message || '操作未成功，请稍后重试')
      return Promise.reject(new Error(res.message || '操作未成功，请稍后重试'))
    }
    return res.data
  },
  (error) => {
    if (error.code === 'ERR_CANCELED' || error.name === 'CanceledError' || error.name === 'AbortError') {
      return Promise.reject(error)
    }
    ElMessage.error(error.response?.data?.message || error.message || '网络连接异常，请检查网络后重试')
    return Promise.reject(error)
  }
)

export default request
