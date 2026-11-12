<template>
  <div class="plan-overview">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">PLAN BUILDER</span>
        <h1>学习计划</h1>
        <p>选择分类,拖拽模块到右侧时间轴,生成今日学习计划</p>
      </div>

      <!-- 未登录状态 -->
      <div v-if="!userStore.isLoggedIn" class="empty-state">
        <h3>登录后使用计划构建器</h3>
        <p>拖拽式构建专属学习计划</p>
        <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
      </div>

      <!-- 已登录 - 拖拽构建器 -->
      <template v-else>
        <!-- 学情档案 -->
        <section class="profile-section animate-fade-up" v-if="profileLoaded">
          <div class="profile-head">
            <span class="meeko-eyebrow">STUDENT PROFILE</span>
            <a v-if="profile" class="meeko-link refresh-link" @click="loadProfile">刷新</a>
          </div>

          <div v-if="profile" class="profile-card">
            <div class="profile-info-row">
              <div class="info-item">
                <span class="info-label">考试类型</span>
                <span class="info-value">{{ examTypeLabel }}</span>
              </div>
              <div class="info-item">
                <span class="info-label">目标分数</span>
                <span class="info-value">{{ profile.targetScore ?? '-' }}</span>
              </div>
              <div class="info-item">
                <span class="info-label">截止日期</span>
                <span class="info-value">{{ profile.deadline || '-' }}</span>
              </div>
              <div class="info-item">
                <span class="info-label">上次诊断</span>
                <span class="info-value">{{ formatDiagnosedAt }}</span>
              </div>
            </div>

            <div class="score-grid">
              <div v-for="d in dimensions" :key="d.key" class="score-item">
                <div class="score-top">
                  <span class="score-name">{{ d.label }}</span>
                  <span class="score-meta">
                    <span class="score-value" :style="{ color: d.color }">{{
                      d.score == null ? '-' : d.score
                    }}</span>
                    <!-- 较上一次诊断快照的变化徽章 -->
                    <span
                      v-if="d.delta != null"
                      class="score-delta"
                      :class="d.delta > 0 ? 'up' : 'down'"
                      :title="'较上次诊断 ' + (d.delta > 0 ? '+' : '') + d.delta + ' 分'"
                      >{{ d.delta > 0 ? '↑' : '↓' }}{{ Math.abs(d.delta) }}</span
                    >
                  </span>
                </div>
                <div class="score-bar">
                  <div
                    class="score-fill"
                    :style="{ width: (d.score || 0) + '%', background: d.color }"
                  ></div>
                </div>
              </div>
            </div>

            <div v-if="weaknessList.length || strengthList.length" class="chip-rows">
              <div v-if="weaknessList.length" class="chip-row">
                <span class="chip-label">薄弱点</span>
                <span v-for="w in weaknessList" :key="w" class="chip chip-weak">{{ w }}</span>
              </div>
              <div v-if="strengthList.length" class="chip-row">
                <span class="chip-label">优势</span>
                <span v-for="s in strengthList" :key="s" class="chip chip-strong">{{ s }}</span>
              </div>
            </div>
          </div>

          <div v-else class="profile-empty">
            <p>尚未进行学情诊断，AI 将无法根据学情生成个性化计划</p>
            <router-link class="meeko-btn" to="/diagnosis">去学情诊断 →</router-link>
          </div>
        </section>

        <div class="builder-layout">
          <!-- 左侧: 分类 + 子模块 -->
          <div class="builder-left">
            <div class="category-tabs">
              <button
                v-for="cat in categories"
                :key="cat.key"
                class="cat-tab"
                :class="['category-' + cat.key, { active: activeCategory === cat.key }]"
                :aria-pressed="activeCategory === cat.key"
                @click="activeCategory = cat.key"
              >
                <span class="cat-icon">{{ cat.icon }}</span>
                <span class="cat-name">{{ cat.name }}</span>
                <span class="cat-count">{{ cat.modules.length }}</span>
              </button>
            </div>

            <div class="module-list">
              <div
                v-for="mod in currentModules"
                :key="mod.id"
                class="module-block"
                :class="'category-' + activeCategory"
                draggable="true"
                @dragstart="onDragStart($event, mod)"
                @dragend="onDragEnd"
              >
                <span class="mod-icon">{{ mod.icon }}</span>
                <div class="mod-info">
                  <span class="mod-name">{{ mod.name }}</span>
                  <span class="mod-desc">{{ mod.duration }}分钟 · {{ mod.difficulty }}</span>
                </div>
                <span class="mod-drag">⋮⋮</span>
              </div>
            </div>
          </div>

          <!-- 右侧: 时间轴计划表 -->
          <div class="builder-right">
            <div class="timeline-head">
              <div class="head-left">
                <h3>今日计划</h3>
                <span class="date-label">{{ today }}</span>
              </div>
              <a
                class="ai-generate-btn"
                @click="handleAIGenerate"
                :class="{ loading: aiGenerating }"
              >
                <span class="ai-icon">✨</span>
                <span>{{ aiGenerating ? 'AI 生成中...' : '智能根据学情生成' }}</span>
              </a>
            </div>

            <!-- AI 生成状态速罩 -->
            <div v-if="aiGenerating" class="timeline-loading">
              <div class="loading-pulse"></div>
              <p>AI 正在分析您的学情画像,生成个性化计划...</p>
            </div>

            <RecommendationEvidence v-if="planStore.currentPlan" :evidence="planStore.recommendationEvidence" label="已保存的下一轮安排与依据" />
            <div class="timeline-slots" ref="timelineRef">
              <div
                v-for="slot in timeSlots"
                :key="slot.id"
                class="time-slot"
                :class="{ 'drop-hover': dragOverSlot === slot.id }"
                @dragover.prevent="onDragOver($event, slot.id)"
                @dragleave="onDragLeave"
                @drop="onDrop($event, slot)"
              >
                <div class="slot-time">{{ slot.label }}</div>
                <div class="slot-content">
                  <div
                    v-for="(item, idx) in slot.items"
                    :key="item.moduleId"
                    class="scheduled-item"
                    :class="'category-' + item.category"
                    draggable="true"
                    @dragstart="onReorderStart($event, slot.id, idx)"
                    @dragend="onDragEnd"
                    @click="removeItem(slot.id, idx)"
                  >
                    <span class="sched-icon">{{
                      getModuleIcon(item.category, item.moduleId)
                    }}</span>
                    <span class="sched-name">{{ item.name }}</span>
                    <span class="sched-dur">{{ item.duration }}分</span>
                    <span class="sched-remove">×</span>
                  </div>
                  <div v-if="!slot.items.length" class="slot-empty">拖拽模块到这里</div>
                </div>
              </div>
            </div>

            <div class="timeline-footer">
              <div class="stats">
                <span>共 {{ totalTasks }} 项任务</span>
                <span class="dot">·</span>
                <span>预计 {{ totalDuration }} 分钟</span>
              </div>
              <a
                class="meeko-btn"
                @click="handleGenerate"
                :class="{ disabled: !totalTasks, 'btn-saved': planSaved }"
              >
                {{ planSaved ? '✓ 编辑学习计划' : '生成学习计划' }}
              </a>
            </div>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
