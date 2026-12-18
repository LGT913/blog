<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { commentApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'
import { formatTime } from '../utils/format'

const router = useRouter()

const comments = ref([])
const page = ref(0)
const size = 10
const total = ref(0)
const loading = ref(false)
const error = ref('')

const statusLabel = (status) => {
  if (status === 'PENDING') return '待审核'
  if (status === 'REJECTED') return '未通过'
  if (status === 'DELETED') return '已删除'
  return '已通过'
}

const fetchComments = async () => {
  loading.value = true
  error.value = ''
  try {
    const data = await commentApi.mine(page.value, size)
    comments.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取评论失败'
    comments.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0 || (total.value && next * size >= total.value)) return
  page.value = next
  fetchComments()
}

const removeComment = async (item) => {
  if (!confirm('确定删除这条评论吗？')) return
  try {
    await commentApi.delete(item.id)
    await fetchComments()
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const goArticle = (item) => {
  if (item.articleId) router.push(`/article/${item.articleId}`)
}

onMounted(() => fetchComments())
</script>

<template>
  <main class="page">
    <ProfileTabs />

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="comments.length === 0" class="tip">还没有发表过评论</p>

    <ul v-else class="comment-list">
      <li v-for="item in comments" :key="item.id" class="comment-item">
        <div class="comment-head">
          <button class="article-link" @click="goArticle(item)">{{ item.articleTitle }}</button>
          <span class="status" :class="item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
        </div>
        <p class="content">{{ item.content }}</p>
        <p v-if="item.reviewReason" class="reason">审核说明：{{ item.reviewReason }}</p>
        <div class="comment-foot">
          <span class="time">{{ formatTime(item.createTime) }}</span>
          <button v-if="item.status !== 'DELETED'" class="delete-btn" @click="removeComment(item)">删除</button>
        </div>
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

.comment-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.comment-item {
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.comment-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-3);
}

.article-link {
  font-size: var(--font-size-sm);
  color: var(--color-primary);
  text-align: left;
}

.status {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  background: rgba(126, 200, 160, 0.12);
  color: var(--color-primary);
}

.status.pending {
  color: #d6a459;
  background: rgba(214, 164, 89, 0.12);
}

.status.rejected,
.status.deleted {
  color: var(--color-error);
  background: var(--color-error-light);
}

.content {
  margin: var(--space-3) 0;
  color: var(--color-text-primary);
  word-break: break-word;
}

.reason {
  font-size: var(--font-size-sm);
  color: var(--color-error);
}

.comment-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: var(--space-2);
}

.time {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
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
