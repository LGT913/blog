<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { favoriteApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'
import { formatTime } from '../utils/format'

const router = useRouter()

const items = ref([])
const page = ref(0)
const size = 10
const total = ref(0)
const loading = ref(false)
const error = ref('')

const fetchFavorites = async () => {
  loading.value = true
  error.value = ''
  try {
    const data = await favoriteApi.my(page.value, size)
    items.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取收藏失败'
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
  fetchFavorites()
}

const removeFavorite = async (item) => {
  if (!confirm('确定取消收藏吗？')) return
  try {
    await favoriteApi.remove(item.articleId)
    items.value = items.value.filter(i => i.articleId !== item.articleId)
  } catch (e) {
    alert(e.message || '取消收藏失败')
  }
}

const openArticle = (item) => {
  if (item.available) router.push(`/article/${item.articleId}`)
}

onMounted(() => fetchFavorites())
</script>

<template>
  <main class="page">
    <ProfileTabs />

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="items.length === 0" class="tip">还没有收藏文章</p>

    <ul v-else class="card-list">
      <li v-for="item in items" :key="item.articleId" class="card">
        <div class="card-body" @click="openArticle(item)">
          <h3 class="card-title" :class="{ disabled: !item.available }">{{ item.title }}</h3>
          <p class="card-summary">{{ item.summary || '暂无摘要' }}</p>
          <div class="card-meta">
            <span>{{ formatTime(item.time) }}</span>
            <span v-if="!item.available" class="unavailable">已下架或已删除</span>
            <span v-else>浏览 {{ item.viewCount }} · 点赞 {{ item.likeCount }}</span>
          </div>
        </div>
        <button class="remove-btn" @click="removeFavorite(item)">取消收藏</button>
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

.tip {
  padding: var(--space-8);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.card-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-4);
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.card-body {
  flex: 1;
  cursor: pointer;
}

.card-title {
  font-size: var(--font-size-lg);
  color: var(--color-text-primary);
}

.card-title.disabled {
  color: var(--color-text-muted);
}

.card-summary {
  margin: var(--space-2) 0;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.card-meta {
  display: flex;
  gap: var(--space-3);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.unavailable {
  color: var(--color-error);
}

.remove-btn {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  white-space: nowrap;
}

.remove-btn:hover {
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