// @ts-check
/** @typedef {import('@/types/learning').StudentProfile} StudentProfile */
import { ref, computed, onMounted } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { useAuth } from '@/composables/useAuth'
import { diagnosisAPI } from '@/api/modules/diagnosis'
import { ElMessage, ElMessageBox } from 'element-plus'
import RecommendationEvidence from '@/components/learning/RecommendationEvidence.vue'

const userStore = useStudentStore()
const planStore = usePlanStore()
const { openLogin } = useAuth()
const generating = ref(false)
const confirmingPlan = ref(false)
const timelineRef = ref(null)

// ==================== 学情档案 ====================
const profile = ref(/** @type {StudentProfile | null} */ (null))
const profileLoaded = ref(false)

const EXAM_TYPE_LABELS = {
  PRIMARY: '小学英语',
  JUNIOR: '初中英语',
  SENIOR: '高中英语',
  CET4: 'CET4',
  CET6: 'CET6',
  IELTS: '雅思',
  TOEFL: '托福'
}

const examTypeLabel = computed(() => {
  const t = profile.value?.examType
  return EXAM_TYPE_LABELS[t] || t || '-'
})

const formatDiagnosedAt = computed(() => {
  const t = profile.value?.diagnosedAt
  if (!t) return '-'
  try {
    return new Date(t.replace(' ', 'T')).toLocaleString('zh-CN', {
      year: 'numeric',
      month: 'numeric',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    })
  } catch {
    return t
  }
})

