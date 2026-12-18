<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import { articleApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'

const router = useRouter()
const userStore = useUserStore()

const tabs = [
  { key: 'ALL', label: '全部' },
  { key: 'PUBLISHED', label: '已发布' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'OFFLINE', label: '已下架' },
  { key: 'RECYCLE', label: '回收站' }
]

const activeTab = ref('ALL')
const articles = ref([])
const loading = ref(true)
const error = ref('')

// 请求序号：快速切换 Tab 时丢弃先发后至的过期响应
let fetchSeq = 0

const fetchArticles = async () => {
  const user = userStore.state.user
  if (!user) return
  const seq = ++fetchSeq
  loading.value = true
  error.value = ''
  try {
    const data = activeTab.value === 'RECYCLE'
      ? await articleApi.recycle()
      : await articleApi.mine(activeTab.value === 'ALL' ? '' : activeTab.value)
    if (seq !== fetchSeq) return
    articles.value = Array.isArray(data) ? data : []
  } catch (e) {
    if (seq !== fetchSeq) return
    error.value = e.message || '获取文章列表失败'
    articles.value = []
  } finally {
    if (seq === fetchSeq) loading.value = false
  }
}

const switchTab = (key) => {
  if (activeTab.value === key) return
  activeTab.value = key
}

const statusLabel = (status) => {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下架'
  return '草稿'
}

const handleEdit = (article) => {
  router.push(`/create?id=${article.id}`)
}

const handleView = (article) => {
  if (article.status === 'PUBLISHED') {
    router.push(`/article/${article.id}`)
  }
}

const handleDelete = async (article) => {
  if (!confirm('移入回收站后读者将无法访问，确定继续吗？')) return
  try {
    await articleApi.delete(article.id)
    articles.value = articles.value.filter(a => String(a.id) !== String(article.id))
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const handlePublish = async (article) => {
  try {
    await articleApi.publish(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '发布失败')
  }
}

const handleOffline = async (article) => {
  if (!confirm('确定下架这篇文章吗？下架后读者将无法访问。')) return
  try {
    await articleApi.offline(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '下架失败')
  }
}

const handleRetrySchedule = async (article) => {
  try {
    await articleApi.retrySchedule(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '重试发布失败')
  }
}

const handleRestore = async (article) => {
  try {
    await articleApi.restore(article.id)
    articles.value = articles.value.filter(a => String(a.id) !== String(article.id))
  } catch (e) {
    alert(e.message || '恢复失败')
  }
}

const handlePermanentDelete = async (article) => {
  if (!confirm('彻底删除后无法恢复，确定继续吗？')) return
  try {
    await articleApi.permanentDelete(article.id)
    articles.value = articles.value.filter(a => String(a.id) !== String(article.id))
  } catch (e) {
    alert(e.message || '彻底删除失败')
  }
}

const formatTime = (time) => {
  if (!time) return ''
  try {
    const date = new Date(time)
    if (isNaN(date.getTime())) {
      const match = time.match(/(\d{4})[-/](\d{1,2})[-/](\d{1,2})/)
      if (match) return `${match[1]}年${String(match[2]).padStart(2, '0')}月${String(match[3]).padStart(2, '0')}日`
      return time
    }
    const y = date.getFullYear()
    const M = String(date.getMonth() + 1).padStart(2, '0')
    const d = String(date.getDate()).padStart(2, '0')
    return `${y}年${M}月${d}日`
  } catch (e) {
    return time
  }
}

const formatDateTime = (time) => {
  if (!time) return ''
  return String(time).replace('T', ' ').slice(0, 16)
}

watch(activeTab, fetchArticles)

onMounted(() => {
  if (!userStore.state.isLoggedIn) {
    router.push('/')
    return
  }
  fetchArticles()
})
</script>

<template>
  <div class="page">
    <main class="main">
      <div class="container">
        <div class="page-header">
          <button class="back-btn" @click="router.push('/')">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <line x1="19" y1="12" x2="5" y2="12"></line>
              <polyline points="12 19 5 12 12 5"></polyline>
            </svg>
            返回首页
          </button>
          <h1 class="page-title">个人中心</h1>
        </div>

        <ProfileTabs />

        <div v-if="userStore.state.user" class="profile-card">
          <div class="avatar">
            {{ userStore.state.user.nickname?.charAt(0).toUpperCase() || 'U' }}
          </div>
          <div class="info">
            <h2 class="nickname">{{ userStore.state.user.nickname }}</h2>
            <p class="username">@{{ userStore.state.user.username }}</p>
            <p class="role">
              <span v-if="userStore.isAdmin.value" class="badge-admin">管理员</span>
              <span v-else class="badge-user">普通用户</span>
            </p>
            <p class="join-time">
              加入于 {{ userStore.state.user.createTime ? formatTime(userStore.state.user.createTime) : '--' }}
            </p>
          </div>
          <button class="write-btn" @click="router.push('/create')">写文章</button>
        </div>

        <div class="section">
          <div class="section-header">
            <div class="tabs">
              <button
                v-for="tab in tabs"
                :key="tab.key"
                class="tab"
                :class="{ active: activeTab === tab.key }"
                @click="switchTab(tab.key)"
              >{{ tab.label }}</button>
            </div>
            <span class="count-badge">{{ articles.length }} 篇</span>
          </div>

          <div v-if="loading" class="loading-state">
            <div v-for="i in 3" :key="i" class="skeleton-item">
              <div class="skeleton-line w-60"></div>
              <div class="skeleton-line w-30"></div>
            </div>
          </div>

          <div v-else-if="error" class="empty-state">
            <div class="empty-icon error">
              <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="12" cy="12" r="10"></circle>
                <line x1="12" y1="8" x2="12" y2="12"></line>
                <line x1="12" y1="16" x2="12.01" y2="16"></line>
              </svg>
            </div>
            <p class="empty-text">{{ error }}</p>
            <button class="retry-btn" @click="fetchArticles">重新加载</button>
          </div>

          <div v-else-if="articles.length === 0" class="empty-state">
            <div class="empty-icon">
              <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
                <polyline points="14 2 14 8 20 8"></polyline>
              </svg>
            </div>
            <template v-if="activeTab === 'RECYCLE'">
              <p class="empty-text">回收站是空的</p>
              <p class="empty-desc">删除的文章会先放到这里，可随时恢复</p>
            </template>
            <template v-else>
              <p class="empty-text">这里还没有文章</p>
              <p class="empty-desc">去写你的第一篇文章吧</p>
              <button class="retry-btn" @click="router.push('/create')">写文章</button>
            </template>
          </div>

          <div v-else class="article-list">
            <div
              v-for="article in articles"
              :key="article.id"
              class="article-item"
            >
              <div class="article-main" @click="handleView(article)">
                <h4 class="article-title" :class="{ muted: article.status !== 'PUBLISHED' }">
                  {{ article.title }}
                </h4>
                <span class="status-tag" :class="(article.status || 'DRAFT').toLowerCase()">
                  {{ activeTab === 'RECYCLE' ? '回收站' : statusLabel(article.status) }}
                </span>
                <span v-if="article.scheduledPublishTime" class="article-date schedule">
                  定时 {{ formatDateTime(article.scheduledPublishTime) }}
                </span>
                <span
                  v-if="article.scheduleLastError"
                  class="article-date failed"
                  :title="article.scheduleLastError"
                >定时发布失败{{ article.scheduleRetryCount ? `（${article.scheduleRetryCount} 次）` : '' }}</span>
                <span v-else class="article-date">{{ formatTime(article.updateTime || article.createTime) }}</span>
              </div>
              <div class="article-actions">
                <template v-if="activeTab === 'RECYCLE'">
                  <button class="action-btn edit" @click.stop="handleRestore(article)">恢复</button>
                  <button class="action-btn delete" @click.stop="handlePermanentDelete(article)">彻底删除</button>
                </template>
                <template v-else>
                  <button class="action-btn edit" @click.stop="handleEdit(article)">
                    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <path d="M12 20h9"></path>
                      <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"></path>
                    </svg>
                    编辑
                  </button>
                  <button
                    v-if="article.status === 'DRAFT' && article.scheduleLastError"
                    class="action-btn retry"
                    @click.stop="handleRetrySchedule(article)"
                  >重试发布</button>
                  <button
                    v-if="article.status !== 'PUBLISHED'"
                    class="action-btn publish"
                    @click.stop="handlePublish(article)"
                  >发布</button>
                  <button
                    v-else
                    class="action-btn offline"
                    @click.stop="handleOffline(article)"
                  >下架</button>
                  <button class="action-btn delete" @click.stop="handleDelete(article)">
                    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <polyline points="3 6 5 6 21 6"></polyline>
                      <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path>
                    </svg>
                    删除
                  </button>
                </template>
              </div>
            </div>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
.page { min-height: 100vh; display: flex; flex-direction: column; }
.main { flex: 1; padding: 40px 0 64px; }

.container {
  max-width: var(--max-width);
  margin: 0 auto;
  padding: 0 var(--space-6);
  animation: fadeInUp 0.4s ease-out;
}

.page-header {
  display: flex;
  align-items: center;
  gap: var(--space-5);
  margin-bottom: var(--space-8);
}

.back-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-secondary);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
}

.back-btn:hover {
  color: var(--color-primary);
  background: var(--color-primary-light);
}

.page-title {
  font-size: var(--font-size-3xl);
  font-weight: 700;
  color: var(--color-text-primary);
  font-family: var(--font-serif);
  letter-spacing: -0.5px;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: var(--space-6);
  padding: var(--space-8);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  margin-bottom: var(--space-8);
}

.avatar {
  width: 72px;
  height: 72px;
  border-radius: var(--radius-full);
  background: linear-gradient(135deg, var(--color-primary), #5a9e7a);
  color: #ffffff;
  font-size: var(--font-size-2xl);
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.info { flex: 1; }

.nickname {
  font-size: var(--font-size-xl);
  font-weight: 700;
  color: var(--color-text-primary);
  font-family: var(--font-serif);
}

.username {
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  margin-top: var(--space-1);
}

.role { margin-top: var(--space-2); }

.badge-admin {
  display: inline-block;
  padding: 2px 10px;
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-semibold);
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.15);
  border-radius: var(--radius-sm);
}

.badge-user {
  display: inline-block;
  padding: 2px 10px;
  font-size: var(--font-size-xs);
  color: var(--color-text-secondary);
  background: var(--color-bg-hover, #2a2b30);
  border-radius: var(--radius-sm);
}

.join-time {
  margin-top: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.write-btn {
  padding: 10px 22px;
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  color: #ffffff;
  background: var(--color-primary);
  border-radius: var(--radius-md);
  transition: background var(--transition-fast);
  flex-shrink: 0;
}

.write-btn:hover { background: var(--color-primary-hover); }

.section {
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-5);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--color-border-light);
  gap: var(--space-4);
  flex-wrap: wrap;
}

.tabs { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }

.tab {
  padding: 6px 14px;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  border-radius: var(--radius-full);
  transition: all var(--transition-fast);
}

.tab:hover { background: var(--color-bg-hover, #2a2b30); }

.tab.active {
  color: var(--color-primary);
  background: var(--color-primary-light);
  font-weight: var(--font-weight-semibold);
}

.count-badge {
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-muted);
  background: var(--color-bg-hover, #2a2b30);
  padding: 4px 10px;
  border-radius: var(--radius-full);
}

.loading-state { display: flex; flex-direction: column; gap: 12px; }

.skeleton-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  background: var(--color-bg-card);
}

.skeleton-line {
  height: 14px;
  background: linear-gradient(90deg, #2a2b30 25%, #34353b 50%, #2a2b30 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
  border-radius: 4px;
}

.w-30 { width: 30%; }
.w-60 { width: 60%; }

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 0;
}

.empty-icon {
  width: 80px;
  height: 80px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 20px;
  color: var(--color-text-muted);
  background: #2a2b30;
  border-radius: 50%;
}

.empty-icon.error {
  color: var(--color-error);
  background: var(--color-error-light);
}

.empty-text {
  font-size: var(--font-size-lg);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-secondary);
  margin-bottom: 8px;
}

.empty-desc {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  margin-bottom: 20px;
}

.retry-btn {
  padding: 10px 24px;
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  color: #ffffff;
  background: var(--color-primary);
  border-radius: var(--radius-md);
  transition: background var(--transition-fast);
}

.retry-btn:hover { background: var(--color-primary-hover); }

.article-list { display: flex; flex-direction: column; gap: 8px; }

.article-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
  gap: var(--space-4);
}

