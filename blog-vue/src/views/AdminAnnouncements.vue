<script setup>
import { ref, reactive, onMounted } from 'vue'
import { noticeApi } from '../api'
import { formatTime } from '../utils/format'

const items = ref([])
const loading = ref(false)
const error = ref('')
const saving = ref(false)
const editingId = ref(null)
const message = ref('')

const form = reactive({
  title: '',
  content: '',
  status: 'DRAFT',
  effectiveTime: '',
  expireTime: '',
  pinned: false,
  sortOrder: 0
})

const resetForm = () => {
  editingId.value = null
  form.title = ''
  form.content = ''
  form.status = 'DRAFT'
  form.effectiveTime = ''
  form.expireTime = ''
  form.pinned = false
  form.sortOrder = 0
}

const fetchList = async () => {
  loading.value = true
  error.value = ''
  try {
    items.value = await noticeApi.adminList()
  } catch (e) {
    error.value = e.message || '获取公告失败'
    items.value = []
  } finally {
    loading.value = false
  }
}

const toInputTime = (value) => (value ? String(value).slice(0, 16) : '')

const edit = (item) => {
  editingId.value = item.id
  form.title = item.title
  form.content = item.content
  form.status = item.status
  form.effectiveTime = toInputTime(item.effectiveTime)
  form.expireTime = toInputTime(item.expireTime)
  form.pinned = Boolean(item.pinned)
  form.sortOrder = item.sortOrder || 0
  message.value = ''
}

const submit = async () => {
  message.value = ''
  if (!form.title.trim()) {
    alert('请填写公告标题')
    return
  }
  if (!form.content.trim()) {
    alert('请填写公告正文')
    return
  }
  saving.value = true
  try {
    const payload = {
      title: form.title.trim(),
      content: form.content,
      status: form.status,
      effectiveTime: form.effectiveTime || null,
      expireTime: form.expireTime || null,
      pinned: form.pinned,
      sortOrder: Number(form.sortOrder) || 0
    }
    if (editingId.value) {
      await noticeApi.update(editingId.value, payload)
      message.value = '公告已更新'
    } else {
      await noticeApi.create(payload)
      message.value = '公告已创建'
    }
    resetForm()
    await fetchList()
  } catch (e) {
    alert(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

const publish = async (item) => {
  try {
    await noticeApi.publish(item.id)
    await fetchList()
  } catch (e) {
    alert(e.message || '发布失败')
  }
}

const offline = async (item) => {
  try {
    await noticeApi.offline(item.id)
    await fetchList()
  } catch (e) {
    alert(e.message || '下架失败')
  }
}

const remove = async (item) => {
  if (!confirm('确定删除该公告吗？')) return
  try {
    await noticeApi.delete(item.id)
    if (editingId.value === item.id) resetForm()
    await fetchList()
  } catch (e) {
    alert(e.message || '删除失败')
  }
}

const statusLabel = (value) => {
  if (value === 'PUBLISHED') return '已发布'
  if (value === 'OFFLINE') return '已下架'
  return '草稿'
}

onMounted(() => fetchList())
</script>

<template>
  <main class="page">
    <div class="page-header">
      <h1 class="page-title">公告管理</h1>
      <p class="page-desc">草稿、定时生效、置顶与下架；发布后向启用用户下发系统通知</p>
    </div>

    <section class="editor">
      <h2 class="card-title">{{ editingId ? '编辑公告' : '新建公告' }}</h2>
      <p v-if="message" class="msg success">{{ message }}</p>

      <div class="field">
        <label>标题</label>
        <input v-model="form.title" maxlength="100" placeholder="公告标题" />
      </div>
      <div class="field">
        <label>正文</label>
        <textarea v-model="form.content" rows="5" placeholder="公告正文"></textarea>
      </div>
      <div class="row">
        <div class="field">
          <label>生效时间（可空）</label>
          <input v-model="form.effectiveTime" type="datetime-local" />
        </div>
        <div class="field">
          <label>失效时间（可空）</label>
          <input v-model="form.expireTime" type="datetime-local" />
        </div>
      </div>
      <div class="row">
        <div class="field">
          <label>排序值（越大越靠前）</label>
          <input v-model="form.sortOrder" type="number" min="0" />
        </div>
        <label class="checkbox">
          <input v-model="form.pinned" type="checkbox" />
          置顶
        </label>
      </div>

      <div class="editor-actions">
        <button class="btn primary" :disabled="saving" @click="submit">
          {{ saving ? '保存中...' : (editingId ? '保存修改' : '创建公告') }}
        </button>
        <button v-if="editingId" class="btn" @click="resetForm">取消编辑</button>
      </div>
    </section>

    <p v-if="error" class="tip error">{{ error }}</p>
    <p v-else-if="loading" class="tip">加载中...</p>
    <p v-else-if="items.length === 0" class="tip">暂无公告</p>

    <ul v-else class="list">
      <li v-for="item in items" :key="item.id" class="item">
        <div class="item-head">
          <span class="title">{{ item.title }}</span>
          <span class="badge" :class="item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
        </div>
        <p class="content">{{ item.content }}</p>
        <p class="meta">
          <span>创建：{{ formatTime(item.createTime) }}</span>
          <span v-if="item.effectiveTime">生效：{{ formatTime(item.effectiveTime) }}</span>
          <span v-if="item.expireTime">失效：{{ formatTime(item.expireTime) }}</span>
          <span v-if="item.pinned">已置顶</span>
        </p>
        <div class="actions">
          <button class="btn" @click="edit(item)">编辑</button>
          <button v-if="item.status !== 'PUBLISHED'" class="btn" @click="publish(item)">发布</button>
          <button v-if="item.status === 'PUBLISHED'" class="btn" @click="offline(item)">下架</button>
          <button class="btn danger" @click="remove(item)">删除</button>
        </div>
      </li>
    </ul>
  </main>
</template>

<style scoped>
.page {
  max-width: 900px;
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

.editor {
  padding: var(--space-5);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  margin-bottom: var(--space-6);
}

.card-title {
  font-size: var(--font-size-lg);
  color: var(--color-text-primary);
  margin-bottom: var(--space-4);
}

.field {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin-bottom: var(--space-4);
  flex: 1;
}

.field label {
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
}

.field input,
.field textarea {
  width: 100%;
  padding: 10px 12px;
  background: var(--color-bg);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  color: var(--color-text-primary);
  font-size: var(--font-size-sm);
  resize: vertical;
}

.field input:focus,
.field textarea:focus {
  border-color: var(--color-primary);
  outline: none;
}

.row {
  display: flex;
  gap: var(--space-4);
  align-items: center;
}

.checkbox {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  margin-bottom: var(--space-4);
}

.editor-actions {
  display: flex;
  gap: var(--space-2);
}

.msg.success {
  color: var(--color-primary);
  font-size: var(--font-size-sm);
  margin-bottom: var(--space-3);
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
}

.item-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-3);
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
  color: var(--color-text-muted);
  background: var(--color-bg-hover);
}

.badge.published {
  color: var(--color-primary);
  background: rgba(126, 200, 160, 0.12);
}

.badge.offline {
  color: var(--color-error);
  background: var(--color-error-light);
}

.content {
  margin: var(--space-3) 0;
  font-size: var(--font-size-sm);
  color: var(--color-text-secondary);
  word-break: break-word;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.actions {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
}

.btn {
  padding: 6px 14px;
  font-size: var(--font-size-sm);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
  background: transparent;
}

.btn:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.btn.primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #141616;
  font-weight: var(--font-weight-semibold);
}

.btn.danger:hover {
  color: var(--color-error);
  border-color: var(--color-error);
}
</style>