// 上一份诊断快照（时间序倒数第二份），用于计算六维"较上次"变化
const prevSnapshot = ref(/** @type {StudentProfile | null} */ (null))

const deltaOf = (current, before) => {
  if (current == null || before == null) return null
  const d = Math.round(Number(current) - Number(before))
  return Number.isFinite(d) && d !== 0 ? d : null
}

const dimensions = computed(() => {
  const p = /** @type {Partial<StudentProfile>} */ (profile.value || {})
  const prev = /** @type {Partial<StudentProfile>} */ (prevSnapshot.value || {})
  return [
    {
      key: 'vocab',
      label: '词汇',
      score: p.vocabularyScore,
      color: '#0e9384',
      delta: deltaOf(p.vocabularyScore, prev.vocabularyScore)
    },
    {
      key: 'grammar',
      label: '语法',
      score: p.grammarScore,
      color: '#d90429',
      delta: deltaOf(p.grammarScore, prev.grammarScore)
    },
    {
      key: 'reading',
      label: '阅读',
      score: p.readingScore,
      color: '#2557e0',
      delta: deltaOf(p.readingScore, prev.readingScore)
    },
    {
      key: 'listening',
      label: '听力',
      score: p.listeningScore,
      color: '#f07a00',
      delta: deltaOf(p.listeningScore, prev.listeningScore)
    },
    {
      key: 'writing',
      label: '写作',
      score: p.writingScore,
      color: '#8338ec',
      delta: deltaOf(p.writingScore, prev.writingScore)
    },
    {
      key: 'speaking',
      label: '口语',
      score: p.speakingScore,
      color: '#db2777',
      delta: deltaOf(p.speakingScore, prev.speakingScore)
    }
  ]
})

const parseJsonArray = (str) => {
  if (!str) return []
  try {
    return JSON.parse(str)
  } catch {
    return []
  }
}
const weaknessList = computed(() => parseJsonArray(profile.value?.weaknesses))
const strengthList = computed(() => parseJsonArray(profile.value?.strengths))

const loadProfile = async () => {
  try {
    const [data, history] = await Promise.all([
      diagnosisAPI.getProfile(userStore.getUserId),
      diagnosisAPI.getHistory(userStore.getUserId, 2).catch(() => [])
    ])
    profile.value = data || null
    // history 按时间倒序：[最新, 上一份]，取上一份做差值基准
    prevSnapshot.value = Array.isArray(history) && history.length >= 2 ? history[1] : null
  } catch (e) {
    console.error('加载学情失败:', e)
    profile.value = null
    prevSnapshot.value = null
  } finally {
    profileLoaded.value = true
  }
}

// 从 store 获取响应式状态
const timeSlots = computed(() => planStore.timeSlots)
const aiGenerating = computed(() => planStore.aiGenerating)
const planSaved = computed(() => planStore.planSaved)
const totalTasks = computed(() => planStore.totalTasks)
const totalDuration = computed(() => planStore.totalDuration)

const today = new Date().toLocaleDateString('zh-CN', { month: 'long', day: 'numeric' })

