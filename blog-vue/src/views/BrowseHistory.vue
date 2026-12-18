<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { historyApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'
import { formatTime } from '../utils/format'

const router = useRouter()

const items = ref([])
const page = ref(0)
const size = 10
const total = ref(0)
const loading = ref(false)
const error = ref('')

const fetchHistory = async () => {
  loading.value = true
  error.value = ''
  try {
    const data = await historyApi.list(page.value, size)
    items.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取浏览历史失败'
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0 || (total.value && next * size >= total.value)) return
  page.value = next
  fetchHistory()
}

const removeOne = async (item) => {
  try {
    await historyApi.remove(item.articleId)
    items.value = items.value.filter(i => i.articleId !== item.articleId)
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const clearAll = async () => {
  if (!confirm('确定清空全部浏览历史吗？')) return
  try {
    await historyApi.clear()
    items.value = []
    total.value = 0
    page.value = 0
  } catch (e) {
    alert(e.message || '清空失败')
  }
}

const openArticle = (item) => {
  if (item.available) router.push(`/article/${item.articleId}`)
}

onMounted(() => fetchHistory())
</script>

<template>
  <main class="page">
    <ProfileTabs />

    <div class="toolbar">
      <span class="count">最近浏览 {{ total }} 篇</span>
      <button v-if="items.length" class="clear-btn" @click="clearAll">清空历史</button>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="items.length === 0" class="tip">暂无浏览记录</p>

    <ul v-else class="history-list">
      <li v-for="item in items" :key="item.articleId" class="history-item">
        <div class="history-body" @click="openArticle(item)">
          <h3 class="title" :class="{ disabled: !item.available }">{{ item.title }}</h3>
          <p class="summary">{{ item.summary || '暂无摘要' }}</p>
          <div class="meta">
            <span>{{ formatTime(item.time) }}</span>
            <span v-if="!item.available" class="unavailable">内容不可访问</span>
          </div>
        </div>
        <button class="delete-btn" @click="removeOne(item)">删除</button>
      </li>
    </ul>

    <div v-if="total > size" class="pager">
      <button class="btn btn-ghost" :disabled="page === 0" @click="changePage(-1)">上一页</button>
      <span class="pager-info">{{ page + 1 }} / {{ Math.ceil(total / size) }}</span>
      <button class="btn btn-ghost" :disabled="(page + 1) * size >= total" @click="changePage(1)">下一页</button>
    </div>
  </main>
</template>

<style scoped>
.page {
  max-width: 880px;
  margin: 0 auto;
  padding: var(--space-8) var(--space-6);
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: var(--space-4);
}

.count {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.clear-btn {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.clear-btn:hover {
  color: var(--color-error);
}

.tip {
  padding: var(--space-8);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.history-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-4);
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.history-body {
  flex: 1;
  cursor: pointer;
}

.title {
  font-size: var(--font-size-base);
  color: var(--color-text-primary);
}

.title.disabled {
  color: var(--color-text-muted);
}

.summary {
  margin: var(--space-2) 0;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.meta {
  display: flex;
  gap: var(--space-3);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.unavailable {
  color: var(--color-error);
}

.delete-btn {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.delete-btn:hover {
  color: var(--color-error);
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
</style>
