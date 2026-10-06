<template>
  <div class="login-container">
    <div class="login-box">
      <div class="login-header">
        <h1>包你学会</h1>
        <p>智能英语学习伴学系统</p>
      </div>
      <el-card class="login-card">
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
              登 录
            </el-button>
          </el-form-item>
          <div class="login-footer">
            还没有账号？<router-link to="/auth/register">立即注册</router-link>
          </div>
        </el-form>
      </el-card>
    </div>
  </div>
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
      console.error('登录失败:', error)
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
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

.login-box {
  width: 420px;
}

.login-header {
  text-align: center;
  color: #fff;
  margin-bottom: 30px;

  h1 {
    font-size: 36px;
    margin-bottom: 8px;
    letter-spacing: 4px;
  }

  p {
    font-size: 16px;
    opacity: 0.9;
  }
}

.login-card {
  border-radius: 12px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.15);
  :deep(.el-card__body) {
    padding: 30px;
  }
}

.login-footer {
  text-align: center;
  font-size: 14px;
  color: #666;

  a {
    color: #409eff;
    text-decoration: none;
    &:hover {
      text-decoration: underline;
    }
  }
}
</style>