const categories = [
  {
    key: 'vocab',
    name: '词汇',
    icon: '📖',
    modules: [
      { id: 'v1', name: '核心词汇背诵', duration: 30, difficulty: '基础' },
      { id: 'v2', name: '词根词缀解析', duration: 20, difficulty: '中级' },
      { id: 'v3', name: '高频词听写', duration: 25, difficulty: '中级' },
      { id: 'v4', name: '同义词辨析', duration: 20, difficulty: '高级' }
    ]
  },
  {
    key: 'listen',
    name: '听力',
    icon: '🎧',
    modules: [
      { id: 'l1', name: 'Section 1 精听', duration: 25, difficulty: '基础' },
      { id: 'l2', name: 'Section 2 听写', duration: 30, difficulty: '中级' },
      { id: 'l3', name: '真题听力模拟', duration: 35, difficulty: '高级' },
      { id: 'l4', name: '听力笔记训练', duration: 20, difficulty: '中级' }
    ]
  },
  {
    key: 'speak',
    name: '口语',
    icon: '🗣️',
    modules: [
      { id: 's1', name: 'Part 1 日常对话', duration: 15, difficulty: '基础' },
      { id: 's2', name: 'Part 2 话题陈述', duration: 20, difficulty: '中级' },
      { id: 's3', name: '发音纠正练习', duration: 20, difficulty: '基础' },
      { id: 's4', name: '英语口语流利度', duration: 25, difficulty: '高级' }
    ]
  },
  {
    key: 'read',
    name: '阅读',
    icon: '📝',
    modules: [
      { id: 'r1', name: '精读 Passage', duration: 30, difficulty: '中级' },
      { id: 'r2', name: '快速阅读训练', duration: 20, difficulty: '中级' },
      { id: 'r3', name: '长难句解析', duration: 25, difficulty: '高级' },
      { id: 'r4', name: '阅读技巧总结', duration: 15, difficulty: '基础' }
    ]
  },
  {
    key: 'grammar',
    name: '语法',
    icon: '✍️',
    modules: [
      { id: 'g1', name: '虚拟语气', duration: 25, difficulty: '高级' },
      { id: 'g2', name: '时态综合', duration: 20, difficulty: '中级' },
      { id: 'g3', name: '从句分析', duration: 30, difficulty: '高级' },
      { id: 'g4', name: '基础语法填空', duration: 15, difficulty: '基础' }
    ]
  },
  {
    key: 'write',
    name: '写作',
    icon: '📊',
    modules: [
      { id: 'w1', name: '小作文模板', duration: 20, difficulty: '基础' },
      { id: 'w2', name: '大作文框架', duration: 30, difficulty: '中级' },
      { id: 'w3', name: '句式升级训练', duration: 25, difficulty: '高级' },
      { id: 'w4', name: '范文精读', duration: 20, difficulty: '中级' },
      { id: 'w5', name: '翻译训练', duration: 20, difficulty: '中级' }
    ]
  }
]

const activeCategory = ref('vocab')
const currentModules = computed(() => {
  const cat = categories.find((c) => c.key === activeCategory.value)
  return cat ? cat.modules : []
})

const dragItem = ref(/** @type {import('@/types/learning').PlanTask | null} */ (null))
const dragOverSlot = ref(null)
const reorderData = ref(/** @type {{ fromSlotId: string, fromIdx: number } | null} */ (null))

const getModuleIcon = (category, moduleId) => {
  const cat = categories.find((c) => c.key === category)
  return cat?.icon || '📌'
}

const onDragStart = (e, mod) => {
  dragItem.value = {
    category: activeCategory.value,
    moduleId: mod.id,
    name: mod.name,
    duration: mod.duration,
    difficulty: mod.difficulty
  }
  e.dataTransfer.effectAllowed = 'copy'
  e.dataTransfer.setData('text/plain', mod.id)
}

const onDragEnd = () => {
  dragItem.value = null
  dragOverSlot.value = null
  reorderData.value = null
}

const onDragOver = (e, slotId) => {
  e.preventDefault()
  dragOverSlot.value = slotId
}

const onDragLeave = () => {
  dragOverSlot.value = null
}

const onDrop = (e, slot) => {
  e.preventDefault()
  dragOverSlot.value = null

  if (reorderData.value) {
    const { fromSlotId, fromIdx } = reorderData.value
    const fromSlot = timeSlots.value.find((s) => s.id === fromSlotId)
    if (fromSlot && fromSlotId !== slot.id) {
      const [moved] = fromSlot.items.splice(fromIdx, 1)
      slot.items.push(moved)
      planStore.markModified()
    }
    reorderData.value = null
    return
  }

  if (dragItem.value) {
    slot.items.push({ ...dragItem.value })
    planStore.markModified()
  }
}

