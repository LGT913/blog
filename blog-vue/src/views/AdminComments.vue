<script setup>
import { ref, onMounted } from 'vue'
import { adminCommentApi } from '../api'
import { formatTime } from '../utils/format'

const statusOptions = [
  { key: '', label: '全部状态' },
  { key: 'PENDING', label: '待审核' },
  { key: 'APPROVED', label: '已通过' },
  { key: 'REJECTED', label: '已拒绝' },
  { key: 'DELETED', label: '已删除' }
]

const status = ref('PENDING')
const keyword = ref('')
const page = ref(0)
const size = 10
const total = ref(0)
const items = ref([])
const loading = ref(false)
const error = ref('')

const fetchList = async (resetPage = false) => {
  if (resetPage) page.value = 0
  loading.value = true
  error.value = ''
  try {
    const data = await adminCommentApi.page({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      page: page.value,
      size
    })
    items.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取评论失败'
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const approve = async (item) => {
  try {
    await adminCommentApi.approve(item.id)
    await fetchList()
  } catch (e) {
    alert(e.message || '操作失败')
  }
}

const reject = async (item) => {
  const reason = prompt('请输入拒绝原因', '内容不符合社区规范')
  if (reason === null) return
  try {
    await adminCommentApi.reject(item.id, reason)
    await fetchList()
  } catch (e) {
    alert(e.message || '操作失败')
  }
}

const togglePin = async (item) => {
  try {
    await adminCommentApi.pin(item.id, !item.pinned)
    await fetchList()
  } catch (e) {
    alert(e.message || '操作失败')
  }
}

const remove = async (item) => {
  if (!confirm('确定删除这条评论吗？')) return
  const reason = prompt('请输入删除原因（可留空）', '')
  if (reason === null) return
  try {
    await adminCommentApi.remove(item.id, reason)
    await fetchList()
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0 || (total.value && next * size >= total.value)) return
  page.value = next
  fetchList()
}

const statusLabel = (value) => {
  if (value === 'PENDING') return '待审核'
  if (value === 'APPROVED') return '已通过'
  if (value === 'REJECTED') return '已拒绝'
  return '已删除'
}

onMounted(() => fetchList())
</script>

<template>
  <main class="page">
    <div class="page-header">
      <h1 class="page-title">评论审核</h1>
      <p class="page-desc">处理待审核评论、置顶优质评论与删除违规内容</p>
    </div>

    <div class="toolbar">
      <select v-model="status" @change="fetchList(true)">
        <option v-for="option in statusOptions" :key="option.key" :value="option.key">
          {{ option.label }}
        </option>
      </select>
      <input v-model="keyword" placeholder="搜索评论内容" @keyup.enter="fetchList(true)" />
      <button class="btn" @click="fetchList(true)">搜索</button>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="items.length === 0" class="tip">暂无评论</p>

    <ul v-else class="list">
      <li v-for="item in items" :key="item.id" class="item">
        <div class="item-head">
          <span class="user">{{ item.username || '用户' }}</span>
          <span class="states">
            <span v-if="item.pinned" class="badge pinned">置顶</span>
            <span class="badge" :class="item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
          </span>
        </div>
        <p class="content">{{ item.content }}</p>
        <p class="meta">
          <span>文章：{{ item.articleTitle }}</span>
          <span>{{ formatTime(item.createTime) }}</span>
        </p>
        <p v-if="item.reviewReason" class="reason">原因：{{ item.reviewReason }}</p>
        <div class="actions">
          <button v-if="item.status !== 'APPROVED' && item.status !== 'DELETED'" class="btn" @click="approve(item)">通过</button>
          <button v-if="item.status !== 'REJECTED' && item.status !== 'DELETED'" class="btn" @click="reject(item)">拒绝</button>
          <button v-if="item.status === 'APPROVED'" class="btn" @click="togglePin(item)">
            {{ item.pinned ? '取消置顶' : '置顶' }}
          </button>
          <button v-if="item.status !== 'DELETED'" class="btn danger" @click="remove(item)">删除</button>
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
  display: flex;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
  flex-wrap: wrap;
}

.toolbar select,
.toolbar input {
  padding: 8px 12px;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  color: var(--color-text-primary);
  font-size: var(--font-size-sm);
}

.toolbar input {
  flex: 1;
  min-width: 180px;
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

.user {
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.12);
  margin-left: var(--space-2);
}

.badge.pending {
  color: #d6a459;
  background: rgba(214, 164, 89, 0.12);
}

.badge.rejected,
.badge.deleted {
  color: var(--color-error);
  background: var(--color-error-light);
}

.badge.pinned {
  color: var(--color-text-primary);
  background: var(--color-bg-hover);
}

.content {
  margin: var(--space-3) 0;
  color: var(--color-text-primary);
  word-break: break-word;
}

.meta {
  display: flex;
  gap: var(--space-4);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.reason {
  margin-top: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-error);
}

.actions {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
  flex-wrap: wrap;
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

.btn.danger:hover {
  color: var(--color-error);
  border-color: var(--color-error);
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
