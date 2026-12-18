<script setup>
import { ref, onMounted, onBeforeUnmount, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { articleApi, categoryApi } from '../api'

const route = useRoute()
const router = useRouter()

const articleId = ref(route.query.id ? Number(route.query.id) : null)
const status = ref('DRAFT')
const title = ref('')
const content = ref('')
const categoryId = ref('')
const categories = ref([])
const scheduleInput = ref('')          // 输入框里用户选择的定时时间，保存草稿不会改动它
const savedScheduleTime = ref('')      // 后端已确认的定时时间，仅用于展示和取消
const publishTime = ref('')
const loading = ref(false)
const initialLoading = ref(true)
const error = ref('')
const saveState = ref('')          // '' | 'saving' | 'saved' | 'error'
const lastSavedAt = ref('')

let autosaveTimer = null
let lastSavedSnapshot = ''
let disposed = false        // 页面已卸载，保存回调不再触发路由跳转
// 保存请求串行队列：自动保存与发布/定时发布共用，避免并发写出两篇文章
let saveChain = Promise.resolve()

const isNew = computed(() => !articleId.value)
const isPublished = computed(() => status.value === 'PUBLISHED')
const wordCount = computed(() => content.value.length)

const statusLabel = computed(() => {
  if (status.value === 'PUBLISHED') return '已发布'
  if (status.value === 'OFFLINE') return '已下架'
  return '草稿'
})

const snapshot = () => JSON.stringify({
  title: title.value,
  content: content.value,
  categoryId: categoryId.value
})

const loadCategories = async () => {
  try {
    categories.value = await categoryApi.list()
  } catch (e) {
    console.error('获取分类失败:', e)
  }
}

const loadArticle = async () => {
  initialLoading.value = true
  try {
    // 管理接口可回显草稿/下架文章，公开详情接口只返回已发布文章
    const article = await articleApi.getManageable(articleId.value)
    title.value = article.title || ''
    content.value = article.content || ''
    categoryId.value = String(article.categoryId || '')
    status.value = article.status || 'DRAFT'
    const scheduleText = article.scheduledPublishTime
      ? String(article.scheduledPublishTime).slice(0, 16)
      : ''
    savedScheduleTime.value = scheduleText
    scheduleInput.value = scheduleText
    publishTime.value = article.publishTime || ''
    lastSavedSnapshot = snapshot()
  } catch (e) {
    error.value = e.message || '获取文章失败'
  } finally {
    initialLoading.value = false
  }
}

/**
 * 单次草稿落库：id 存在走更新，否则新建。
 * @param {boolean} silent 自动保存时不弹错误提示
 * @returns {Promise<Object|null>} 成功返回保存结果，失败或内容为空返回 null
 */
const runSave = async (silent) => {
  if (!title.value.trim() && !content.value.trim()) return null
  saveState.value = 'saving'
  const currentSnapshot = snapshot()
  try {
    const payload = {
      title: title.value.trim() || '无标题草稿',
      content: content.value,
      categoryId: categoryId.value
    }
    const saved = articleId.value
      ? await articleApi.updateDraft(articleId.value, payload)
      : await articleApi.saveNewDraft(payload)

    articleId.value = saved.id
    status.value = saved.status || status.value
    // 只同步“已保存的定时时间”，不能覆盖输入框里用户刚选、尚未提交的时间
    savedScheduleTime.value = saved.scheduledPublishTime
      ? String(saved.scheduledPublishTime).slice(0, 16)
      : ''
    lastSavedSnapshot = currentSnapshot
    saveState.value = 'saved'
    lastSavedAt.value = new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
    // 新草稿首次落库后把 id 写回地址栏，刷新页面仍能继续编辑同一篇草稿
    if (!disposed && String(route.query.id || '') !== String(saved.id)) {
      router.replace({ path: '/create', query: { id: saved.id } })
    }
    return saved
  } catch (e) {
    saveState.value = 'error'
    if (!silent) error.value = e.message || '保存草稿失败'
    return null
  }
}

/**
 * 串行保存：所有保存请求排入同一队列依次执行，
 * 发布、定时发布在保存前调用它即可保证拿到当前内容对应的文章 id。
 */
const persistDraft = (silent) => {
  const task = saveChain.then(() => runSave(silent), () => runSave(silent))
  saveChain = task.then(() => undefined, () => undefined)
  return task
}

/** 自动保存：仅在草稿/下架状态下启用，已发布文章必须显式保存 */
const scheduleAutosave = () => {
  if (isPublished.value) return
  if (loading.value) return
  if (!title.value.trim() && !content.value.trim()) return
  clearTimeout(autosaveTimer)
  autosaveTimer = setTimeout(async () => {
    if (disposed || loading.value) return
    if (snapshot() === lastSavedSnapshot) return
    await persistDraft(true)
  }, 3000)
}

watch([title, content, categoryId], () => {
  if (initialLoading.value) return
  scheduleAutosave()
})

const handleSaveDraft = async () => {
  error.value = ''
  await persistDraft(false)
}

const handlePublish = async () => {
  error.value = ''
  if (!title.value.trim()) {
    error.value = '请输入文章标题'
    return
  }
  if (!content.value.trim()) {
    error.value = '请输入文章内容'
    return
  }
  if (!categoryId.value) {
    error.value = '请选择文章分类'
    return
  }

  loading.value = true
  clearTimeout(autosaveTimer)
  try {
    // 已发布文章：直接更新内容
    if (isPublished.value && articleId.value) {
      await articleApi.update(articleId.value, {
        title: title.value.trim(),
        content: content.value,
        categoryId: categoryId.value
      })
      router.push(`/article/${articleId.value}`)
      return
    }

    // 新文章/草稿/已下架：统一先保存再发布。
    // 走同一保存队列，既保证发布的是最新内容，也避免重复创建文章。
    const saved = await persistDraft(false)
    if (!saved) {
      error.value = '保存内容失败，请重试'
      return
    }
    await articleApi.publish(saved.id)
    router.push(`/article/${saved.id}`)
  } catch (e) {
    error.value = e.message || '发布失败'
  } finally {
    loading.value = false
  }
}

const handleOffline = async () => {
  if (!confirm('确定下架这篇文章吗？下架后读者将无法访问。')) return
  loading.value = true
  error.value = ''
  clearTimeout(autosaveTimer)
  try {
    const saved = await persistDraft(false)
    if (!saved) {
      error.value = '保存内容失败，请重试'
      return
    }
    await articleApi.offline(saved.id)
    router.push('/profile')
  } catch (e) {
    error.value = e.message || '下架失败'
  } finally {
    loading.value = false
  }
}

const handleSchedule = async () => {
  error.value = ''
  if (!scheduleInput.value) {
    error.value = '请选择定时发布时间'
    return
  }
  if (status.value !== 'DRAFT') {
    error.value = '只有草稿可以设置定时发布'
    return
  }
  // 先固定用户所选时间，后续保存/预约都不能改写它
  const time = scheduleInput.value.length === 16
    ? `${scheduleInput.value}:00`
    : scheduleInput.value
  loading.value = true
  clearTimeout(autosaveTimer)
  try {
    const saved = await persistDraft(false)
    if (!saved) {
      error.value = '保存内容失败，请重试'
      return
    }
    const updated = await articleApi.schedule(saved.id, time)
    savedScheduleTime.value = updated.scheduledPublishTime
      ? String(updated.scheduledPublishTime).slice(0, 16)
      : ''
    if (savedScheduleTime.value) scheduleInput.value = savedScheduleTime.value
  } catch (e) {
    error.value = e.message || '设置定时发布失败'
  } finally {
    loading.value = false
  }
}

const handleCancelSchedule = async () => {
  if (!articleId.value) return
  loading.value = true
  error.value = ''
  try {
    await articleApi.cancelSchedule(articleId.value)
    savedScheduleTime.value = ''
    scheduleInput.value = ''
  } catch (e) {
    error.value = e.message || '取消定时发布失败'
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await loadCategories()
  if (articleId.value) {
    await loadArticle()
  } else {
    initialLoading.value = false
    if (categories.value.length > 0) {
      categoryId.value = String(categories.value[0].id)
    }
    lastSavedSnapshot = snapshot()
  }
})

onBeforeUnmount(() => {
  disposed = true
  clearTimeout(autosaveTimer)
})
</script>

<template>
  <div class="page">
    <main class="main">
      <div class="editor-container">
        <div class="page-header">
          <div class="header-left">
            <button class="back-btn" @click="router.push('/')">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <line x1="19" y1="12" x2="5" y2="12"></line>
                <polyline points="12 19 5 12 12 5"></polyline>
              </svg>
              返回
            </button>
            <div class="page-title-group">
              <h1 class="page-title">{{ isNew ? '写新文章' : '编辑文章' }}</h1>
              <p class="page-desc">
                <span class="status-badge" :class="status.toLowerCase()">{{ statusLabel }}</span>
                <span v-if="savedScheduleTime" class="schedule-hint">
                  定时发布于 {{ savedScheduleTime.replace('T', ' ') }}
                </span>
                <span v-else-if="publishTime" class="schedule-hint">
                  发布于 {{ String(publishTime).replace('T', ' ').slice(0, 16) }}
                </span>
              </p>
            </div>
          </div>
          <div class="word-count">
            <span class="count-number">{{ wordCount }}</span>
            <span class="count-label">字</span>
          </div>
        </div>

        <!-- Loading -->
        <div v-if="initialLoading" class="loading-state">
          <div class="spinner"></div>
          <p>正在加载...</p>
        </div>

        <template v-else>
          <!-- Error -->
          <div v-if="error" class="error-banner">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <circle cx="12" cy="12" r="10"></circle>
              <line x1="12" y1="8" x2="12" y2="12"></line>
              <line x1="12" y1="16" x2="12.01" y2="16"></line>
            </svg>
            <span>{{ error }}</span>
          </div>

          <form class="editor-form" @submit.prevent="handlePublish">
            <div class="form-section">
              <label class="form-label">
                文章标题
                <span class="required">*</span>
              </label>
              <input
                v-model="title"
                type="text"
                class="title-input"
                placeholder="请输入文章标题..."
                maxlength="100"
              />
              <div class="input-hint">{{ title.length }}/100</div>
            </div>

            <div class="form-section">
              <label class="form-label">文章分类</label>
              <div class="category-select-wrapper">
                <svg class="select-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"></path>
                </svg>
                <select v-model="categoryId" class="category-select">
                  <option value="">暂不分类（草稿可留空）</option>
                  <option v-for="cat in categories" :key="cat.id" :value="String(cat.id)">
                    {{ cat.name }}
                  </option>
                </select>
                <svg class="select-arrow" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <polyline points="6 9 12 15 18 9"></polyline>
                </svg>
              </div>
            </div>

            <div class="form-section content-section">
              <label class="form-label">
                文章内容
                <span class="required">*</span>
              </label>
              <textarea
                v-model="content"
                class="content-input"
                placeholder="在这里写下你的文章内容..."
                rows="16"
              ></textarea>
            </div>

            <!-- 定时发布（仅草稿可用，与后端状态机保持一致） -->
            <div v-if="status === 'DRAFT'" class="schedule-section">
              <label class="form-label">定时发布</label>
              <div class="schedule-row">
                <input
                  v-model="scheduleInput"
                  type="datetime-local"
                  class="schedule-input"
                />
                <button
                  type="button"
                  class="btn btn-outline"
                  :disabled="loading"
                  @click="handleSchedule"
                >定时发布</button>
                <button
                  v-if="savedScheduleTime"
                  type="button"
                  class="btn btn-ghost"
                  :disabled="loading"
                  @click="handleCancelSchedule"
                >取消定时</button>
                <span class="schedule-tip">到达时间后由后台自动发布，保存草稿不会取消已设置的定时</span>
              </div>
            </div>

            <div class="form-actions">
              <span class="save-state" :class="saveState">
                <template v-if="saveState === 'saving'">保存中...</template>
                <template v-else-if="saveState === 'saved'">已保存 {{ lastSavedAt }}</template>
                <template v-else-if="saveState === 'error'">自动保存失败</template>
                <template v-else>草稿每 3 秒自动保存</template>
              </span>
              <button
                type="button"
                class="btn btn-ghost"
                :disabled="loading"
                @click="router.push('/profile')"
              >返回个人中心</button>
              <button
                v-if="!isPublished"
                type="button"
                class="btn btn-outline"
                :disabled="loading"
                @click="handleSaveDraft"
              >保存草稿</button>
              <button
                v-if="isPublished"
                type="button"
                class="btn btn-outline danger"
                :disabled="loading"
                @click="handleOffline"
              >下架</button>
              <button
                type="submit"
                class="btn btn-primary"
                :disabled="loading"
              >
                <span v-if="loading" class="spinner-sm"></span>
                <span>{{ loading ? '处理中...' : (isPublished ? '保存修改' : '发布文章') }}</span>
              </button>
            </div>
          </form>
        </template>
      </div>
    </main>
  </div>
</template>

<style scoped>
.page { min-height: 100vh; display: flex; flex-direction: column; }
.main { flex: 1; padding: var(--space-10) 0 var(--space-16); }
.editor-container { max-width: 800px; margin: 0 auto; padding: 0 var(--space-6); animation: fadeInUp 0.4s ease-out; }

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-6);
  margin-bottom: var(--space-8);
  padding-bottom: var(--space-6);
  border-bottom: 1px solid var(--color-border-light);
}

