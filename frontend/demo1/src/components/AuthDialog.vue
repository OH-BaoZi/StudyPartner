<template>
  <el-dialog
    v-model="isVisible"
    width="440px"
    :close-on-click-modal="false"
    :show-close="true"
    class="auth-dialog"
    @close="closeAuth"
  >
    <!-- 自定义头部 - 黑色粗体大字 -->
    <template #header>
      <div class="dialog-header">
        <span class="meeko-eyebrow">{{ mode === 'login' ? 'LOG IN' : 'SIGN UP' }}</span>
        <h3>{{ mode === 'login' ? '欢迎回来' : '加入我们' }}</h3>
        <p>{{ mode === 'login' ? '登录开启你的学习之旅' : '注册即可免费体验 AI 学伴' }}</p>
      </div>
    </template>

    <!-- 登录表单 -->
    <el-form
      v-if="mode === 'login'"
      :model="loginForm"
      :rules="loginRules"
      ref="loginFormRef"
      size="large"
      class="auth-form"
    >
      <el-form-item prop="username">
        <el-input v-model="loginForm.username" placeholder="用户名" :prefix-icon="User" clearable />
      </el-form-item>
      <el-form-item prop="password">
        <el-input
          v-model="loginForm.password"
          type="password"
          placeholder="密码"
          :prefix-icon="Lock"
          show-password
          @keyup.enter="handleLogin"
        />
      </el-form-item>
    </el-form>

    <!-- 注册表单 -->
    <el-form
      v-else
      :model="registerForm"
      :rules="registerRules"
      ref="registerFormRef"
      size="large"
      class="auth-form"
    >
      <el-form-item prop="username">
        <el-input v-model="registerForm.username" placeholder="用户名（3-20字符）" :prefix-icon="User" clearable />
      </el-form-item>
      <el-form-item prop="nickname">
        <el-input v-model="registerForm.nickname" placeholder="昵称" :prefix-icon="UserFilled" clearable />
      </el-form-item>
      <el-form-item prop="email">
        <el-input v-model="registerForm.email" placeholder="邮箱" :prefix-icon="Message" clearable />
      </el-form-item>
      <el-form-item prop="password">
        <el-input
          v-model="registerForm.password"
          type="password"
          placeholder="密码（至少6位）"
          :prefix-icon="Lock"
          show-password
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <div class="dialog-footer">
        <a
          v-if="mode === 'login'"
          class="switch-link"
          @click="mode = 'register'"
        >
          没有账号？去注册 →
        </a>
        <a
          v-else
          class="switch-link"
          @click="mode = 'login'"
        >
          已有账号？去登录 →
        </a>
        <div class="action-btns">
          <el-button @click="closeAuth">取消</el-button>
          <el-button
            v-if="mode === 'login'"
            type="primary"
            :loading="loading"
            @click="handleLogin"
          >
            登录
          </el-button>
          <el-button
            v-else
            type="primary"
            :loading="loading"
            @click="handleRegister"
          >
            注册
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { useAuth } from '@/composables/useAuth'
import { ElMessage } from 'element-plus'
import { User, UserFilled, Message, Lock } from '@element-plus/icons-vue'

const studentStore = useStudentStore()
const { isVisible, mode, closeAuth, onAuthSuccess } = useAuth()

const loginFormRef = ref(null)
const registerFormRef = ref(null)
const loading = ref(false)

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({ username: '', nickname: '', email: '', password: '' })

const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名长度为3-20个字符', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ]
}

const handleLogin = async () => {
  if (!loginFormRef.value) return
  await loginFormRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      await studentStore.login({ ...loginForm })
      ElMessage.success('登录成功')
      onAuthSuccess()
    } catch (error) {
      console.error('登录失败:', error)
    } finally {
      loading.value = false
    }
  })
}

const handleRegister = async () => {
  if (!registerFormRef.value) return
  await registerFormRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      await studentStore.register({ ...registerForm })
      ElMessage.success('注册成功，请登录')
      mode.value = 'login'
      loginForm.username = registerForm.username
    } catch (error) {
      console.error('注册失败:', error)
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
/* 自定义头部 - 黑色粗体大字 */
.dialog-header {
  padding: 4px 0;
}

.dialog-header .meeko-eyebrow {
  display: block;
  margin-bottom: 10px;
}

.dialog-header h3 {
  margin: 0 0 6px;
  font-size: 26px;
  color: var(--text-1);
  font-weight: var(--fw-heavy);
  letter-spacing: var(--tracking-tight);
  line-height: 1.2;
}

.dialog-header p {
  margin: 0;
  font-size: var(--fs-small);
  color: var(--text-3);
}

/* 表单 */
.auth-form {
  padding: 8px 4px 0;
}

/* 输入框 - 去圆角 (common.scss 已统一覆盖, 此处补充 prefix 图标颜色) */
.auth-form :deep(.el-input__prefix .el-icon) {
  color: var(--text-3);
}

/* 底部 */
.dialog-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 8px;
}

.switch-link {
  font-size: 14px;
  font-weight: var(--fw-medium);
  color: var(--text-1);
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 3px;
  transition: var(--transition-fast);
}

.switch-link:hover {
  color: var(--primary);
}

.action-btns {
  display: flex;
  gap: 10px;
}
</style>

<style>
/* 弹窗整体样式 - 去圆角去阴影, 极简白底 (非 scoped 以覆盖 Element Plus 默认) */
.auth-dialog .el-dialog {
  border-radius: var(--radius-lg) !important;
  overflow: hidden;
  box-shadow: none !important;
  border: 1px solid var(--border-light) !important;
}

.auth-dialog .el-dialog__header {
  padding: 24px 24px 16px !important;
  margin-right: 0 !important;
  border-bottom: 1px solid var(--border-light) !important;
  background: var(--bg-page) !important;
}

.auth-dialog .el-dialog__headerbtn {
  top: 20px;
  right: 20px;
  z-index: 2;
}

.auth-dialog .el-dialog__body {
  padding: 24px !important;
  color: var(--text-1) !important;
}

.auth-dialog .el-dialog__footer {
  padding: 16px 24px 24px !important;
  border-top: 1px solid var(--border-light) !important;
}
</style>
