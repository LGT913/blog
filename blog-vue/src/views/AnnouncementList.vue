<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { noticeApi } from '../api'
import { formatTime } from '../utils/format'

const router = useRouter()

const notices = ref([])
const loading = ref(false)
const error = ref('')

const fetchNotices = async () => {
  loading.value = true
  error.value = ''
  try {
    notices.value = await noticeApi.publicList()
  } catch (e) {
    error.value = e.message || '获取公告失败'
    notices.value = []
  } finally {
    loading.value = false
  }
}

onMounted(() => fetchNotices())
</script>

<template>
  <main class="page">
    <div class="page-header">
      <h1 class="page-title">站点公告</h1>
      <p class="page-desc">发布、置顶与生效期内的公告会展示在这里</p>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="notices.length === 0" class="tip">暂无公告</p>

    <ul v-else class="list">
      <li v-for="item in notices" :key="item.id" class="item" @click="router.push(`/notice/${item.id}`)">
        <div class="item-head">
          <span class="title">{{ item.title }}</span>
          <span v-if="item.pinned" class="badge">置顶</span>
        </div>
        <p class="meta">{{ formatTime(item.effectiveTime || item.createTime) }}</p>
      </li>
    </ul>
  </main>
</template>

<style scoped>
.page {
  max-width: 820px;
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
  cursor: pointer;
  transition: border-color var(--transition-fast);
}

.item:hover {
  border-color: var(--color-primary);
}

.item-head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.title {
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.12);
}

.meta {
  margin-top: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}
</style>
