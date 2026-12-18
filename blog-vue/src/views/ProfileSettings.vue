<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useUserStore } from '../store/user'
import { userApi } from '../api'
import ProfileTabs from '../components/ProfileTabs.vue'

const userStore = useUserStore()

const profile = reactive({
  nickname: '',
  email: '',
  avatarUrl: '',
  bio: ''
})
const account = ref(null)
const profileLoading = ref(false)
const profileMsg = ref('')
const profileError = ref('')

const password = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const passwordLoading = ref(false)
const passwordMsg = ref('')
const passwordError = ref('')

const loadProfile = async () => {
  profileLoading.value = true
  profileError.value = ''
  try {
    const data = await userApi.me()
    account.value = data
    profile.nickname = data.nickname || ''
    profile.email = data.email || ''
    profile.avatarUrl = data.avatarUrl || ''
    profile.bio = data.bio || ''
  } catch (e) {
    profileError.value = e.message || '获取资料失败'
  } finally {
    profileLoading.value = false
  }
}

const saveProfile = async () => {
  profileMsg.value = ''
  profileError.value = ''
  if (!profile.nickname.trim()) {
    profileError.value = '昵称不能为空'
    return
  }
  profileLoading.value = true
  try {
    const data = await userApi.updateProfile({
      nickname: profile.nickname.trim(),
      email: profile.email.trim(),
      avatarUrl: profile.avatarUrl.trim(),
      bio: profile.bio.trim()
    })
    account.value = data
    // 同步头部展示的昵称/头像，避免需要刷新页面
    userStore.login({ ...userStore.state.user, nickname: data.nickname, avatarUrl: data.avatarUrl },
      userStore.state.token)
    profileMsg.value = '资料已保存'
  } catch (e) {
    profileError.value = e.message || '保存失败'
  } finally {
    profileLoading.value = false
  }
}

const changePassword = async () => {
  passwordMsg.value = ''
  passwordError.value = ''
  if (!password.oldPassword) {
    passwordError.value = '请输入原密码'
    return
  }
  if (password.newPassword.length < 6) {
    passwordError.value = '新密码长度不能少于 6 位'
    return
  }
  if (password.newPassword !== password.confirmPassword) {
    passwordError.value = '两次输入的新密码不一致'
    return
  }
  passwordLoading.value = true
  try {
    await userApi.changePassword({
      oldPassword: password.oldPassword,
      newPassword: password.newPassword
    })
    passwordMsg.value = '密码修改成功'
    password.oldPassword = ''
    password.newPassword = ''
    password.confirmPassword = ''
  } catch (e) {
    passwordError.value = e.message || '密码修改失败'
  } finally {
    passwordLoading.value = false
  }
}

onMounted(() => loadProfile())
</script>

<template>
  <main class="page">
    <ProfileTabs />

    <section class="card">
      <h2 class="card-title">个人资料</h2>
      <p v-if="profileError" class="msg error">{{ profileError }}</p>
      <p v-if="profileMsg" class="msg success">{{ profileMsg }}</p>

      <div class="field">
        <label>用户名</label>
        <input :value="account?.username || ''" disabled />
      </div>
      <div class="field">
        <label>昵称</label>
        <input v-model="profile.nickname" maxlength="30" placeholder="展示给其他用户的名字" />
      </div>
      <div class="field">
        <label>邮箱</label>
        <input v-model="profile.email" maxlength="100" placeholder="用于接收通知（可留空）" />
      </div>
      <div class="field">
        <label>头像地址</label>
        <input v-model="profile.avatarUrl" maxlength="255" placeholder="http(s) 图片链接" />
      </div>
      <div class="field">
        <label>个人简介</label>
        <textarea v-model="profile.bio" maxlength="200" rows="3" placeholder="简单介绍一下自己"></textarea>
      </div>
      <button class="btn btn-primary" :disabled="profileLoading" @click="saveProfile">
        {{ profileLoading ? '保存中...' : '保存资料' }}
      </button>
    </section>

    <section class="card">
      <h2 class="card-title">修改密码</h2>
      <p class="hint">修改密码需要校验原密码，修改后请使用新密码重新登录。</p>
      <p v-if="passwordError" class="msg error">{{ passwordError }}</p>
      <p v-if="passwordMsg" class="msg success">{{ passwordMsg }}</p>

      <div class="field">
        <label>原密码</label>
        <input v-model="password.oldPassword" type="password" autocomplete="current-password" />
      </div>
      <div class="field">
        <label>新密码</label>
        <input v-model="password.newPassword" type="password" autocomplete="new-password" />
      </div>
      <div class="field">
        <label>确认新密码</label>
        <input v-model="password.confirmPassword" type="password" autocomplete="new-password" />
      </div>
      <button class="btn btn-primary" :disabled="passwordLoading" @click="changePassword">
        {{ passwordLoading ? '提交中...' : '修改密码' }}
      </button>
    </section>
  </main>
</template>

<style scoped>
.page {
  max-width: 760px;
  margin: 0 auto;
  padding: var(--space-8) var(--space-6);
}

.card {
  padding: var(--space-6);
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-lg);
  margin-bottom: var(--space-6);
}

.card-title {
  font-size: var(--font-size-xl);
  color: var(--color-text-primary);
  margin-bottom: var(--space-4);
}

.hint {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  margin-bottom: var(--space-3);
}

.field {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin-bottom: var(--space-4);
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

.field input:disabled {
  color: var(--color-text-muted);
  cursor: not-allowed;
}

.msg {
  font-size: var(--font-size-sm);
  margin-bottom: var(--space-3);
}

.msg.error {
  color: var(--color-error);
}

.msg.success {
  color: var(--color-primary);
}

.btn {
  padding: 10px 20px;
  font-size: var(--font-size-sm);
  border-radius: var(--radius-md);
}

.btn-primary {
  background: var(--color-primary);
  color: #141616;
  font-weight: var(--font-weight-semibold);
}

.btn-primary:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
</style>
