<template>
  <div class="register-container">
    <div class="register-box">
      <div class="register-header">
        <h1>包你学会</h1>
        <p>创建您的学习账号</p>
      </div>
      <el-card class="register-card">
        <el-form :model="registerForm" :rules="rules" ref="registerFormRef" size="large">
          <el-form-item prop="username">
            <el-input
              v-model="registerForm.username"
              placeholder="请输入用户名"
              :prefix-icon="User"
              clearable
            />
          </el-form-item>
          <el-form-item prop="nickname">
            <el-input
              v-model="registerForm.nickname"
              placeholder="请输入昵称"
              :prefix-icon="UserFilled"
              clearable
            />
          </el-form-item>
          <el-form-item prop="email">
            <el-input
              v-model="registerForm.email"
              placeholder="请输入邮箱"
              :prefix-icon="Message"
              clearable
            />
          </el-form-item>
          <el-form-item prop="phone">
            <el-input
              v-model="registerForm.phone"
              placeholder="请输入手机号（选填）"
              :prefix-icon="Phone"
              clearable
            />
          </el-form-item>
          <el-form-item prop="password">
            <el-input
              v-model="registerForm.password"
              type="password"
              placeholder="请输入密码（至少8个字符）"
              :prefix-icon="Lock"
              show-password
            />
          </el-form-item>
          <el-form-item prop="confirmPassword">
            <el-input
              v-model="registerForm.confirmPassword"
              type="password"
              placeholder="请确认密码"
              :prefix-icon="Lock"
              show-password
              @keyup.enter="handleRegister"
            />
          </el-form-item>
          <el-form-item>
            <el-button
              type="primary"
              @click="handleRegister"
              :loading="loading"
              style="width: 100%"
            >
              注 册
            </el-button>
          </el-form-item>
          <div class="register-footer">
            已有账号？<router-link to="/auth/login">立即登录</router-link>
          </div>
        </el-form>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { ElMessage } from 'element-plus'
import { User, UserFilled, Message, Phone, Lock } from '@element-plus/icons-vue'

const router = useRouter()
const studentStore = useStudentStore()

const registerFormRef = ref(null)
const loading = ref(false)
const registerForm = ref({
  username: '',
  nickname: '',
  email: '',
  phone: '',
  password: '',
  confirmPassword: ''
})

const validatePass2 = (rule, value, callback) => {
  if (value === '') {
    callback(new Error('请再次输入密码'))
  } else if (value !== registerForm.value.password) {
    callback(new Error('两次输入密码不一致'))
  } else {
    callback()
  }
}

const rules = {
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
    { validator: (_rule, value, callback) => {
      if (!value || value.length < 8 || new TextEncoder().encode(value).length > 72) callback(new Error('密码至少8个字符，UTF-8长度不超过72字节'))
      else callback()
    }, trigger: 'blur' }
  ],
  confirmPassword: [{ required: true, validator: validatePass2, trigger: 'blur' }]
}

const handleRegister = async () => {
  if (!registerFormRef.value) return

  await registerFormRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      await studentStore.register({
        username: registerForm.value.username,
        nickname: registerForm.value.nickname,
        email: registerForm.value.email,
        phone: registerForm.value.phone,
        password: registerForm.value.password
      })
      ElMessage.success('注册成功，请登录')
      router.push('/auth/login')
    } catch (error) {
      console.error('注册失败:', error)
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped lang="scss">
.register-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  padding: 40px 20px;
}

.register-box {
  width: min(100%, 420px);
}

.register-header {
  text-align: center;
  color: var(--text-1);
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

.register-card {
  border-radius: 12px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.15);
  :deep(.el-card__body) {
    padding: 30px;
  }
}

.register-footer {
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
