/** 格式化为 yyyy-MM-dd HH:mm:ss */
export function formatDateTime(value) {
  if (!value) return '—'
  const text = String(value).replace('T', ' ')
  return text.length >= 19 ? text.slice(0, 19) : text
}
