<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { articleApi } from '../api'

const router = useRouter()

const panel = ref('articles')            // articles | schedule | logs
const loading = ref(false)
const error = ref('')

// ---------- 文章管理 ----------
const articles = ref([])
const page = ref(0)
const size = 10
const totalPages = ref(0)
const totalElements = ref(0)
const filterStatus = ref('')
const filterScope = ref('normal')        // normal | recycle | all
const filterKeyword = ref('')

const statusLabel = (status) => {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下架'
  return '草稿'
}

const fetchArticles = async (resetPage = false) => {
  if (resetPage) page.value = 0
  loading.value = true
  error.value = ''
  try {
    const params = { page: page.value, size }
    if (filterStatus.value) params.status = filterStatus.value
    if (filterScope.value === 'normal') params.deleted = false
    if (filterScope.value === 'recycle') params.deleted = true
    if (filterKeyword.value.trim()) params.keyword = filterKeyword.value.trim()
    const data = await articleApi.adminPage(params)
    articles.value = Array.isArray(data?.content) ? data.content : []
    totalPages.value = data?.totalPages || 0
    totalElements.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取文章列表失败'
    articles.value = []
  } finally {
    loading.value = false
  }
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0 || next >= totalPages.value) return
  page.value = next
  fetchArticles()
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

