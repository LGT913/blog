<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { noticeApi } from '../api'
import { formatTime } from '../utils/format'

const route = useRoute()
const router = useRouter()

const notice = ref(null)
const loading = ref(false)
const error = ref('')

const fetchNotice = async () => {
  loading.value = true
  error.value = ''
  try {
    notice.value = await noticeApi.detail(route.params.id)
  } catch (e) {
    error.value = e.message || '公告不存在或已下架'
  } finally {
    loading.value = false
  }
}

onMounted(() => fetchNotice())
</script>

<template>
  <main class="page">
    <button class="back" @click="router.push('/notices')">← 返回公告列表</button>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>

    <article v-else-if="notice" class="notice">
      <h1 class="title">{{ notice.title }}</h1>
      <p class="meta">发布时间：{{ formatTime(notice.effectiveTime || notice.createTime) }}</p>
      <div class="content">{{ notice.content }}</div>
    </article>
  </main>
</template>

<style scoped>
.page {
  max-width: 760px;
  margin: 0 auto;
  padding: var(--space-8) var(--space-6);
}

.back {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  margin-bottom: var(--space-5);
}

.back:hover {
  color: var(--color-primary);
}

.tip {
  padding: var(--space-8);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.notice {
  padding: var(--space-6);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.title {
  font-size: var(--font-size-2xl);
  color: var(--color-text-primary);
}

.meta {
  margin: var(--space-3) 0 var(--space-5);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.content {
  font-size: var(--font-size-base);
  line-height: 1.8;
  color: var(--color-text-secondary);
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
