<template>
  <main class="login-container">
    <div class="login-box">
      <div class="login-header">
        <span class="eyebrow">STUDYAGENT / ACCOUNT</span>
        <h1>包你学会</h1>
        <p>登录你的智能英语学习空间</p>
      </div>
      <section class="login-card">
        <el-form :model="loginForm" :rules="rules" ref="loginFormRef" size="large">
          <el-form-item prop="username">
            <el-input
              v-model="loginForm.username"
              placeholder="请输入用户名"
              :prefix-icon="User"
              clearable
            />
          </el-form-item>
          <el-form-item prop="password">
            <el-input
              v-model="loginForm.password"
              type="password"
              placeholder="请输入密码"
              :prefix-icon="Lock"
              show-password
              @keyup.enter="handleLogin"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="handleLogin" :loading="loading" style="width: 100%">
              登录
            </el-button>
          </el-form-item>
          <div class="login-footer">
            还没有账号？<router-link to="/auth/register">立即注册</router-link>
          </div>
        </el-form>
      </section>
      <p class="login-note">你的学习进度、错题和计划会在登录后自动同步</p>
    </div>
  </main>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const studentStore = useStudentStore()

const loginFormRef = ref(null)
const loading = ref(false)
const loginForm = ref({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const handleLogin = async () => {
  if (!loginFormRef.value) return

  await loginFormRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      await studentStore.login(loginForm.value)
      ElMessage.success('登录成功')
      // 支持守卫带回来的回跳地址；无回跳时回首页（首页路径是 /，不是 /dashboard）
      router.push(typeof route.query.redirect === 'string' ? route.query.redirect : '/')
    } catch (error) {
      const rawMessage = error?.message || ''
      const message = rawMessage.includes("Unknown column 'role'")
        ? '服务器数据库尚未完成升级，请联系管理员执行最新数据库迁移'
        : rawMessage || '登录失败，请稍后重试'
      ElMessage.error(message)
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped lang="scss">
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  padding: 48px 20px;
  background: var(--bg-soft);
}

.login-box {
  width: min(100%, 440px);
}

.login-header {
  text-align: center;
  margin-bottom: 24px;

  .eyebrow {
    display: block;
    margin-bottom: 14px;
    color: var(--text-3);
    font-size: 11px;
    font-weight: var(--fw-bold);
    letter-spacing: 0.12em;
  }

  h1 {
    color: var(--text-1);
    font-family: inherit;
    font-size: clamp(32px, 8vw, 46px);
    font-weight: var(--fw-heavy);
    letter-spacing: 0;
    line-height: 1.1;
    margin-bottom: 10px;
  }

  p {
    color: var(--text-3);
    font-size: var(--fs-body);
  }
}

.login-card {
  padding: 32px;
  background: var(--bg-card);
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
}

.login-footer {
  text-align: center;
  font-size: 14px;
  color: #666;

  a {
    color: var(--primary);
    text-decoration: none;
    &:hover {
      text-decoration: underline;
    }
  }
}

.login-note {
  margin-top: 18px;
  color: var(--text-3);
  font-size: 12px;
  text-align: center;
}

@media (max-width: 480px) {
  .login-container { padding: 28px 16px; }
  .login-card { padding: 24px 20px; }
}
</style>