const handleDelete = async (article) => {
  if (!confirm('移入回收站后读者将无法访问，确定继续吗？')) return
  try {
    await articleApi.delete(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const handleRestore = async (article) => {
  try {
    await articleApi.restore(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '恢复失败')
  }
}

const handlePermanentDelete = async (article) => {
  if (!confirm('彻底删除后无法恢复，确定继续吗？')) return
  try {
    await articleApi.permanentDelete(article.id)
    await fetchArticles()
  } catch (e) {
    alert(e.message || '彻底删除失败')
  }
}

// ---------- 定时发布失败 ----------
const failedList = ref([])

const fetchFailed = async () => {
  loading.value = true
  error.value = ''
  try {
    const data = await articleApi.failedScheduled()
    failedList.value = Array.isArray(data) ? data : []
  } catch (e) {
    error.value = e.message || '获取定时发布失败清单失败'
    failedList.value = []
  } finally {
    loading.value = false
  }
}

const handleRetry = async (item) => {
  try {
    await articleApi.retrySchedule(item.id)
    await fetchFailed()
  } catch (e) {
    alert(e.message || '重试发布失败')
  }
}

const handleRetryAll = async () => {
  if (!confirm('将批量重试所有到期的失败记录，确定继续吗？')) return
  loading.value = true
  try {
    const count = await articleApi.retryAllScheduled()
    alert(`批量重试完成，成功 ${count} 篇`)
    await fetchFailed()
  } catch (e) {
    alert(e.message || '批量重试失败')
  } finally {
    loading.value = false
  }
}

// ---------- 操作日志 ----------
const logs = ref([])
const logPage = ref(0)
const logTotalPages = ref(0)
const logTotalElements = ref(0)
const logArticleId = ref('')

const actionLabel = (action) => {
  const map = {
    CREATE: '创建并发布',
    DRAFT_SAVE: '保存草稿',
    UPDATE: '更新内容',
    PUBLISH: '发布',
    OFFLINE: '下架',
    SCHEDULE: '设置定时',
    CANCEL_SCHEDULE: '取消定时',
    AUTO_PUBLISH: '定时自动发布',
    RETRY_PUBLISH: '人工重试发布',
    DELETE: '移入回收站',
    RESTORE: '恢复为草稿',
    PERMANENT_DELETE: '彻底删除'
  }
  return map[action] || action
}

const fetchLogs = async (resetPage = false) => {
  if (resetPage) logPage.value = 0
  loading.value = true
  error.value = ''
  try {
    const params = { page: logPage.value, size: 20 }
    if (logArticleId.value) params.articleId = logArticleId.value
    const data = await articleApi.logs(params)
    logs.value = Array.isArray(data?.content) ? data.content : []
    logTotalPages.value = data?.totalPages || 0
    logTotalElements.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取操作日志失败'
    logs.value = []
  } finally {
    loading.value = false
  }
}

const changeLogPage = (delta) => {
  const next = logPage.value + delta
  if (next < 0 || next >= logTotalPages.value) return
  logPage.value = next
  fetchLogs()
}

const switchPanel = (key) => {
  if (panel.value === key) return
  panel.value = key
  error.value = ''
  if (key === 'articles') fetchArticles(true)
  if (key === 'schedule') fetchFailed()
  if (key === 'logs') fetchLogs(true)
}

const formatTime = (value) => (value ? String(value).replace('T', ' ').slice(0, 19) : '')

onMounted(() => fetchArticles(true))
</script>

<template>
  <main class="admin-page">
    <div class="page-header">
      <button class="back-btn" @click="router.push('/admin')">← 返回管理面板</button>
      <h1 class="page-title">文章管理</h1>
      <p class="page-desc">全站文章管理、定时发布补偿与操作审计</p>
    </div>

    <div class="panel-tabs">
      <button :class="['tab', { active: panel === 'articles' }]" @click="switchPanel('articles')">文章列表</button>
      <button :class="['tab', { active: panel === 'schedule' }]" @click="switchPanel('schedule')">定时发布失败</button>
      <button :class="['tab', { active: panel === 'logs' }]" @click="switchPanel('logs')">操作日志</button>
    </div>

    <div v-if="error" class="error-banner">{{ error }}</div>

    <!-- 文章列表 -->
    <section v-if="panel === 'articles'" class="panel">
      <div class="filters">
        <select v-model="filterStatus" @change="fetchArticles(true)">
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option>
          <option value="PUBLISHED">已发布</option>
          <option value="OFFLINE">已下架</option>
        </select>
        <select v-model="filterScope" @change="fetchArticles(true)">
          <option value="normal">不含回收站</option>
          <option value="recycle">仅回收站</option>
          <option value="all">全部</option>
        </select>
        <input
          v-model="filterKeyword"
          type="text"
          placeholder="按标题搜索"
          @keyup.enter="fetchArticles(true)"
        />
        <button class="btn-primary" @click="fetchArticles(true)">查询</button>
        <span class="total-hint">共 {{ totalElements }} 篇</span>
      </div>

      <div v-if="loading" class="loading">加载中...</div>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>标题</th>
            <th>作者</th>
            <th>状态</th>
            <th>更新时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in articles" :key="item.id">
            <td>{{ item.id }}</td>
            <td class="title-cell">
              <span :title="item.title">{{ item.title }}</span>
              <span v-if="item.deleted" class="tag recycle">回收站</span>
              <span v-if="item.scheduleLastError" class="tag failed" :title="item.scheduleLastError">定时失败</span>
            </td>
            <td>{{ item.authorName || item.userId }}</td>
            <td>{{ item.deleted ? '已删除' : statusLabel(item.status) }}</td>
            <td>{{ formatTime(item.updateTime) }}</td>
            <td class="actions">
              <template v-if="item.deleted">
                <button class="link" @click="handleRestore(item)">恢复</button>
                <button class="link danger" @click="handlePermanentDelete(item)">彻底删除</button>
              </template>
              <template v-else>
                <button
                  v-if="item.status === 'PUBLISHED'"
                  class="link"
                  @click="router.push(`/article/${item.id}`)"
                >查看</button>
                <button
                  v-if="item.status !== 'PUBLISHED'"
                  class="link"
                  @click="handlePublish(item)"
                >发布</button>
                <button
                  v-else
                  class="link"
                  @click="handleOffline(item)"
                >下架</button>
                <button class="link danger" @click="handleDelete(item)">删除</button>
              </template>
            </td>
          </tr>
          <tr v-if="articles.length === 0">
            <td colspan="6" class="empty">暂无数据</td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <button :disabled="page === 0" @click="changePage(-1)">上一页</button>
        <span>{{ page + 1 }} / {{ totalPages || 1 }}</span>
        <button :disabled="page + 1 >= totalPages" @click="changePage(1)">下一页</button>
      </div>
    </section>

    <!-- 定时发布失败 -->
    <section v-if="panel === 'schedule'" class="panel">
      <div class="filters">
        <button class="btn-primary" @click="fetchFailed">刷新</button>
        <button class="btn-primary danger" @click="handleRetryAll">批量重试</button>
        <span class="total-hint">共 {{ failedList.length }} 篇待补偿</span>
      </div>

      <div v-if="loading" class="loading">加载中...</div>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>标题</th>
            <th>作者</th>
            <th>计划发布时间</th>
            <th>重试次数</th>
            <th>失败原因</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in failedList" :key="item.id">
            <td>{{ item.id }}</td>
            <td class="title-cell"><span :title="item.title">{{ item.title }}</span></td>
            <td>{{ item.authorName || item.userId }}</td>
            <td>{{ formatTime(item.scheduledPublishTime) }}</td>
            <td>{{ item.scheduleRetryCount || 0 }}</td>
            <td class="reason-cell" :title="item.scheduleLastError">{{ item.scheduleLastError }}</td>
            <td class="actions">
              <button class="link" @click="handleRetry(item)">重试发布</button>
              <button class="link" @click="router.push(`/create?id=${item.id}`)">编辑</button>
            </td>
          </tr>
          <tr v-if="failedList.length === 0">
            <td colspan="7" class="empty">暂无失败记录</td>
          </tr>
        </tbody>
      </table>
    </section>

    <!-- 操作日志 -->
    <section v-if="panel === 'logs'" class="panel">
      <div class="filters">
        <input
          v-model="logArticleId"
          type="number"
          placeholder="按文章 ID 过滤"
          @keyup.enter="fetchLogs(true)"
        />
        <button class="btn-primary" @click="fetchLogs(true)">查询</button>
        <span class="total-hint">共 {{ logTotalElements }} 条</span>
      </div>

      <div v-if="loading" class="loading">加载中...</div>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>时间</th>
            <th>文章 ID</th>
            <th>操作人</th>
            <th>操作</th>
            <th>状态变化</th>
            <th>说明</th>
            <th>IP</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in logs" :key="item.id">
            <td>{{ formatTime(item.createTime) }}</td>
            <td>{{ item.articleId }}</td>
            <td>{{ item.operatorId || '系统' }}</td>
            <td>{{ actionLabel(item.action) }}</td>
            <td>{{ item.fromStatus ? statusLabel(item.fromStatus) : '—' }} → {{ item.toStatus ? statusLabel(item.toStatus) : '—' }}</td>
            <td class="reason-cell" :title="item.detail">{{ item.detail }}</td>
            <td>{{ item.ip || '—' }}</td>
          </tr>
          <tr v-if="logs.length === 0">
            <td colspan="7" class="empty">暂无日志</td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <button :disabled="logPage === 0" @click="changeLogPage(-1)">上一页</button>
        <span>{{ logPage + 1 }} / {{ logTotalPages || 1 }}</span>
        <button :disabled="logPage + 1 >= logTotalPages" @click="changeLogPage(1)">下一页</button>
      </div>
    </section>
  </main>
</template>

<style scoped>
.admin-page {
  max-width: var(--max-width);
  margin: 0 auto;
  padding: var(--space-8) var(--space-6);
}

.page-header { text-align: center; margin-bottom: var(--space-6); }
.page-title {
  font-size: var(--font-size-3xl);
  font-family: 'Noto Serif SC', var(--font-serif);
  color: var(--color-text-primary);
  margin-top: var(--space-3);
}
.page-desc { color: var(--color-text-secondary); margin-top: var(--space-2); }

.back-btn {
  background: none;
  border: none;
  color: var(--color-text-secondary);
  cursor: pointer;
  font-size: var(--font-size-sm);
}

.panel-tabs {
  display: flex;
  gap: var(--space-2);
  justify-content: center;
  margin-bottom: var(--space-5);
}

.tab {
  padding: 8px 18px;
  border-radius: 999px;
  border: 1px solid var(--color-border);
  background: var(--color-bg-card);
  color: var(--color-text-secondary);
  cursor: pointer;
  font-size: var(--font-size-sm);
}

.tab.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
}

.panel {
  background: var(--color-bg-card);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  padding: var(--space-5);
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.filters select,
.filters input {
  padding: 8px 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg);
  color: var(--color-text-primary);
  font-size: var(--font-size-sm);
}

.btn-primary {
  padding: 8px 18px;
  border: none;
  border-radius: var(--radius-md);
  background: var(--color-primary);
  color: #fff;
  cursor: pointer;
  font-size: var(--font-size-sm);
}
.btn-primary.danger { background: #e5484d; }

.total-hint { color: var(--color-text-secondary); font-size: var(--font-size-sm); }

.data-table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-sm);
}

.data-table th,
.data-table td {
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

.data-table th {
  color: var(--color-text-secondary);
  font-weight: var(--font-weight-medium);
  white-space: nowrap;
}

.title-cell { max-width: 260px; }
.title-cell span:first-child {
  display: inline-block;
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}

.reason-cell {
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-text-secondary);
}

.tag {
  display: inline-block;
  margin-left: 6px;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 12px;
}
.tag.recycle { background: rgba(120, 120, 120, .15); color: var(--color-text-secondary); }
.tag.failed { background: rgba(229, 72, 77, .12); color: #e5484d; }

.actions { white-space: nowrap; }
.link {
  background: none;
  border: none;
  color: var(--color-primary);
  cursor: pointer;
  font-size: var(--font-size-sm);
  padding: 0 6px;
}
.link.danger { color: #e5484d; }

.empty { text-align: center; color: var(--color-text-secondary); padding: var(--space-6); }
.loading { text-align: center; padding: var(--space-6); color: var(--color-text-secondary); }

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-4);
  margin-top: var(--space-4);
  font-size: var(--font-size-sm);
}

.pager button {
  padding: 6px 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg);
  color: var(--color-text-primary);
  cursor: pointer;
}

.pager button:disabled { opacity: .5; cursor: not-allowed; }

.error-banner {
  margin-bottom: var(--space-4);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: rgba(229, 72, 77, .1);
  color: #e5484d;
  font-size: var(--font-size-sm);
}
</style>
