<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { notificationApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'
import { formatTime } from '../utils/format'

const router = useRouter()

const typeTabs = [
  { key: '', label: '全部' },
  { key: 'COMMENT', label: '评论' },
  { key: 'REPLY', label: '回复' },
  { key: 'LIKE', label: '点赞' },
  { key: 'SYSTEM', label: '系统' }
]

const activeType = ref('')
const unreadOnly = ref(false)
const notifications = ref([])
const page = ref(0)
const size = 10
const total = ref(0)
const loading = ref(false)
const error = ref('')

const fetchList = async (resetPage = false) => {
  if (resetPage) page.value = 0
  loading.value = true
  error.value = ''
  try {
    const data = await notificationApi.list({
      type: activeType.value || undefined,
      status: unreadOnly.value ? 'UNREAD' : undefined,
      page: page.value,
      size
    })
    notifications.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    error.value = e.message || '获取通知失败'
    notifications.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const switchType = (key) => {
  if (activeType.value === key) return
  activeType.value = key
  fetchList(true)
}

const toggleUnread = () => {
  unreadOnly.value = !unreadOnly.value
  fetchList(true)
}

const changePage = (delta) => {
  const next = page.value + delta
  if (next < 0) return
  if (total.value && next * size >= total.value) return
  page.value = next
  fetchList()
}

const openNotification = async (item) => {
  try {
    if (item.status === 'UNREAD') {
      await notificationApi.read(item.id)
      item.status = 'READ'
    }
  } catch (e) {
    // 已读失败不阻断跳转
  }
  if (item.targetType === 'ARTICLE' && item.targetId) {
    router.push(`/article/${item.targetId}`)
  } else if (item.targetType === 'ANNOUNCEMENT' && item.targetId) {
    router.push(`/notice/${item.targetId}`)
  }
}

const readAll = async () => {
  try {
    await notificationApi.readAll()
    await fetchList()
  } catch (e) {
    alert(e.message || '操作失败')
  }
}

const removeItem = async (item) => {
  if (!confirm('确定删除这条通知吗？')) return
  try {
    await notificationApi.remove(item.id)
    notifications.value = notifications.value.filter(n => n.id !== item.id)
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

onMounted(() => fetchList())
</script>

<template>
  <main class="page">
    <ProfileTabs />

    <div class="toolbar">
      <div class="type-tabs">
        <button
          v-for="tab in typeTabs"
          :key="tab.key"
          class="type-tab"
          :class="{ active: activeType === tab.key }"
          @click="switchType(tab.key)"
        >
          {{ tab.label }}
        </button>
      </div>
      <div class="toolbar-actions">
        <button class="btn btn-ghost" :class="{ on: unreadOnly }" @click="toggleUnread">
          {{ unreadOnly ? '查看全部' : '仅看未读' }}
        </button>
        <button class="btn btn-ghost" @click="readAll">全部已读</button>
      </div>
    </div>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="notifications.length === 0" class="tip">暂无通知</p>

    <ul v-else class="notice-list">
      <li
        v-for="item in notifications"
        :key="item.id"
        class="notice-item"
        :class="{ unread: item.status === 'UNREAD' }"
        @click="openNotification(item)"
      >
        <div class="notice-main">
          <div class="notice-title-row">
            <span class="type-badge">{{ typeTabs.find(t => t.key === item.type)?.label || item.type }}</span>
            <span class="notice-title">{{ item.title }}</span>
          </div>
          <p class="notice-content">{{ item.content }}</p>
          <span class="notice-time">{{ formatTime(item.createTime) }}</span>
        </div>
        <button class="delete-btn" @click.stop="removeItem(item)">删除</button>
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
  gap: var(--space-4);
  margin-bottom: var(--space-4);
  flex-wrap: wrap;
}

.type-tabs {
  display: flex;
  gap: var(--space-2);
}

.type-tab {
  padding: 6px 14px;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-full);
}

.type-tab.active {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.toolbar-actions {
  display: flex;
  gap: var(--space-2);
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

.btn.on {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.tip {
  padding: var(--space-8);
  text-align: center;
  color: var(--color-text-muted);
}

.tip.error {
  color: var(--color-error);
}

.notice-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.notice-item {
  display: flex;
  justify-content: space-between;
  gap: var(--space-4);
  padding: var(--space-4);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  cursor: pointer;
  transition: all var(--transition-fast);
}

.notice-item:hover {
  border-color: var(--color-primary);
}

.notice-item.unread {
  border-left: 3px solid var(--color-primary);
}

.notice-title-row {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.type-badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.12);
}

.notice-title {
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.notice-content {
  margin: var(--space-2) 0;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  word-break: break-word;
}

.notice-time {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.delete-btn {
  align-self: flex-start;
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
</style>