const onReorderStart = (e, slotId, idx) => {
  reorderData.value = { fromSlotId: slotId, fromIdx: idx }
  e.dataTransfer.effectAllowed = 'move'
}

const removeItem = (slotId, idx) => {
  const slot = timeSlots.value.find((s) => s.id === slotId)
  if (slot) slot.items.splice(idx, 1)
  planStore.markModified()
}

// 进入页面时加载今日计划 + 学情档案
onMounted(async () => {
  if (!userStore.isLoggedIn) return
  await planStore.loadTodayPlan(userStore.getUserId)
  loadProfile()
})

// AI智能生成学习计划
const handleAIGenerate = async () => {
  if (aiGenerating.value || confirmingPlan.value) return
  confirmingPlan.value = true
  try {
    await ElMessageBox.confirm('将根据最新学情生成并保存新计划，替换当前生效计划。是否继续？', '确认生成学习计划', { confirmButtonText: '生成并保存', cancelButtonText: '取消' })
  } catch { return } finally { confirmingPlan.value = false }
  try {
    await planStore.generateByAI(userStore.getUserId, profile.value?.examType)
    ElMessage.success('新计划已保存并生效，可查看任务依据与调整记录')
  } catch (error) {
    console.error(error)
    ElMessage.error(error instanceof Error ? error.message : '生成失败,请先进行学情诊断')
  }
}

// 保存调整后的学习计划
const handleGenerate = async () => {
  if (!totalTasks.value) {
    ElMessage.warning('请先拖拽添加学习任务')
    return
  }
  if (generating.value || confirmingPlan.value) return
  confirmingPlan.value = true
  try {
    await ElMessageBox.confirm('保存当前编排并替换生效计划？', '确认保存', { confirmButtonText: '保存', cancelButtonText: '取消' })
  } catch { return } finally { confirmingPlan.value = false }
  generating.value = true
  try {
    await planStore.savePlan(userStore.getUserId, profile.value?.examType)
    ElMessage.success('学习计划保存成功!')
  } catch (error) {
    console.error(error)
    ElMessage.error('保存失败,请重试')
  } finally {
    generating.value = false
  }
}
</script>

