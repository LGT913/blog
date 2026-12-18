<script setup>
import { ref, reactive, onMounted } from 'vue'
import { reportApi } from '../api'
import { formatTime } from '../utils/format'

const statusOptions = [
  { key: '', label: '全部状态' },
  { key: 'PENDING', label: '待处理' },
  { key: 'RESOLVED', label: '已处理' },
  { key: 'REJECTED', label: '已驳回' }
]

const actionOptions = [
  { key: 'DISMISS', label: '驳回举报' },
  { key: 'DELETE_CONTENT', label: '删除内容' },
  { key: 'HIDE_CONTENT', label: '隐藏内容' },
  { key: 'WARN_USER', label: '警告用户' },
  { key: 'BAN_USER', label: '封禁账号' }
]

const status = ref('PENDING')
const page = ref(0)
const size = 10
const total = ref(0)
const items = ref([])
const loading = ref(false)
const error = ref('')
const drafts = reactive({})

const fetchList = async (resetPage = false) => {
  if (resetPage) page.value = 0
  loading.value = true
  error.value = ''
  try {
    const data = await reportApi.page({
      status: status.value || undefined,
      page: page.value,
      size
    })
    items.value = data?.content || []
    total.value = data?.totalElements || 0
    items.value.forEach(item => {
      if (!drafts[item.id]) drafts[item.id] = { action: 'DISMISS', reason: '' }
    })
  } catch (e) {
    error.value = e.message || '获取举报失败'
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const handle = async (item) => {
  const draft = drafts[item.id]
  if (!draft || !draft.reason.trim()) {
    alert('请填写处理说明')
    return
  }
  if (!confirm(`确定执行「${actionOptions.find(a => a.key === draft.action)?.label}」吗？`)) return
  try {
    await reportApi.handle(item.id, { action: draft.action, reason: draft.reason.trim() })
    await fetchList()
  } catch (e) {
    alert(e.message || '处理失败')
  }
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0 || (total.value && next * size >= total.value)) return
  page.value = next
  fetchList()
}

const statusLabel = (value) => {
  if (value === 'PENDING') return '待处理'
  if (value === 'RESOLVED') return '已处理'
  return '已驳回'
}

const targetLabel = (type) => {
  if (type === 'ARTICLE') return '文章'
  if (type === 'COMMENT') return '评论'
  return '用户'
}

onMounted(() => fetchList())
</script>

<template>
  <main class="page">
    <div class="page-header">
      <h1 class="page-title">举报处理</h1>
      <p class="page-desc">查看举报证据并记录处理动作，处理结果可追溯</p>
    </div>

    <div class="toolbar">
      <select v-model="status" @change="fetchList(true)">
        <option v-for="option in statusOptions" :key="option.key" :value="option.key">
          {{ option.label }}
        </option>
      </select>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="items.length === 0" class="tip">暂无举报</p>

    <ul v-else class="list">
      <li v-for="item in items" :key="item.id" class="item">
        <div class="item-head">
          <span class="target">{{ targetLabel(item.targetType) }} #{{ item.targetId }}</span>
          <span class="badge" :class="item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
        </div>
        <p class="reason">举报理由：{{ item.reason }}</p>
        <p v-if="item.evidence" class="evidence">证据：{{ item.evidence }}</p>
        <p class="meta">
          <span>提交时间：{{ formatTime(item.createTime) }}</span>
          <span v-if="item.handleTime">处理时间：{{ formatTime(item.handleTime) }}</span>
        </p>
        <p v-if="item.handleAction" class="result">
          处理动作：{{ actionOptions.find(a => a.key === item.handleAction)?.label || item.handleAction }}
          <template v-if="item.handleReason">｜说明：{{ item.handleReason }}</template>
        </p>

        <div v-if="item.status === 'PENDING'" class="handle-form">
          <select v-model="drafts[item.id].action">
            <option v-for="option in actionOptions" :key="option.key" :value="option.key">
              {{ option.label }}
            </option>
          </select>
          <input v-model="drafts[item.id].reason" placeholder="处理说明（必填）" maxlength="500" />
          <button class="btn" @click="handle(item)">提交处理</button>
        </div>
      </li>
    </ul>

    <div v-if="total > size" class="pager">
      <button class="btn" :disabled="page === 0" @click="changePage(-1)">上一页</button>
      <span class="pager-info">{{ page + 1 }} / {{ Math.ceil(total / size) }}</span>
      <button class="btn" :disabled="(page + 1) * size >= total" @click="changePage(1)">下一页</button>
    </div>
  </main>
</template>

<style scoped>
.page {
  max-width: 960px;
  margin: 0 auto;
  padding: var(--space-8) var(--space-6);
}

.page-header {
  margin-bottom: var(--space-6);
}

.page-title {
  font-size: var(--font-size-2xl);
  color: var(--color-text-primary);
}

.page-desc {
  margin-top: var(--space-2);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.toolbar {
  margin-bottom: var(--space-4);
}

.toolbar select,
.handle-form select,
.handle-form input {
  padding: 8px 12px;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  color: var(--color-text-primary);
  font-size: var(--font-size-sm);
}

.tip {
  padding: var(--space-8);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.item {
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.item-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.target {
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  color: #d6a459;
  background: rgba(214, 164, 89, 0.12);
}

.badge.resolved {
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.12);
}

.badge.rejected {
  color: var(--color-error);
  background: var(--color-error-light);
}

.reason,
.evidence,
.result {
  margin-top: var(--space-2);
  font-size: var(--font-size-sm);
  color: var(--color-text-primary);
  word-break: break-word;
}

.evidence {
  color: var(--color-text-secondary);
}

.meta {
  display: flex;
  gap: var(--space-4);
  margin-top: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.handle-form {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
  flex-wrap: wrap;
}

.handle-form input {
  flex: 1;
  min-width: 180px;
}

.btn {
  padding: 6px 14px;
  font-size: var(--font-size-sm);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
}

.btn:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  margin-top: var(--space-6);
}

.pager-info {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}
</style>
