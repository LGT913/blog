<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const tabs = [
  { path: '/profile', label: '我的文章' },
  { path: '/profile/comments', label: '我的评论' },
  { path: '/profile/review', label: '待审评论' },
  { path: '/profile/favorites', label: '我的收藏' },
  { path: '/profile/history', label: '浏览历史' },
  { path: '/profile/notifications', label: '消息通知' },
  { path: '/profile/settings', label: '个人资料' }
]

const activePath = computed(() => route.path)
</script>

<template>
  <nav class="profile-tabs">
    <button
      v-for="tab in tabs"
      :key="tab.path"
      class="tab-item"
      :class="{ active: activePath === tab.path }"
      @click="router.push(tab.path)"
    >
      {{ tab.label }}
    </button>
  </nav>
</template>

<style scoped>
.profile-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding: var(--space-2);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  margin-bottom: var(--space-6);
}

.tab-item {
  padding: 8px 16px;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
}

.tab-item:hover {
  color: var(--color-text-primary);
  background: var(--color-bg-hover);
}

.tab-item.active {
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.1);
  font-weight: var(--font-weight-semibold);
}
</style>
