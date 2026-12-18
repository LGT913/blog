/**
 * 时间格式化：后端 LocalDateTime 以 ISO 字符串返回，这里统一展示到分钟
 * @param {string|number|null|undefined} value
 * @returns {string}
 */
export const formatTime = (value) => {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export default formatTime