<style scoped lang="scss">
.plan-overview {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.page-wrap {
  max-width: 1400px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 40px;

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

// ==================== 学情档案 ====================
.profile-section {
  margin-bottom: 32px;
}

.profile-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;

  .meeko-eyebrow {
    display: block;
  }
}

.refresh-link {
  font-size: 13px;
}

.profile-card {
  border: 1px solid var(--border-light);
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.profile-info-row {
  display: flex;
  gap: 40px;
  flex-wrap: wrap;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.info-label {
  font-size: var(--fs-small);
  color: var(--text-3);
  letter-spacing: 0.04em;
}

.info-value {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}

.score-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px 32px;
}

.score-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.score-top {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.score-name {
  font-size: 13px;
  color: var(--text-3);
}

.score-value {
  font-size: 16px;
  font-weight: var(--fw-heavy);
  font-variant-numeric: tabular-nums;
}

/* 较上次诊断的变化徽章 */
.score-meta {
  display: inline-flex;
  align-items: baseline;
  gap: 5px;
}

.score-delta {
  font-size: 11px;
  font-weight: var(--fw-bold);
  font-variant-numeric: tabular-nums;
  padding: 0 5px;
  border-radius: 8px;

  &.up {
    color: #177a4c;
    background: rgba(34, 160, 107, 0.12);
  }
  &.down {
    color: #c53537;
    background: rgba(229, 72, 77, 0.1);
  }
}

.score-bar {
  height: 6px;
  background: var(--bg-page, #f5f5f5);
  overflow: hidden;
}

.score-fill {
  height: 100%;
  transition: width 0.4s ease;
}

.chip-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-top: 1px solid var(--border-light);
  padding-top: 16px;
}

.chip-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.chip-label {
  font-size: var(--fs-small);
  color: var(--text-3);
  min-width: 40px;
}

.chip {
  font-size: 13px;
  padding: 3px 10px;
}

.chip-weak {
  color: #d90429;
  border: 1px solid #d90429;
}

.chip-strong {
  color: #0e9384;
  border: 1px solid #0e9384;
}

.profile-empty {
  border: 1px dashed var(--border-light);
  padding: 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  p {
    margin: 0;
    font-size: var(--fs-body);
    color: var(--text-3);
  }
}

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

/* 构建器布局 */
.builder-layout {
  display: grid;
  grid-template-columns: 440px 1fr;
  gap: 56px;
  align-items: flex-start;
}

/* 分类按钮、模块和今日计划共用配色。 */
.category-vocab {
  --category-color: #15803d;
  --category-soft: #f0fdf4;
  --category-border: #bbf7d0;
}

.category-grammar {
  --category-color: #b91c1c;
  --category-soft: #fef2f2;
  --category-border: #fecaca;
}

.category-read {
  --category-color: #1d4ed8;
  --category-soft: #eff6ff;
  --category-border: #bfdbfe;
}

.category-listen {
  --category-color: #c2410c;
  --category-soft: #fff7ed;
  --category-border: #fed7aa;
}

.category-write {
  --category-color: #7e22ce;
  --category-soft: #faf5ff;
  --category-border: #e9d5ff;
}

.category-speak {
  --category-color: #be185d;
  --category-soft: #fdf2f8;
  --category-border: #fbcfe8;
}

.builder-left {
  min-width: 0;
  position: sticky;
  top: 80px;
}

.category-tabs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 24px;
}

.cat-tab {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 22px 8px;
  background: var(--category-soft, var(--bg-soft));
  color: var(--category-color, var(--text-2));
  border: 1px solid var(--category-border, var(--border-light));
  cursor: pointer;
  font-family: inherit;
  transition: var(--transition);

  &:hover {
    border-color: var(--category-color, var(--text-2));
  }

  &:focus-visible {
    outline: 2px solid var(--category-color, var(--text-2));
    outline-offset: 3px;
  }

  &.active {
    border-color: var(--category-color, var(--text-2));
    box-shadow: inset 0 0 0 1px var(--category-border, var(--border-light));
  }

  .cat-icon {
    font-size: 24px;
    line-height: 1;
  }

  .cat-name {
    font-size: 14px;
    font-weight: var(--fw-medium);
    letter-spacing: var(--tracking-tight);
  }

  .cat-count {
    font-size: 11px;
    padding: 2px 8px;
    border-radius: 10px;
    background: var(--bg-card);
    color: var(--category-color, var(--text-2));
  }
}

.module-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.module-block {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 20px 22px;
  background: var(--category-soft, var(--bg-card));
  border: 1px solid var(--category-border, var(--border-light));
  border-left: 4px solid var(--category-color, var(--border-light));
  cursor: grab;
  transition: var(--transition);
  user-select: none;

  &:hover {
    border-color: var(--category-color, var(--text-2));
    transform: translateX(4px);
  }

  &:active {
    cursor: grabbing;
  }

  .mod-icon {
    font-size: 26px;
    flex-shrink: 0;
  }

  .mod-info {
    flex: 1;
    min-width: 0;

    .mod-name {
      display: block;
      font-size: 16px;
      font-weight: var(--fw-medium);
      color: var(--text-1);
      margin-bottom: 6px;
    }

    .mod-desc {
      font-size: 13px;
      color: var(--text-2);
    }
  }

  .mod-drag {
    font-size: 18px;
    color: var(--text-4);
    letter-spacing: 2px;
  }
}

/* 右侧时间轴 */
.builder-right {
  min-width: 0;
  border-left: 1px solid var(--border-light);
  padding-left: 48px;
}

.timeline-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 32px;

  .head-left {
    display: flex;
    align-items: baseline;
    gap: 14px;
  }

  h3 {
    font-size: var(--fs-h3);
    color: var(--text-1);
    margin: 0;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  .date-label {
    font-size: var(--fs-link);
    color: var(--text-3);
  }
}

/* AI 生成按钮 */
.ai-generate-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 20px;
  background: var(--text-1);
  color: #fff;
  font-size: 14px;
  font-weight: var(--fw-medium);
  letter-spacing: var(--tracking-tight);
  cursor: pointer;
  transition: var(--transition);
  user-select: none;

  &:hover {
    opacity: 0.85;
  }

  &.loading {
    pointer-events: none;
    opacity: 0.7;
  }

  .ai-icon {
    font-size: 16px;
  }
}

/* AI 生成loading状态 */
.timeline-loading {
  position: absolute;
  inset: 0;
  background: rgba(255, 255, 255, 0.9);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  z-index: 10;

  p {
    font-size: 14px;
    color: var(--text-3);
    margin: 0;
  }

  .loading-pulse {
    width: 48px;
    height: 48px;
    border: 2px solid var(--border-light);
    border-top-color: var(--text-1);
    border-radius: 50%;
    animation: spin 0.8s linear infinite;
  }
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* 让builder-right相对定位以遮罩 */
.builder-right {
  position: relative;
}

.timeline-slots {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.time-slot {
  display: grid;
  grid-template-columns: 96px 1fr;
  gap: 28px;
  align-items: start;

  .slot-time {
    font-size: 16px;
    font-weight: var(--fw-medium);
    color: var(--text-1);
    padding-top: 12px;
    font-variant-numeric: tabular-nums;
  }

  .slot-content {
    min-height: 60px;
    border: 1px dashed var(--border-light);
    padding: 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;

    .slot-empty {
      padding: 16px;
      font-size: 14px;
      color: var(--text-4);
      text-align: center;
    }
  }

  &.drop-hover .slot-content {
    border-color: var(--text-1);
    background: var(--bg-soft);
  }
}

.scheduled-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 18px;
  background: var(--category-soft, var(--bg-card));
  color: var(--category-color, var(--text-2));
  border: 1px solid var(--category-border, var(--border-light));
  cursor: pointer;
  transition: var(--transition);

  &:hover {
    border-color: var(--category-color, var(--text-2));
    .sched-remove {
      opacity: 1;
    }
  }

  &:active {
    cursor: grabbing;
  }

  .sched-icon {
    font-size: 20px;
  }
  .sched-name {
    flex: 1;
    font-size: 15px;
    font-weight: var(--fw-medium);
  }
  .sched-dur {
    font-size: 13px;
    white-space: nowrap;
  }
  .sched-remove {
    opacity: 0;
    font-size: 18px;
    line-height: 1;
    transition: var(--transition);
    padding: 0 4px;
  }
}

.timeline-footer {
  margin-top: 40px;
  padding-top: 24px;
  border-top: 1px solid var(--border-light);
  display: flex;
  justify-content: space-between;
  align-items: center;

  .stats {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: var(--fs-link);
    color: var(--text-3);
    .dot {
      color: var(--text-4);
    }
  }

  .meeko-btn.disabled {
    opacity: 0.4;
    pointer-events: none;
  }

  .meeko-btn.btn-saved {
    background: transparent;
    color: var(--text-1);
    border: 1px solid var(--text-1);
  }
}

@media (max-width: 900px) {
  .builder-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .builder-left {
    position: static;
  }
  .builder-right {
    border-left: none;
    padding-left: 0;
    border-top: 1px solid var(--border-light);
    padding-top: 32px;
  }
}

@media (max-width: 600px) {
  .plan-overview {
    padding: 48px 16px;
  }

  .page-wrap {
    padding: 0;
  }

  .score-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 16px;
  }

  .timeline-head,
  .timeline-footer {
    flex-wrap: wrap;
    gap: 16px;
  }

  .time-slot {
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;

    .slot-time {
      padding-top: 0;
    }

    .slot-content {
      padding: 10px;
    }
  }

  .scheduled-item {
    padding: 12px;
    gap: 8px;

    .sched-name {
      min-width: 0;
      overflow-wrap: anywhere;
    }

    .sched-icon,
    .sched-dur,
    .sched-remove {
      flex-shrink: 0;
    }
  }
}
</style>