.header-left { display: flex; align-items: center; gap: var(--space-5); }

.back-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  color: var(--color-text-secondary);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
  flex-shrink: 0;
}

.back-btn:hover { color: var(--color-primary); background: var(--color-primary-light); }

.page-title-group { display: flex; flex-direction: column; gap: var(--space-1); }

.page-title {
  font-size: var(--font-size-3xl);
  font-weight: var(--font-weight-bold);
  color: var(--color-text-primary);
  letter-spacing: -0.5px;
}

.page-desc {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.status-badge {
  display: inline-block;
  padding: 2px 10px;
  font-size: var(--font-size-xs);
  border-radius: var(--radius-full);
  background: var(--color-bg-hover, #2a2b30);
  color: var(--color-text-secondary);
}

.status-badge.published { color: var(--color-primary); background: var(--color-primary-light); }
.status-badge.offline { color: var(--color-error); background: var(--color-error-light); }

.schedule-hint { font-size: var(--font-size-xs); color: var(--color-text-muted); }

.word-count {
  display: flex;
  align-items: baseline;
  gap: var(--space-1);
  padding: var(--space-3) var(--space-5);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  flex-shrink: 0;
}

.count-number { font-size: var(--font-size-xl); font-weight: var(--font-weight-bold); color: var(--color-primary); font-variant-numeric: tabular-nums; }
.count-label { font-size: var(--font-size-sm); color: var(--color-text-muted); }

.loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--space-20) 0;
}

