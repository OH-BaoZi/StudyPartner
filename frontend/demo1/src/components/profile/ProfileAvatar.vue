<template>
  <div class="avatar-editor" :aria-busy="uploading">
    <UserAvatar
      class="profile-avatar"
      :src="previewUrl || userStore.userInfo?.avatarUrl || ''"
      :name="userStore.getNickname"
      @load="handlePreviewLoad"
      @error="handlePreviewError"
    />
    <input
      ref="fileInput"
      class="avatar-file-input"
      type="file"
      accept="image/jpeg,image/png,.jpg,.jpeg,.png"
      aria-label="选择头像图片"
      :disabled="uploading"
      @change="handleSelect"
    />
    <div class="avatar-actions">
      <el-button size="small" :disabled="uploading" @click="fileInput?.click()">
        {{ selectedFile ? '重新选择' : '修改头像' }}
      </el-button>
      <template v-if="selectedFile">
        <el-button
          size="small"
          type="primary"
          :loading="uploading"
          :disabled="!previewReady"
          @click="handleUpload"
        >保存头像</el-button>
        <el-button size="small" text :disabled="uploading" @click="clearSelection">取消</el-button>
      </template>
    </div>
    <p class="avatar-tip">支持 JPG、PNG，最大 5MB；居中裁切为方形</p>
    <p v-if="selectedFile && !uploadError" class="avatar-status" aria-live="polite">
      {{ uploading ? '正在保存头像…' : '当前为预览，点击「保存头像」后生效' }}
    </p>
    <p v-if="uploadError" class="avatar-error" role="alert">{{ uploadError }}，可重试保存</p>
  </div>
</template>

<script setup>
import { onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { useStudentStore } from '@/stores/modules/student'

const userStore = useStudentStore()
const fileInput = ref(null)
const selectedFile = ref(null)
const previewUrl = ref('')
const previewReady = ref(false)
const uploading = ref(false)
const uploadError = ref('')

const clearSelection = () => {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
  selectedFile.value = null
  previewReady.value = false
  uploadError.value = ''
}

const handleSelect = (event) => {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || uploading.value) return
  if (!['image/jpeg', 'image/png'].includes(file.type)) {
    ElMessage.warning('请选择 JPG 或 PNG 图片')
    return
  }
  if (!file.size || file.size > 5 * 1024 * 1024) {
    ElMessage.warning(file.size ? '头像图片不能超过5MB' : '请选择有效的图片文件')
    return
  }
  clearSelection()
  selectedFile.value = file
  previewUrl.value = URL.createObjectURL(file)
}

const handlePreviewLoad = (url) => {
  if (url === previewUrl.value) previewReady.value = true
}
const handlePreviewError = (url) => {
  if (url !== previewUrl.value) return
  clearSelection()
  ElMessage.warning('无法读取图片，请选择有效的 JPG 或 PNG 图片')
}

const handleUpload = async () => {
  if (!selectedFile.value || !previewReady.value || uploading.value) return
  uploading.value = true
  uploadError.value = ''
  try {
    await userStore.updateAvatar(selectedFile.value)
    clearSelection()
    ElMessage.success('头像已更新')
  } catch (error) {
    uploadError.value = error.message || '头像保存失败'
  } finally {
    uploading.value = false
  }
}

onBeforeUnmount(clearSelection)
</script>

<style scoped lang="scss">
.avatar-editor {
  margin-bottom: 24px;
}

.profile-avatar {
  width: 80px;
  height: 80px;
  margin-bottom: 16px;
  font-size: 32px;
}

.avatar-file-input {
  display: none;
}

.avatar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;

  .el-button + .el-button {
    margin-left: 0;
  }
}

.avatar-tip,
.avatar-status,
.avatar-error {
  margin: 10px 0 0;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.6;
}

.avatar-error {
  color: var(--el-color-danger);
}
</style>
