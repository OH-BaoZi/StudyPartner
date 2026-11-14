<template>
  <div class="profile-page">
    <div class="profile-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">PROFILE</span>
        <h1>个人中心</h1>
        <p>管理您的个人信息与账户安全</p>
      </div>

      <el-row :gutter="32">
        <el-col :xs="24" :sm="24" :md="8">
          <div class="user-card animate-fade-up">
            <div class="user-info">
              <ProfileAvatar />
              <h3>{{ userInfo.nickname || '用户' }}</h3>
              <p>{{ userInfo.email }}</p>
              <span class="user-pill">认证学员</span>
            </div>
          </div>
        </el-col>

        <el-col :xs="24" :sm="24" :md="16">
          <div class="form-card animate-fade-up" style="animation-delay: 0.15s">
            <div class="card-head">
              <span class="meeko-eyebrow" style="margin-bottom: 0">PERSONAL INFO</span>
            </div>

            <el-form :model="editForm" label-width="100px">
              <el-form-item label="用户名">
                <el-input v-model="editForm.username" disabled />
              </el-form-item>
              <el-form-item label="昵称">
                <el-input v-model="editForm.nickname" />
              </el-form-item>
              <el-form-item label="邮箱">
                <el-input v-model="editForm.email" disabled />
              </el-form-item>
              <el-form-item label="手机号">
                <el-input v-model="editForm.phone" />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" @click="handleSave" :loading="saving">保存修改</el-button>
              </el-form-item>
            </el-form>

            <el-divider>
              <span class="divider-text">账户安全</span>
            </el-divider>

            <el-form :model="pwdForm" label-width="100px">
              <el-form-item label="当前密码">
                <el-input
                  v-model="pwdForm.oldPassword"
                  type="password"
                  show-password
                  placeholder="请输入当前密码"
                />
              </el-form-item>
              <el-form-item label="新密码">
                <el-input
                  v-model="pwdForm.newPassword"
                  type="password"
                  show-password
                  placeholder="请输入新密码"
                />
              </el-form-item>
              <el-form-item label="确认密码">
                <el-input
                  v-model="pwdForm.confirmPassword"
                  type="password"
                  show-password
                  placeholder="请再次输入新密码"
                />
              </el-form-item>
              <el-form-item>
                <el-button type="warning" plain @click="handleChangePwd" :loading="changingPwd"
                  >修改密码</el-button
                >
              </el-form-item>
            </el-form>
          </div>
        </el-col>
      </el-row>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, reactive, onMounted } from 'vue'
import ProfileAvatar from '@/components/profile/ProfileAvatar.vue'
import { useStudentStore } from '@/stores/modules/student'
import { studentAPI } from '@/api/modules/student'
import { ElMessage } from 'element-plus'

const userStore = useStudentStore()
const saving = ref(false)
const changingPwd = ref(false)

const userInfo = computed(() => userStore.userInfo || {})
const editForm = reactive({ id: '', username: '', nickname: '', email: '', phone: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

onMounted(() => {
  Object.assign(editForm, userInfo.value)
})

const handleSave = async () => {
  saving.value = true
  try {
    await studentAPI.update(editForm.id, {
      nickname: editForm.nickname,
      phone: editForm.phone
    })
    ElMessage.success('修改成功')
    await userStore.fetchUserInfo(editForm.id)
  } catch (error) {
    console.error('修改失败:', error)
  } finally {
    saving.value = false
  }
}

const handleChangePwd = async () => {
  if (!pwdForm.newPassword || pwdForm.newPassword.length < 8 || new TextEncoder().encode(pwdForm.newPassword).length > 72) {
    ElMessage.warning('密码至少8个字符，UTF-8长度不超过72字节')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次密码不一致')
    return
  }
  changingPwd.value = true
  try {
    await studentAPI.changePassword(editForm.id, {
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
  } catch (error) {
    console.error('修改密码失败:', error)
  } finally {
    changingPwd.value = false
  }
}
</script>

<style scoped lang="scss">
.profile-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.profile-wrap {
  max-width: 1100px;
  margin: 0 auto;

  > .el-row {
    row-gap: 24px;
  }
}

.page-head {
  margin-bottom: 56px;

  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }

  h1 {
    font-size: var(--fs-h2);
    color: var(--text-1);
    margin-bottom: 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-h2);
    line-height: 1.1;
  }

  p {
    font-size: var(--fs-body);
    color: var(--text-3);
  }
}

/* 用户卡 - 极简, 方形头像 */
.user-card {
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  padding: 36px 24px;
  background: var(--bg-page);
  height: 100%;
}

.user-info {
  text-align: left;

  h3 {
    margin: 0 0 6px;
    color: var(--text-1);
    font-size: 22px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  > p {
    color: var(--text-3);
    font-size: var(--fs-small);
    margin: 0 0 16px;
  }

  .user-pill {
    display: inline-flex;
    align-items: center;
    padding: 4px 12px;
    background: var(--primary-soft);
    color: var(--text-1);
    border-radius: var(--radius-full);
    font-size: var(--fs-link);
    font-weight: var(--fw-medium);
    letter-spacing: var(--tracking-tight);
  }
}

/* 表单卡 - 极简细边框 */
.form-card {
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  padding: 36px 32px;
  background: var(--bg-page);

  .card-head {
    margin-bottom: 24px;
    padding-bottom: 16px;
    border-bottom: 1px solid var(--border-light);
  }
}

.divider-text {
  font-size: var(--fs-link);
  color: var(--text-3);
  font-weight: var(--fw-medium);
  letter-spacing: var(--tracking-tight);
}

/* 表单输入框 - 去圆角去阴影 (common.scss 已统一覆盖) */
:deep(.el-form-item__label) {
  color: var(--text-2);
  font-weight: var(--fw-medium);
  font-size: var(--fs-small);
}

:deep(.el-input.is-disabled .el-input__wrapper) {
  background: var(--bg-soft) !important;
}

@media (max-width: 767px) {
  .profile-page {
    padding: 32px 16px;
  }

  .page-head {
    margin-bottom: 28px;
  }

  .user-card,
  .form-card {
    padding: 24px 16px;
  }
}
</style>