.spinner {
  width: 36px;
  height: 36px;
  border: 3px solid var(--color-border);
  border-top-color: var(--color-primary);
  border-radius: 50%;
  margin-bottom: var(--space-4);
  animation: spin 0.8s linear infinite;
}

.loading-state p { font-size: var(--font-size-base); color: var(--color-text-muted); }

.error-banner {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-4);
  margin-bottom: var(--space-6);
  background: var(--color-error-light);
  color: var(--color-error);
  font-size: var(--font-size-sm);
  border-radius: var(--radius-md);
}

.editor-form { display: flex; flex-direction: column; gap: var(--space-6); }

.form-section { display: flex; flex-direction: column; gap: var(--space-3); }

.form-label {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-secondary);
  margin-left: var(--space-1);
}

.required { color: var(--color-error); }

.title-input {
  width: 100%;
  padding: 16px 20px;
  font-size: var(--font-size-2xl);
  font-weight: var(--font-weight-semibold);
  line-height: 1.4;
  border-radius: var(--radius-lg);
}

.title-input::placeholder { font-weight: normal; }

.input-hint { align-self: flex-end; font-size: var(--font-size-xs); color: var(--color-text-muted); }

.category-select-wrapper { position: relative; }

.select-icon {
  position: absolute;
  left: 16px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--color-text-muted);
  pointer-events: none;
}