.article-item:hover {
  border-color: var(--color-border);
  background: #1e1f22;
}

.article-main {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
  flex: 1;
  cursor: pointer;
}

.article-title {
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.article-title.muted { color: var(--color-text-secondary); }

.article-main:hover .article-title { color: var(--color-primary); }

.status-tag {
  flex-shrink: 0;
  padding: 2px 8px;
  font-size: 11px;
  border-radius: var(--radius-full);
  background: var(--color-bg-hover, #2a2b30);
  color: var(--color-text-muted);
}

.status-tag.published { color: var(--color-primary); background: var(--color-primary-light); }
.status-tag.offline { color: var(--color-error); background: var(--color-error-light); }

.article-date {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
  white-space: nowrap;
  flex-shrink: 0;
  margin-left: auto;
}

.article-date.schedule { color: var(--color-primary); }
.article-date.failed { color: #e5484d; }
.action-btn.retry { color: #e5484d; }

.article-actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-shrink: 0;
}

.action-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 12px;
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-medium);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
}

.action-btn.edit {
  color: var(--color-primary);
  background: var(--color-primary-light);
}

.action-btn.edit:hover { background: var(--color-primary-lighter); }

.action-btn.publish {
  color: #ffffff;
  background: var(--color-primary);
}

.action-btn.publish:hover { background: var(--color-primary-hover); }

.action-btn.offline {
  color: var(--color-text-secondary);
  background: var(--color-bg-hover, #2a2b30);
}

.action-btn.offline:hover { color: var(--color-text-primary); }

.action-btn.delete {
  color: var(--color-error);
  background: var(--color-error-light);
}

.action-btn.delete:hover { background: #fee2e2; }

@keyframes fadeInUp { from { opacity: 0; transform: translateY(16px); } to { opacity: 1; transform: translateY(0); } }
@keyframes shimmer { 0% { background-position: -200% 0; } 100% { background-position: 200% 0; } }
</style>
