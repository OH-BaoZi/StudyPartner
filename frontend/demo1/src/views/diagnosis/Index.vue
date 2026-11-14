<template>
  <div class="diagnosis-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">DIAGNOSIS</span>
        <h1>学情诊断</h1>
        <p>上传资料由 AI 分析；试卷测试按服务端标准答案更新已测能力，未测维度保留原值</p>
      </div>

      <!-- 未登录 -->
      <div v-if="!userStore.isLoggedIn" class="empty-state">
        <h3>登录后开始诊断</h3>
          <p>根据您提供的资料或实际测试结果建立学情画像</p>
        <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
      </div>

      <!-- 已登录: 三步式诊断 -->
      <template v-else>
        <!-- 步骤指示器 -->
        <div class="steps-indicator">
          <div
            v-for="(s, i) in stepLabels"
            :key="i"
            class="step-item"
            :class="{ active: currentStep === i, done: currentStep > i }"
          >
            <span class="step-no">{{ String(i + 1).padStart(2, '0') }}</span>
            <span class="step-text">{{ s }}</span>
          </div>
        </div>

        <!-- 测试阶段指示器（仅 exam 模式 Step 2 时显示） -->
        <div v-if="currentStep === 2 && mode === 'exam'" class="phase-indicator">
          <span
            class="phase-item"
            :class="{ active: testPhase === 'written', done: testPhase !== 'written' }"
          >
            笔试
          </span>
          <span v-if="includeListening" class="phase-arrow">→</span>
          <span
            v-if="includeListening"
            class="phase-item"
            :class="{ active: testPhase === 'listening', done: testPhase === 'speaking' }"
          >
            听力
          </span>
          <span v-if="includeSpeaking" class="phase-arrow">→</span>
          <span
            v-if="includeSpeaking"
            class="phase-item"
            :class="{ active: testPhase === 'speaking', done: false }"
          >
            口语
          </span>
        </div>

        <!-- Step 1: 选择诊断方式 -->
        <div v-if="currentStep === 0" class="step-content animate-fade-up">
          <div class="choice-list">
            <div class="choice-card" @click="goUpload">
              <span class="meeko-num">01</span>
              <h3>上传资料诊断</h3>
              <p>上传成绩单、试卷、作业等图片或文档,AI 自动分析薄弱项</p>
              <a class="meeko-link">选择此方式 →</a>
            </div>
            <div class="choice-card" @click="goExam">
              <span class="meeko-num">02</span>
              <h3>试卷测试诊断</h3>
              <p>系统根据您选择的考试类型生成测试题,完成测试后获得诊断</p>
              <a class="meeko-link">选择此方式 →</a>
            </div>
            <div class="choice-card" @click="goChat">
              <span class="meeko-num">03</span>
              <h3>对话式诊断</h3>
              <p>AI 主动提问,您只需逐步回答,无需准备资料</p>
              <a class="meeko-link">选择此方式 →</a>
            </div>
          </div>
        </div>

        <!-- Step 2A: 上传资料 -->
        <div
          v-else-if="currentStep === 1 && mode === 'upload'"
          class="step-content animate-fade-up"
        >
          <div class="form-card">
            <h3>上传学习资料</h3>
            <p class="form-desc">支持图片(JPG/PNG)、文档(PDF/Word/TXT)、Excel 等格式</p>
            <p class="form-desc">资料上传不评估听力和口语，请通过训练提升分数。</p>
            <p class="diagnosis-retention-hint">再次诊断时，资料未涉及的能力不做修改。</p>

            <div
              class="upload-area"
              :class="{ dragging: isDragging }"
              @dragover.prevent="isDragging = true"
              @dragleave.prevent="isDragging = false"
              @drop.prevent="onDrop"
              @click="fileInputRef?.click()"
            >
              <input
                ref="fileInputRef"
                type="file"
                accept=".pdf,.doc,.docx,.txt,.jpg,.png,.xlsx,.xls"
                style="display: none"
                @change="onFileSelected"
              />
              <div v-if="!uploadFile" class="upload-placeholder">
                <span class="upload-icon">+</span>
                <p>点击或拖拽文件到此处上传</p>
                <span class="upload-hint">单个文件,大小不超过 10MB</span>
              </div>
              <div v-else class="upload-file">
                <span class="file-name">{{ uploadFile.name }}</span>
                <span class="file-size">{{ formatSize(uploadFile.size) }}</span>
                <a class="remove-link" @click.stop="uploadFile = null">移除</a>
              </div>
            </div>

            <div class="form-row">
              <label>考试类型</label>
              <select v-model="uploadForm.examType" class="form-select">
                <option value="">不指定</option>
                <option value="PRIMARY">小学英语</option>
                <option value="JUNIOR">初中英语</option>
                <option value="SENIOR">高中英语</option>
                <option value="CET4">英语四级</option>
                <option value="CET6">英语六级</option>
                <option value="IELTS">雅思</option>
                <option value="TOEFL">托福</option>
              </select>
            </div>

            <div class="form-row">
              <label>目标分数</label>
              <input
                v-model.number="uploadForm.targetScore"
                type="number"
                class="form-input"
                placeholder="例如: 425"
              />
            </div>

            <div class="form-row">
              <label>文字描述</label>
              <textarea
                v-model="uploadForm.description"
                class="form-textarea"
                rows="4"
                placeholder="可选: 描述您的学习情况、薄弱环节等..."
              ></textarea>
            </div>

            <div class="form-actions">
              <a class="meeko-link" @click="currentStep = 0">← 返回</a>
              <a
                class="meeko-btn"
                :class="{ disabled: !uploadFile && !uploadForm.description }"
                @click="submitUpload"
              >
                {{ submitting ? '诊断中...' : '开始诊断 →' }}
              </a>
            </div>
          </div>
        </div>

        <!-- Step 2B: 试卷测试 -->
        <div v-else-if="currentStep === 1 && mode === 'exam'" class="step-content animate-fade-up">
          <div class="form-card">
            <h3>试卷测试</h3>
            <p class="form-desc">系统将根据您选择的考试类型生成测试题</p>

            <div class="form-row">
              <label>考试类型</label>
              <select v-model="examForm.examType" class="form-select">
                <option value="PRIMARY">小学英语</option>
                <option value="JUNIOR">初中英语</option>
                <option value="SENIOR">高中英语</option>
                <option value="CET4">英语四级</option>
                <option value="CET6">英语六级</option>
                <option value="IELTS">雅思</option>
                <option value="TOEFL">托福</option>
              </select>
            </div>

            <div class="form-row">
              <label>题目数量</label>
              <input
                v-model.number="examForm.questionCount"
                type="number"
                class="form-input"
                min="5"
                max="50"
                placeholder="默认 25 道"
              />
            </div>

            <div class="form-row">
              <label class="checkbox-label">
                <input type="checkbox" v-model="includeListening" />
                <span>包含听力测试（播放音频后答题）</span>
              </label>
            </div>

            <div class="form-row">
              <label class="checkbox-label">
                <input type="checkbox" v-model="includeSpeaking" :disabled="!sttSupported" />
                <span>包含口语测试（通过 Web Speech 识别，评价文本表达）</span>
              </label>
              <p v-if="!sttSupported" class="form-desc">当前浏览器不支持 Web Speech 语音识别，请使用支持的浏览器进行口语测试。</p>
            </div>

            <div class="form-actions">
              <a class="meeko-link" @click="currentStep = 0">← 返回</a>
              <a class="meeko-btn" :class="{ disabled: !examForm.examType }" @click="startExam">
                {{ submitting ? '生成题目中...' : '开始测试 →' }}
              </a>
            </div>
          </div>
        </div>

        <!-- Step 2C: 对话式诊断 -->
        <div v-else-if="currentStep === 1 && mode === 'chat'" class="step-content animate-fade-up">
          <div class="chat-card">
            <div class="chat-head">
              <h3>对话式诊断</h3>
              <span class="chat-progress">{{ chatProgress }}%</span>
            </div>

            <div class="chat-progress-bar">
              <div class="chat-progress-fill" :style="{ width: chatProgress + '%' }"></div>
            </div>

            <p class="diagnosis-retention-hint">再次诊断时，未提及的能力不做修改。</p>

            <div class="chat-messages" ref="chatMessageRef">
              <div v-for="(m, idx) in chatMessages" :key="idx" class="chat-msg" :class="m.role">
                <div class="chat-bubble">{{ m.content }}</div>
              </div>
              <div v-if="chatLoading" class="chat-msg assistant">
                <div class="chat-bubble">AI 正在思考...</div>
              </div>
            </div>

            <div v-if="!chatCompleted" class="chat-input-row">
              <input
                v-model="chatInput"
                class="chat-text-input"
                type="text"
                placeholder="请输入您的回答..."
                :disabled="chatLoading"
                @keyup.enter="sendChatAnswer"
              />
              <a
                class="meeko-btn"
                :class="{ disabled: !chatInput.trim() || chatLoading }"
                @click="sendChatAnswer"
                >发送 →</a
              >
            </div>

            <div v-if="chatCompleted" class="form-actions chat-actions">
              <a class="meeko-link" @click="resetDiagnosis">← 重新诊断</a>
              <a class="meeko-btn" @click="viewChatResult">查看诊断画像 →</a>
            </div>
          </div>
        </div>

        <!-- Step 3A: 答题中 -->
        <div v-else-if="currentStep === 2 && mode === 'exam'" class="step-content animate-fade-up">
          <!-- ===== 笔试阶段 ===== -->
          <div v-if="testPhase === 'written'" class="exam-card">
            <div class="exam-head">
              <h3>笔试</h3>
              <span class="exam-progress">{{ answeredCount }} / {{ questions.length }}</span>
            </div>

            <div class="question-list">
              <div v-for="(q, idx) in questions" :key="q.questionId" class="question-item">
                <div class="question-stem">
                  <span class="q-no">{{ String(idx + 1).padStart(2, '0') }}</span>
                  <span>{{ q.stem }}</span>
                </div>
                <div
                  class="question-options"
                  v-if="q.questionType !== 'FILL' && q.options && q.options.length"
                >
                  <label
                    v-for="(opt, oi) in q.options"
                    :key="oi"
                    class="option-item"
                    :class="{ selected: answers[q.questionId] === String.fromCharCode(65 + oi) }"
                  >
                    <input
                      type="radio"
                      :name="'q' + q.questionId"
                      :value="String.fromCharCode(65 + oi)"
                      v-model="answers[q.questionId]"
                    />
                    <span class="opt-letter">{{ String.fromCharCode(65 + oi) }}</span>
                    <span class="opt-text">{{ opt }}</span>
                  </label>
                </div>
                <div class="fill-input" v-else>
                  <input
                    type="text"
                    class="fill-text-input"
                    :placeholder="'请输入答案...'"
                    v-model="answers[q.questionId]"
                  />
                </div>
              </div>
            </div>

            <div class="form-actions">
              <span></span>
              <a
                class="meeko-btn"
                :class="{ disabled: answeredCount < questions.length }"
                @click="goToNextPhase"
              >
                {{
                  includeListening
                    ? '下一部分: 听力测试 →'
                    : includeSpeaking
                      ? '下一部分: 口语测试 →'
                      : '提交测试 →'
                }}
              </a>
            </div>
          </div>

          <!-- ===== 听力阶段 ===== -->
          <div v-else-if="testPhase === 'listening'" class="exam-card">
            <div class="exam-head">
              <h3>听力测试</h3>
              <span class="exam-progress"
                >{{ listeningAnsweredCount }} / {{ listeningData?.questions?.length || 0 }}</span
              >
            </div>

            <div v-if="listeningData" class="listening-section">
              <div class="audio-player">
                <div class="audio-info">
                  <span class="audio-icon">🎧</span>
                  <span class="audio-title">{{ listeningData.audioTitle || '听力材料' }}</span>
                </div>
                <audio
                  v-if="listeningData.audioUrl"
                  ref="audioRef"
                  :src="listeningData.audioUrl"
                  controls
                  class="audio-element"
                  @play="listeningPlaying = true"
                  @pause="listeningPlaying = false"
                  @ended="listeningPlaying = false"
                ></audio>
                <p v-else class="audio-unavailable">暂无音频文件，请根据题目作答</p>
              </div>

              <p v-if="listeningData.message" role="status">{{ listeningData.message }}</p>
              <div class="question-list">
                <div
                  v-for="(q, idx) in listeningData.questions || []"
                  :key="q.questionId"
                  class="question-item"
                >
                  <div class="question-stem">
                    <span class="q-no">{{ String(idx + 1).padStart(2, '0') }}</span>
                    <span>{{ q.stem }}</span>
                  </div>
                  <div class="question-options" v-if="q.options && q.options.length">
                    <label
                      v-for="(opt, oi) in q.options"
                      :key="oi"
                      class="option-item"
                      :class="{
                        selected: listeningAnswers[q.questionId] === String.fromCharCode(65 + oi)
                      }"
                    >
                      <input
                        type="radio"
                        :name="'lq' + q.questionId"
                        :value="String.fromCharCode(65 + oi)"
                        v-model="listeningAnswers[q.questionId]"
                      />
                      <span class="opt-letter">{{ String.fromCharCode(65 + oi) }}</span>
                      <span class="opt-text">{{ opt }}</span>
                    </label>
                  </div>
                </div>
              </div>
            </div>

            <div class="form-actions">
              <a class="meeko-link" @click="testPhase = 'written'">← 返回笔试</a>
              <a
                class="meeko-btn"
                :class="{
                  disabled: listeningAnsweredCount < (listeningData?.questions?.length || 0)
                }"
                @click="goToNextPhase"
              >
                {{ includeSpeaking ? '下一部分: 口语测试 →' : '提交测试 →' }}
              </a>
            </div>
          </div>

          <!-- ===== 口语阶段 ===== -->
          <div v-else-if="testPhase === 'speaking'" class="exam-card">
            <div class="exam-head">
              <h3>口语测试</h3>
              <span class="exam-progress"
                >{{ speakingCompletedCount }} / {{ speakingData?.prompts?.length || 0 }}</span
              >
            </div>

            <div v-if="speakingData" class="speaking-section">
              <p class="form-desc">请通过 Web Speech 录音识别作答，识别文字仅供查看，如有误请重新录音。全部录完后统一提交，由 AI 综合评价文本表达，不进行声学发音评分。</p>

              <div
                v-for="(p, idx) in speakingData.prompts || []"
                :key="p.promptId"
                class="speaking-item"
              >
                <div class="speaking-prompt">
                  <span class="q-no">{{ String(idx + 1).padStart(2, '0') }}</span>
                  <span class="prompt-text">{{ p.text }}</span>
                </div>
                <div class="speaking-actions">
                  <button
                    v-if="sttSupported && speakingRecording !== idx"
                    class="record-btn"
                    @click="startRecording(idx)"
                    :disabled="speechListening || submitting"
                  >
                    🎙️ {{ speakingDrafts[idx] ? '重新录音' : '开始录音' }}
                  </button>
                  <button v-else-if="speakingRecording === idx" class="record-btn recording" @click="stopRecording(idx)">
                    ⏹ 停止录音
                  </button>
                </div>
                <div class="speaking-transcript" role="status" aria-live="polite">
                  <span class="meeko-eyebrow">识别文字</span>
                  <p v-if="speakingDrafts[idx]" class="recognized-text">{{ speakingDrafts[idx] }}</p>
                  <p v-else class="form-desc">开始录音后，识别出的文字会显示在这里</p>
                </div>
              </div>
              <p v-if="speechError" role="alert">{{ speechError }}</p>
            </div>

            <div class="form-actions">
              <button type="button" class="meeko-link" :disabled="submitting || speechListening" @click="testPhase = includeListening ? 'listening' : 'written'"
                >← 返回上一步</button
              >
              <button
                class="meeko-btn"
                :disabled="speechListening || speakingCompletedCount < (speakingData?.prompts?.length || 0) || submitting"
                @click="submitExam"
              >
                {{ submitting ? 'AI 正在综合测评...' : '提交并由 AI 测评 →' }}
              </button>
            </div>
          </div>
        </div>

        <!-- Step 3: 诊断结果 -->
        <div v-else-if="currentStep === 3" class="step-content animate-fade-up">
          <div class="result-card" v-if="profile">
            <div class="result-head">
              <span class="meeko-eyebrow">RESULT</span>
              <h3>您的学情画像</h3>
              <p>
                系统已根据您的{{
                  mode === 'upload' ? '资料' : mode === 'chat' ? '对话回答' : '测试结果'
                }}生成画像
              </p>
            </div>

            <div class="profile-grid">
              <div class="profile-item">
                <span class="label">考试类型</span>
                <span class="value">{{ profile.examType ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">目标分数</span>
                <span class="value">{{ profile.targetScore ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">词汇得分</span>
                <span class="value score">{{ profile.vocabularyScore ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">语法得分</span>
                <span class="value score">{{ profile.grammarScore ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">阅读得分</span>
                <span class="value score">{{ profile.readingScore ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">听力得分</span>
                <span v-if="mode === 'upload' || profile.listeningScore == null" class="value muted">
                  请通过训练提升分数
                </span>
                <span v-else class="value score">{{ profile.listeningScore }}</span>
              </div>
              <div class="profile-item">
                <span class="label">写作得分</span>
                <span class="value score">{{ profile.writingScore ?? '-' }}</span>
              </div>
              <div class="profile-item">
                <span class="label">口语得分</span>
                <span v-if="mode === 'upload' || profile.speakingScore == null" class="value muted">
                  请通过训练提升分数
                </span>
                <span v-else class="value score">{{ profile.speakingScore }}</span>
              </div>
              <div class="profile-item full">
                <span class="label">优势项</span>
                <div class="value">
                  <span v-for="s in strengths" :key="s" class="strength-tag">{{ s }}</span>
                  <span v-if="!strengths.length" class="muted">暂无</span>
                </div>
              </div>
              <div class="profile-item full">
                <span class="label">薄弱项</span>
                <div class="value">
                  <span v-for="w in weaknesses" :key="w" class="weakness-tag">{{ w }}</span>
                  <span v-if="!weaknesses.length" class="muted">暂无</span>
                </div>
              </div>
            </div>

            <div class="form-actions">
              <a class="meeko-link" @click="resetDiagnosis">← 重新诊断</a>
              <a class="meeko-btn" @click="$router.push('/plan/overview')">查看学习计划 →</a>
            </div>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { useAuth } from '@/composables/useAuth'
import { diagnosisAPI } from '@/api/modules/diagnosis'
import { ElMessage } from 'element-plus'
import { useSpeech } from '@/composables/useSpeech'

const router = useRouter()
const userStore = useStudentStore()
const { openLogin } = useAuth()

const stepLabels = ref(['选择方式', '提供信息', '查看结果'])
const currentStep = ref(0)
const mode = ref('') // 'upload' | 'exam'
const testPhase = ref('written') // 'written' | 'listening' | 'speaking'
const submitting = ref(false)
const isDragging = ref(false)
const fileInputRef = ref(null)
const uploadFile = ref(null)
const profile = ref(null)
const questions = ref([])
const answers = reactive({})
const testId = ref('')

// 对话式诊断
const chatMessages = ref([])
const chatInput = ref('')
const chatSessionId = ref('')
const chatLoading = ref(false)
const chatProgress = ref(0)
const chatCompleted = ref(false)
const chatMessageRef = ref(null)

// 听力相关
const includeListening = ref(false)
const listeningData = ref(null) // { audioUrl, audioTitle, questions }
const listeningAnswers = reactive({})
const listeningPlaying = ref(false)
const audioRef = ref(null)

// 口语相关
const includeSpeaking = ref(false)
const speakingData = ref(null) // { prompts: [{promptId, text}] }
const speakingRecording = ref(-1) // 当前正在录音的 promptId
const { sttSupported, listening: speechListening, speechError, startListening, stopListening } = useSpeech({ lang: 'en-US', allowTextFallback: false })
const speakingDrafts = reactive({})
let speakingSession = 0
watch(speechListening, (value) => { if (!value) speakingRecording.value = -1 })

const uploadForm = reactive({
  examType: '',
  targetScore: null,
  description: ''
})

const examForm = reactive({
  examType: 'PRIMARY',
  questionCount: 25
})

const weaknesses = computed(() => {
  if (!profile.value?.weaknesses || profile.value.weaknesses === 'null') return []
  try {
    const v = JSON.parse(profile.value.weaknesses)
    return Array.isArray(v) ? v : []
  } catch {
    return []
  }
})

const strengths = computed(() => {
  if (!profile.value?.strengths || profile.value.strengths === 'null') return []
  try {
    const v = JSON.parse(profile.value.strengths)
    return Array.isArray(v) ? v : []
  } catch {
    return []
  }
})

const answeredCount = computed(() => {
  return questions.value.filter((q) => {
    const ans = answers[q.questionId]
    return ans !== undefined && ans !== null && ans !== ''
  }).length
})

const listeningAnsweredCount = computed(() => {
  if (!listeningData.value?.questions) return 0
  return listeningData.value.questions.filter((q) => {
    const ans = listeningAnswers[q.questionId]
    return ans !== undefined && ans !== null && ans !== ''
  }).length
})

const speakingCompletedCount = computed(() => {
  return (speakingData.value?.prompts || []).filter((_, idx) => speakingDrafts[idx]?.trim()).length
})

const formatSize = (bytes) => {
  if (!bytes) return ''
  if (bytes < 1024) return bytes + 'B'
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + 'KB'
  return (bytes / 1048576).toFixed(1) + 'MB'
}

// ===== Step 选择 =====
const goUpload = () => {
  mode.value = 'upload'
  currentStep.value = 1
}

const goExam = () => {
  mode.value = 'exam'
  currentStep.value = 1
}

// ===== 文件上传 =====
const onFileSelected = (e) => {
  const file = e.target.files?.[0]
  if (file) uploadFile.value = file
  e.target.value = ''
}

const onDrop = (e) => {
  isDragging.value = false
  const file = e.dataTransfer.files?.[0]
  if (file) uploadFile.value = file
}

// ===== 提交上传诊断 =====
const submitUpload = async () => {
  if (!uploadFile.value && !uploadForm.description) return

  submitting.value = true
  try {
    const formData = new FormData()
    formData.append('studentId', userStore.getUserId)
    if (uploadFile.value) formData.append('file', uploadFile.value)
    if (uploadForm.description) formData.append('description', uploadForm.description)
    if (uploadForm.examType) formData.append('examType', uploadForm.examType)
    if (uploadForm.targetScore) formData.append('targetScore', uploadForm.targetScore)

    const res = await diagnosisAPI.diagnoseByFile(formData)
    profile.value = res
    currentStep.value = 3
    ElMessage.success('诊断完成')
  } catch (error) {
    console.error('诊断失败:', error)
  } finally {
    submitting.value = false
  }
}

// ===== 试卷测试 =====
const startExam = async () => {
  if (!examForm.examType || submitting.value) return

  submitting.value = true
  try {
    const res = await diagnosisAPI.getExam({
      studentId: userStore.getUserId,
      examType: examForm.examType,
      questionCount: examForm.questionCount || 25
    })

    questions.value = res || []
    if (questions.value.length && questions.value[0].testId) {
      testId.value = questions.value[0].testId
    }

    // 如果勾选了听力，预加载听力题目
    if (includeListening.value) {
      try {
        listeningData.value = await diagnosisAPI.generateListening({ examType: examForm.examType, testId: testId.value })
      } catch (e) {
        throw new Error('听力材料加载失败，请重新开始测试：' + e.message, { cause: e })
      }
    }

    // 如果勾选了口语，预加载口语题目
    if (includeSpeaking.value) {
      try {
        speakingData.value = await diagnosisAPI.generateSpeaking({ examType: examForm.examType, testId: testId.value })
      } catch (e) {
        throw new Error('口语题目加载失败，请重新开始测试：' + e.message, { cause: e })
      }
    }

    testPhase.value = 'written'
    currentStep.value = 2
  } catch (error) {
    ElMessage.error(error.message || '获取题目失败')
  } finally {
    submitting.value = false
  }
}

const goToNextPhase = () => {
  if (testPhase.value === 'written') {
    if (includeListening.value) {
      testPhase.value = 'listening'
    } else if (includeSpeaking.value) {
      testPhase.value = 'speaking'
    } else {
      submitExam()
    }
  } else if (testPhase.value === 'listening') {
    if (includeSpeaking.value) {
      testPhase.value = 'speaking'
    } else {
      submitExam()
    }
  }
}

const submitExam = async () => {
  if (submitting.value || speechListening.value) return
  if (answeredCount.value < questions.value.length
    || (includeListening.value && listeningAnsweredCount.value < (listeningData.value?.questions?.length || 0))
    || (includeSpeaking.value && speakingCompletedCount.value < (speakingData.value?.prompts?.length || 0))) {
    ElMessage.error('请完成全部测试作答和口语录音后再提交')
    return
  }
  speakingSession++
  submitting.value = true
  try {
    const answerList = questions.value.map((q) => ({
      questionId: q.questionId,
      studentAnswer: answers[q.questionId]
    }))

    const payload = {
      studentId: userStore.getUserId,
      testId: testId.value,
      examType: examForm.examType,
      answers: answerList
    }

    // 附带听力答案
    if (includeListening.value && listeningData.value?.questions) {
      payload.listeningAnswers = listeningData.value.questions.map((q) => ({
        questionId: q.questionId,
        studentAnswer: listeningAnswers[q.questionId] || ''
      }))
    }

    // 只提交 Web Speech 识别文本，整份测试提交后由服务端统一测评。
    if (includeSpeaking.value) {
      payload.speakingAnswers = (speakingData.value?.prompts || []).map((prompt, idx) => ({
        promptId: prompt.promptId,
        recognizedText: speakingDrafts[idx].trim()
      }))
    }

    const res = await diagnosisAPI.submitTest(payload)

    profile.value = res
    currentStep.value = 3
    ElMessage.success('测试完成,诊断结果已生成')
  } catch (error) {
    console.error('提交测试失败:', error)
    ElMessage.error(error.message || '测评暂不可用，作答已保留，请稍后重新提交')
  } finally {
    submitting.value = false
  }
}

// ===== 口语录音 =====
const startRecording = (idx) => {
  if (!sttSupported || speechListening.value || submitting.value || !speakingData.value?.prompts?.[idx]) return
  const session = ++speakingSession
  speakingDrafts[idx] = ''
  speakingRecording.value = idx
  startListening((transcript) => {
    if (session === speakingSession) speakingDrafts[idx] = transcript
  })
  if (!speechListening.value) speakingRecording.value = -1
}

const stopRecording = () => {
  stopListening()
  speakingRecording.value = -1
}

// ===== 对话式诊断 =====
const goChat = () => {
  mode.value = 'chat'
  currentStep.value = 1
  chatMessages.value = []
  chatInput.value = ''
  chatSessionId.value = ''
  chatProgress.value = 0
  chatCompleted.value = false
  startChatDiagnosis()
}

const startChatDiagnosis = async () => {
  chatLoading.value = true
  try {
    const res = await diagnosisAPI.startChatDiagnosis(userStore.getUserId)
    chatSessionId.value = res.sessionId || ''
    if (res.content) {
      chatMessages.value.push({ role: 'assistant', content: res.content })
    }
    chatProgress.value = res.diagnosisFlow?.progress ?? 0
  } catch (e) {
    console.error('开始诊断失败:', e)
    ElMessage.error('开始诊断失败')
  } finally {
    chatLoading.value = false
    scrollChatToBottom()
  }
}

const sendChatAnswer = async () => {
  const content = chatInput.value.trim()
  if (!content || chatLoading.value || chatCompleted.value) return
  chatMessages.value.push({ role: 'user', content })
  chatInput.value = ''
  chatLoading.value = true
  try {
    const res = await diagnosisAPI.answerChatDiagnosis({
      studentId: userStore.getUserId,
      sessionId: chatSessionId.value,
      content
    })
    if (res.content) {
      chatMessages.value.push({ role: 'assistant', content: res.content })
    }
    chatProgress.value = res.diagnosisFlow?.progress ?? chatProgress.value
    chatCompleted.value = !!res.diagnosisFlow?.isCompleted
  } catch (e) {
    console.error('回答失败:', e)
    chatMessages.value.push({ role: 'assistant', content: '抱歉，我遇到了一些问题，请再试一次。' })
  } finally {
    chatLoading.value = false
    scrollChatToBottom()
  }
}

const viewChatResult = async () => {
  try {
    profile.value = await diagnosisAPI.getProfile(userStore.getUserId)
    currentStep.value = 3
  } catch (e) {
    console.error('获取画像失败:', e)
    ElMessage.error('获取画像失败')
  }
}

const scrollChatToBottom = () => {
  nextTick(() => {
    if (chatMessageRef.value) {
      chatMessageRef.value.scrollTop = chatMessageRef.value.scrollHeight
    }
  })
}

const resetDiagnosis = () => {
  speakingSession++
  stopListening()
  Object.keys(speakingDrafts).forEach((key) => delete speakingDrafts[key])
  currentStep.value = 0
  mode.value = ''
  testPhase.value = 'written'
  uploadFile.value = null
  profile.value = null
  questions.value = []
  Object.keys(answers).forEach((k) => delete answers[k])
  includeListening.value = false
  includeSpeaking.value = false
  listeningData.value = null
  Object.keys(listeningAnswers).forEach((k) => delete listeningAnswers[k])
  speakingData.value = null
  speakingRecording.value = -1
  uploadForm.examType = ''
  uploadForm.targetScore = null
  uploadForm.description = ''
  chatMessages.value = []
  chatInput.value = ''
  chatSessionId.value = ''
  chatProgress.value = 0
  chatCompleted.value = false
}
</script>

<style scoped lang="scss">
.diagnosis-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.page-wrap {
  max-width: 1000px;
  margin: 0 auto;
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

/* 空状态 */
.empty-state {
  text-align: center;
  padding: 80px 20px;

  h3 {
    font-size: var(--fs-h4);
    color: var(--text-1);
    margin: 0 0 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  p {
    color: var(--text-3);
    margin-bottom: 32px;
    font-size: var(--fs-body);
  }
}

/* 步骤指示器 */
.steps-indicator {
  display: flex;
  gap: 48px;
  margin-bottom: 56px;
  padding-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
}

.step-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: var(--fs-small);
  color: var(--text-3);
  transition: var(--transition);

  .step-no {
    font-variant-numeric: tabular-nums;
    font-weight: var(--fw-medium);
    letter-spacing: var(--tracking-tight);
  }

  &.active {
    color: var(--text-1);
    font-weight: var(--fw-bold);

    .step-no {
      color: var(--text-1);
    }
  }

  &.done {
    color: var(--text-3);

    .step-no::after {
      content: ' ✓';
      color: var(--success);
    }
  }
}

/* Step 内容 */
.step-content {
  animation: fadeInUp 0.4s ease;
}

/* 选择诊断方式 - 卡片 */
.choice-list {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}

.choice-card {
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  padding: 36px 28px;
  cursor: pointer;
  transition: var(--transition);
  background: var(--bg-page);

  &:hover {
    border-color: var(--text-1);

    .meeko-link {
      text-decoration: underline;
      text-underline-offset: 3px;
    }
  }

  .meeko-num {
    display: block;
    margin-bottom: 24px;
    color: var(--text-3);
    font-size: var(--fs-small);
  }

  h3 {
    font-size: 22px;
    color: var(--text-1);
    margin: 0 0 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  p {
    color: var(--text-3);
    font-size: var(--fs-small);
    line-height: 1.65;
    margin: 0 0 24px;
  }
}

/* 表单卡片 */
.form-card,
.exam-card,
.result-card {
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  padding: 36px 32px;
  background: var(--bg-page);

  h3 {
    font-size: 22px;
    color: var(--text-1);
    margin: 0 0 8px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  .form-desc {
    color: var(--text-3);
    font-size: var(--fs-small);
    margin: 0 0 28px;
  }
}

.diagnosis-retention-hint {
  margin: 0 0 20px;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.6;
}

.chat-card > .diagnosis-retention-hint {
  margin: 12px 28px 0;
}

/* 上传区域 */
.upload-area {
  border: 2px dashed var(--border-light);
  border-radius: var(--radius-sm);
  padding: 40px 20px;
  text-align: center;
  cursor: pointer;
  transition: var(--transition);
  margin-bottom: 28px;

  &:hover,
  &.dragging {
    border-color: var(--text-1);
    background: var(--bg-hover);
  }

  .upload-placeholder {
    .upload-icon {
      display: block;
      font-size: 32px;
      color: var(--text-3);
      line-height: 1;
      margin-bottom: 12px;
    }

    p {
      color: var(--text-1);
      font-size: var(--fs-small);
      margin: 0 0 6px;
    }

    .upload-hint {
      color: var(--text-3);
      font-size: var(--fs-link);
    }
  }

  .upload-file {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 14px;

    .file-name {
      color: var(--text-1);
      font-size: var(--fs-small);
      font-weight: var(--fw-medium);
    }

    .file-size {
      color: var(--text-3);
      font-size: var(--fs-link);
    }

    .remove-link {
      color: var(--danger);
      font-size: var(--fs-link);
      text-decoration: underline;
      text-underline-offset: 3px;
    }
  }
}

/* 表单字段 */
.form-row {
  margin-bottom: 20px;

  label {
    display: block;
    font-size: var(--fs-small);
    color: var(--text-2);
    font-weight: var(--fw-medium);
    margin-bottom: 8px;
  }

  .form-input,
  .form-select,
  .form-textarea {
    width: 100%;
    padding: 10px 14px;
    border: 1px solid var(--border-light);
    border-radius: var(--radius-sm);
    background: var(--bg-page);
    font-size: var(--fs-small);
    color: var(--text-1);
    transition: var(--transition);
    font-family: inherit;

    &::placeholder {
      color: var(--text-3);
    }

    &:focus {
      outline: none;
      border-color: var(--text-1);
    }
  }

  .form-textarea {
    resize: vertical;
    line-height: 1.6;
  }
}

/* 表单按钮组 */
.form-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 32px;
  padding-top: 24px;
  border-top: 1px solid var(--border-light);

  .meeko-btn.disabled {
    opacity: 0.4;
    pointer-events: none;
    cursor: not-allowed;
  }
}

/* 试卷测试 */
.exam-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 28px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border-light);

  h3 {
    margin: 0;
  }

  .exam-progress {
    font-size: var(--fs-small);
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
    letter-spacing: var(--tracking-tight);
  }
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 32px;
}

.question-item {
  .question-stem {
    display: flex;
    gap: 12px;
    margin-bottom: 16px;

    .q-no {
      flex-shrink: 0;
      color: var(--text-3);
      font-size: var(--fs-small);
      font-weight: var(--fw-medium);
      font-variant-numeric: tabular-nums;
      letter-spacing: var(--tracking-tight);
    }

    span:last-child {
      color: var(--text-1);
      font-size: var(--fs-body);
      line-height: 1.6;
    }
  }
}

.question-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-left: 32px;
}

.option-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: var(--transition);

  input[type='radio'] {
    margin-top: 3px;
    accent-color: var(--text-1);
  }

  .opt-letter {
    font-weight: var(--fw-bold);
    color: var(--text-1);
    font-size: var(--fs-small);
  }

  .opt-text {
    color: var(--text-2);
    font-size: var(--fs-small);
    line-height: 1.55;
  }

  &:hover {
    border-color: var(--text-3);
  }

  &.selected {
    border-color: var(--text-1);
    background: var(--bg-hover);
  }
}

.fill-input {
  padding-left: 32px;
}

.fill-text-input {
  width: 100%;
  padding: 12px 14px;
  font-size: 14px;
  color: var(--text-1);
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  background: #fff;
  outline: none;
  font-family: inherit;
  transition: var(--transition);

  &:focus {
    border-color: var(--text-1);
  }

  &::placeholder {
    color: var(--text-3);
  }
}

/* 诊断结果 */
.result-head {
  margin-bottom: 32px;

  .meeko-eyebrow {
    display: block;
    margin-bottom: 8px;
  }

  h3 {
    margin: 0 0 6px;
  }

  p {
    color: var(--text-3);
    font-size: var(--fs-small);
    margin: 0;
  }
}

.profile-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 0;
  border-top: 1px solid var(--border-light);
  margin-bottom: 32px;
}

.profile-item {
  padding: 20px 0;
  border-bottom: 1px solid var(--border-light);
  border-right: 1px solid var(--border-light);
  padding-right: 24px;
  padding-left: 24px;

  &:nth-child(2n) {
    border-right: none;
  }

  &.full {
    grid-column: span 2;
    border-right: none;
  }

  .label {
    display: block;
    font-size: var(--fs-link);
    color: var(--text-3);
    margin-bottom: 8px;
    letter-spacing: var(--tracking-tight);
  }

  .value {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    align-items: center;
    color: var(--text-1);
    font-size: var(--fs-body);
    font-weight: var(--fw-medium);
  }

  .muted {
    color: var(--text-3);
    font-weight: var(--fw-regular);
  }
}

.weakness-tag {
  display: inline-flex;
  padding: 4px 12px;
  background: rgba(185, 28, 28, 0.08);
  color: var(--danger);
  border-radius: var(--radius-sm);
  font-size: var(--fs-link);
  font-weight: var(--fw-medium);
  letter-spacing: var(--tracking-tight);
}

.strength-tag {
  display: inline-flex;
  padding: 4px 12px;
  background: rgba(22, 163, 74, 0.08);
  color: var(--success);
  border-radius: var(--radius-sm);
  font-size: var(--fs-link);
  font-weight: var(--fw-medium);
  letter-spacing: var(--tracking-tight);
}

.value.score {
  font-size: 18px;
  font-weight: var(--fw-bold);
  font-variant-numeric: tabular-nums;
}

/* 响应式 */
@media (max-width: 768px) {
  .choice-list {
    grid-template-columns: 1fr;
  }

  .profile-grid {
    grid-template-columns: 1fr;
  }

  .profile-item {
    border-right: none !important;

    &.full {
      grid-column: auto;
    }
  }

  .steps-indicator {
    gap: 20px;
    flex-wrap: wrap;
  }
}

/* 阶段指示器 */
.phase-indicator {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 32px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border-light);
}

.phase-item {
  font-size: var(--fs-small);
  color: var(--text-3);
  font-weight: var(--fw-medium);
  transition: var(--transition);

  &.active {
    color: var(--text-1);
    font-weight: var(--fw-bold);
  }

  &.done {
    color: var(--success);
  }

  &.done::after {
    content: ' ✓';
  }
}

.phase-arrow {
  color: var(--text-4);
  font-size: 13px;
}

/* Checkbox */
.checkbox-label {
  display: flex !important;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  font-weight: var(--fw-regular) !important;

  input[type='checkbox'] {
    width: 16px;
    height: 16px;
    accent-color: var(--text-1);
    cursor: pointer;
  }

  span {
    font-size: var(--fs-small);
    color: var(--text-2);
  }
}

/* 听力部分 */
.audio-player {
  margin-bottom: 28px;
  padding: 20px;
  border: 1px solid var(--border-light);
}

.audio-info {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.audio-icon {
  font-size: 20px;
}

.audio-title {
  font-size: var(--fs-small);
  color: var(--text-1);
  font-weight: var(--fw-medium);
}

.audio-element {
  width: 100%;
  height: 40px;
  border-radius: 0;
}

.audio-unavailable {
  color: var(--text-3);
  font-size: var(--fs-small);
  margin: 0;
}

/* 口语部分 */
.speaking-section {
  .form-desc {
    color: var(--text-3);
    font-size: var(--fs-small);
    margin: 0 0 24px;
  }
}

.speaking-item {
  margin-bottom: 24px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--border-light);

  &:last-child {
    border-bottom: none;
    margin-bottom: 0;
  }
}

.speaking-prompt {
  display: flex;
  gap: 12px;
  margin-bottom: 14px;
  align-items: flex-start;

  .prompt-text {
    font-size: 16px;
    color: var(--text-1);
    line-height: 1.6;
    font-style: italic;
  }
}

.speaking-actions {
  padding-left: 32px;
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.record-btn {
  padding: 10px 20px;
  border: 1px solid var(--text-1);
  background: var(--text-1);
  color: #fff;
  font-size: 14px;
  font-family: inherit;
  cursor: pointer;
  transition: var(--transition);

  &:hover:not(:disabled) {
    opacity: 0.85;
  }

  &:disabled {
    opacity: 0.4;
    cursor: not-allowed;
  }

  &.recording {
    background: #d90429;
    border-color: #d90429;
    animation: pulse-rec 1.5s infinite;
  }
}

@keyframes pulse-rec {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.7;
  }
}

.speaking-transcript {
  margin: 16px 0 16px 32px;
  padding: 16px;
  border: 1px solid var(--border-light);

  .form-desc {
    margin: 12px 0 0;
  }
}

.recognized-text {
  margin: 12px 0 0;
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.8;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

/* 对话式诊断 */
.chat-card {
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  display: flex;
  flex-direction: column;
  height: 560px;
  overflow: hidden;
}

.chat-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 24px 28px;
  border-bottom: 1px solid var(--border-light);

  h3 {
    margin: 0;
    font-size: 22px;
    color: var(--text-1);
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  .chat-progress {
    font-size: var(--fs-small);
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
  }
}

.chat-progress-bar {
  height: 3px;
  background: #eee;
}

.chat-progress-fill {
  height: 100%;
  background: var(--text-1);
  transition: width 0.4s ease;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 24px 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.chat-msg {
  display: flex;
  flex-direction: column;
  align-items: flex-start;

  &.user {
    align-items: flex-end;

    .chat-bubble {
      background: var(--text-1);
      color: #fff;
    }
  }

  .chat-bubble {
    max-width: 78%;
    padding: 12px 16px;
    border-radius: var(--radius-sm);
    background: var(--bg-hover);
    color: var(--text-1);
    font-size: var(--fs-small);
    line-height: 1.6;
    white-space: pre-wrap;
    word-break: break-word;
  }
}

.chat-input-row {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 16px 20px;
  border-top: 1px solid var(--border-light);

  .chat-text-input {
    flex: 1;
    padding: 10px 14px;
    border: 1px solid var(--border-light);
    border-radius: var(--radius-sm);
    background: var(--bg-page);
    font-size: var(--fs-small);
    color: var(--text-1);
    font-family: inherit;
    outline: none;
    transition: var(--transition);

    &::placeholder {
      color: var(--text-3);
    }
    &:focus {
      border-color: var(--text-1);
    }
  }

  .meeko-btn.disabled {
    opacity: 0.4;
    pointer-events: none;
    cursor: not-allowed;
  }
}

.chat-actions {
  padding: 16px 28px 24px;
  border-top: 1px solid var(--border-light);
  margin-top: 0;
}
</style>
