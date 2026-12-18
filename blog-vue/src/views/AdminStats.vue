<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardApi } from '../api'

const router = useRouter()

const stats = ref(null)
const loading = ref(false)
const error = ref('')

const cards = computed(() => {
  if (!stats.value) return []
  return [
    { label: '文章总数', value: stats.value.articleTotal, sub: `已发布 ${stats.value.articlePublished} / 草稿 ${stats.value.articleDraft}` },
    { label: '用户总数', value: stats.value.userTotal, sub: `今日新增 ${stats.value.userNewToday}` },
    { label: '评论总数', value: stats.value.commentTotal, sub: `待审核 ${stats.value.commentPending}` },
    { label: '待处理举报', value: stats.value.reportPending, sub: '需管理员跟进' },
    { label: '总浏览量', value: stats.value.totalViews, sub: `总点赞 ${stats.value.totalLikes}` },
    { label: '收藏总数', value: stats.value.favoriteTotal, sub: `已发布公告 ${stats.value.announcementPublished}` }
  ]
})

const trendMax = computed(() => {
  if (!stats.value?.articleTrend) return 1
  const values = [...Object.values(stats.value.articleTrend), ...Object.values(stats.value.commentTrend || {})]
  return Math.max(1, ...values)
})

const articleTrend = computed(() => toRows(stats.value?.articleTrend))
const commentTrend = computed(() => toRows(stats.value?.commentTrend))

const toRows = (trend) => {
  if (!trend) return []
  return Object.entries(trend).map(([day, count]) => ({ day, count }))
}

const barWidth = (count) => `${Math.max(4, Math.round((count / trendMax.value) * 100))}%`

const loadStats = async () => {
  loading.value = true
  error.value = ''
  try {
    stats.value = await dashboardApi.stats()
  } catch (e) {
    error.value = e.message || '获取统计数据失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => loadStats())
</script>

<template>
  <main class="page">
    <div class="page-header">
      <h1 class="page-title">数据看板</h1>
      <p class="page-desc">核心指标、近 7 天趋势、热门文章与待处理事项</p>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>

    <template v-else-if="stats">
      <section class="cards">
        <div v-for="card in cards" :key="card.label" class="stat-card">
          <span class="stat-label">{{ card.label }}</span>
          <strong class="stat-value">{{ card.value }}</strong>
          <span class="stat-sub">{{ card.sub }}</span>
        </div>
      </section>

      <section class="panel">
        <h2 class="panel-title">近 7 天新增文章 / 评论</h2>
        <div class="trends">
          <div class="trend">
            <h3 class="trend-title">文章</h3>
            <div v-for="row in articleTrend" :key="'a' + row.day" class="trend-row">
              <span class="trend-day">{{ row.day.slice(5) }}</span>
              <div class="trend-bar-wrap">
                <div class="trend-bar" :style="{ width: barWidth(row.count) }"></div>
              </div>
              <span class="trend-count">{{ row.count }}</span>
            </div>
          </div>
          <div class="trend">
            <h3 class="trend-title">评论</h3>
            <div v-for="row in commentTrend" :key="'c' + row.day" class="trend-row">
              <span class="trend-day">{{ row.day.slice(5) }}</span>
              <div class="trend-bar-wrap">
                <div class="trend-bar comment" :style="{ width: barWidth(row.count) }"></div>
              </div>
              <span class="trend-count">{{ row.count }}</span>
            </div>
          </div>
        </div>
      </section>

      <section class="panel">
        <h2 class="panel-title">待处理事项</h2>
        <ul class="pending">
          <li v-for="item in stats.pendingItems" :key="item.label" class="pending-item">
            <span>{{ item.label }}</span>
            <span class="pending-count">{{ item.count }}</span>
            <button class="link" @click="router.push(item.path)">去处理</button>
          </li>
        </ul>
      </section>

      <section class="panel">
        <h2 class="panel-title">热门文章 TOP10</h2>
        <p v-if="!stats.topArticles?.length" class="tip">暂无数据</p>
        <ol v-else class="top-list">
          <li v-for="article in stats.topArticles" :key="article.id" class="top-item">
            <button class="link title" @click="router.push(`/article/${article.id}`)">{{ article.title }}</button>
            <span class="top-meta">浏览 {{ article.viewCount }} · 点赞 {{ article.likeCount }}</span>
          </li>
        </ol>
      </section>

      <section class="panel">
        <h2 class="panel-title">分类文章分布</h2>
        <p v-if="!Object.keys(stats.categoryDistribution || {}).length" class="tip">暂无数据</p>
        <ul v-else class="category-list">
          <li v-for="(count, categoryId) in stats.categoryDistribution" :key="categoryId" class="category-item">
            <span>{{ categoryId || '未分类' }}</span>
            <span class="pending-count">{{ count }}</span>
          </li>
        </ul>
        <p class="panel-hint">分类 ID 对应站点分类，可在分类管理中查询名称。</p>
      </section>
    </template>
  </main>
</template>

<style scoped>
.page {
  max-width: 1040px;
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
  padding: var(--space-6);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: var(--space-3);
  margin-bottom: var(--space-6);
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
}

.stat-label {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.stat-value {
  font-size: 28px;
  color: var(--color-text-primary);
}

.stat-sub {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.panel {
  padding: var(--space-5);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  margin-bottom: var(--space-5);
}

.panel-title {
  font-size: var(--font-size-lg);
  color: var(--color-text-primary);
  margin-bottom: var(--space-4);
}

.panel-hint {
  margin-top: var(--space-3);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.trends {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: var(--space-5);
}

.trend-title {
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  margin-bottom: var(--space-3);
}

.trend-row {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-2);
}

.trend-day {
  width: 44px;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.trend-bar-wrap {
  flex: 1;
  height: 8px;
  background: var(--color-bg-hover);
  border-radius: var(--radius-full);
  overflow: hidden;
}

.trend-bar {
  height: 100%;
  background: var(--color-primary);
  border-radius: var(--radius-full);
}

.trend-bar.comment {
  background: #7aa2f7;
}

.trend-count {
  width: 26px;
  text-align: right;
  font-size: var(--font-size-xs);
  color: var(--color-text-secondary);
}

.pending,
.category-list,
.top-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.pending-item,
.category-item {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
}

.pending-count {
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.link {
  font-size: var(--font-size-sm);
  color: var(--color-primary);
  text-align: left;
}

.top-item {
  display: flex;
  justify-content: space-between;
  gap: var(--space-3);
  font-size: var(--font-size-sm);
}

.top-meta {
  color: var(--color-text-muted);
  white-space: nowrap;
}
</style>