.select-arrow {
  position: absolute;
  right: 16px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--color-text-muted);
  pointer-events: none;
}

.category-select {
  width: 100%;
  padding: 12px 16px 12px 44px;
  font-size: var(--font-size-base);
  cursor: pointer;
  appearance: none;
  padding-right: 44px;
}

.category-select:hover { border-color: var(--color-text-muted); }

.content-section { flex: 1; }

.content-input {
  width: 100%;
  min-height: 400px;
  padding: 20px;
  font-size: var(--font-size-base);
  line-height: var(--line-height-relaxed);
  border-radius: var(--radius-lg);
  font-family: inherit;
}

.schedule-section { display: flex; flex-direction: column; gap: var(--space-2); }

.schedule-row {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  flex-wrap: wrap;
}

.schedule-input {
  padding: 10px 14px;
  font-size: var(--font-size-sm);
  border-radius: var(--radius-md);
  color-scheme: dark;
}

.schedule-tip { font-size: var(--font-size-xs); color: var(--color-text-muted); }

.form-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--space-3);
  padding-top: var(--space-4);
  border-top: 1px solid var(--color-border-light);
  flex-wrap: wrap;
}

.save-state {
  margin-right: auto;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.save-state.saved { color: var(--color-primary); }
.save-state.error { color: var(--color-error); }

.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  height: 44px;
  padding: 0 24px;
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-medium);
  border-radius: var(--radius-md);
  transition: all var(--transition-fast);
  border: 1px solid transparent;
}

.btn-ghost { color: var(--color-text-secondary); }
.btn-ghost:hover:not(:disabled) { color: var(--color-text-primary); background: var(--color-bg-hover); }

.btn-outline {
  color: var(--color-primary);
  border-color: var(--color-primary);
  background: transparent;
}

.btn-outline:hover:not(:disabled) { background: var(--color-primary-light); }
.btn-outline.danger { color: var(--color-error); border-color: var(--color-error); }
.btn-outline.danger:hover:not(:disabled) { background: var(--color-error-light); }

.btn-primary { color: #ffffff; background: var(--color-primary); }
.btn-primary:hover:not(:disabled) { background: var(--color-primary-hover); }

.btn:disabled { cursor: not-allowed; opacity: 0.6; }

.spinner-sm {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255,255,255,0.3);
  border-top-color: #ffffff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes fadeInUp { from { opacity: 0; transform: translateY(16px); } to { opacity: 1; transform: translateY(0); } }
@keyframes spin { from { transform: rotate(0deg); } to { transform: rotate(360deg); } }
</style>
