<template>
  <!-- 学习任务详情：出题 → 作答 → AI 评分
       TODO(9/29): 接 /api/learning/start 与 /submit -->
  <view class="page-wrap">
    <view v-if="loading" class="loading-box">正在为你出题…</view>

    <view v-else-if="error" class="empty-state">
      <view class="empty-title">题目加载失败</view>
      <view class="empty-desc">{{ error }}</view>
      <view class="btn-primary is-plain" @tap="load">重新加载</view>
    </view>

    <template v-else>
      <view class="card">
        <view class="card-title">{{ taskTitle }}</view>
        <view v-if="question" class="q-stem">{{ question.stem || question.content }}</view>
        <view v-else class="text-sub">该题型待接入（{{ type || '默认' }}）</view>
      </view>

      <view v-if="options.length > 0" class="card">
        <view
          v-for="(opt, i) in options"
          :key="i"
          class="option-item"
          :class="{ 'is-selected': selected === i }"
          @tap="selected = i"
        >
          <view class="option-key">{{ String.fromCharCode(65 + i) }}</view>
          <view class="option-text">{{ opt }}</view>
        </view>
      </view>

      <view v-if="question" class="btn-primary submit-btn" :class="{ 'is-disabled': submitting }" @tap="onSubmit">
        {{ submitting ? '正在批改…' : '提交答案' }}
      </view>

      <view v-if="feedback" class="card feedback-card">
        <view class="card-title">批改结果</view>
        <view class="fb-score">得分：{{ feedback.score ?? '—' }}</view>
        <view class="fb-text">{{ feedback.comment || feedback.feedback || '' }}</view>
        <view class="ai-disclaimer">
          批改内容由智能工具生成，仅供参考，请以教材为准
        </view>

        <!-- 错题答疑入口：从这里通向苏格拉底辅导 -->
        <view class="btn-primary is-plain tutor-btn" @tap="goTutor">这题不懂？让老师引导你</view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import learningAPI from '@/api/modules/learning'
import { getStudentId, getToken, redirectToLogin } from '@/utils/auth'

const type = ref('')
const loading = ref(true)
const error = ref('')
const question = ref(null)
const selected = ref(-1)
const submitting = ref(false)
const feedback = ref(null)
const taskId = ref('')

const taskTitle = computed(() => {
  const map = {
    vocabulary: '单词练习',
    listening: '听力精练',
    reading: '阅读训练',
    grammar: '语法专项'
  }
  return map[type.value] || '学习任务'
})

const options = computed(() => {
  const q = question.value
  if (!q) return []
  const opts = q.options || q.choices
  if (!opts) return []
  if (Array.isArray(opts)) return opts
  return Object.values(opts)
})

onLoad((opts) => {
  type.value = (opts && opts.type) || ''
  taskId.value = (opts && opts.id) || ''
  load()
})

async function load() {
  if (!getToken()) return redirectToLogin()

  loading.value = true
  error.value = ''
  try {
    const res = await learningAPI.start({
      studentId: getStudentId(),
      taskId: taskId.value || undefined,
      type: type.value || undefined
    })
    question.value = res && (res.question || res)
    if (question.value && question.value.taskId) taskId.value = question.value.taskId
    if (res && res.taskId) taskId.value = res.taskId
  } catch (e) {
    error.value = e.message || '请稍后重试'
  } finally {
    loading.value = false
  }
}

async function onSubmit() {
  if (submitting.value) return
  const q = question.value
  if (!q) return

  const answer = selected.value >= 0 ? options.value[selected.value] : ''

  submitting.value = true
  try {
    const res = await learningAPI.submit({
      studentId: getStudentId(),
      taskId: taskId.value,
      answer
    })
    feedback.value = res || {}
  } catch (e) {
    uni.showToast({ title: '提交失败，请重试', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

function goTutor() {
  uni.navigateTo({ url: '/pages/tutor/tutor' })
}
</script>

<style lang="scss" scoped>
.q-stem {
  font-size: 30rpx;
  line-height: 1.7;
}

.option-item {
  display: flex;
  align-items: flex-start;
  padding: 24rpx;
  border-radius: 16rpx;
  border: 2rpx solid var(--color-border);
  margin-bottom: 20rpx;

  &:last-child {
    margin-bottom: 0;
  }

  &.is-selected {
    border-color: var(--color-primary);
    background: rgba(43, 109, 229, 0.06);
  }
}

.option-key {
  width: 48rpx;
  height: 48rpx;
  border-radius: 50%;
  background: var(--color-bg);
  color: var(--color-text-sub);
  font-size: 26rpx;
  text-align: center;
  line-height: 48rpx;
  margin-right: 20rpx;
  flex-shrink: 0;
}

.option-text {
  flex: 1;
  font-size: 28rpx;
  line-height: 1.6;
}

.submit-btn {
  margin-top: 8rpx;
}

.feedback-card {
  margin-top: 24rpx;
}

.fb-score {
  font-size: 40rpx;
  font-weight: 600;
  color: var(--color-primary);
  margin-bottom: 16rpx;
}

.fb-text {
  font-size: 28rpx;
  line-height: 1.7;
}

.tutor-btn {
  margin-top: 28rpx;
}
</style>
