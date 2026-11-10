<template>
  <div class="tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">LEARNING</span>
        <h1>学习中心</h1>
        <p>查看今日计划,选择学习模块,开始训练</p>
      </div>

      <!-- 未登录状态 -->
      <div v-if="!userStore.isLoggedIn" class="empty-state">
        <h3>登录后查看您的学习任务</h3>
        <p>AI 将根据学习计划为您安排每日任务</p>
        <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
      </div>

      <!-- 已登录状态 -->
      <template v-else>
        <!-- 到期复习提醒（C4：SM-2 到期词 + 到期错题） -->
        <div
          v-if="dueSummary && (dueSummary.dueWords > 0 || dueSummary.dueWrongQuestions > 0)"
          class="due-banner animate-fade-up"
        >
          <span class="due-icon">⏰</span>
          <span class="due-text">
            今日到期复习：<b>{{ dueSummary.dueWords }}</b> 个单词、<b>{{
              dueSummary.dueWrongQuestions
            }}</b>
            道错题——先消化它们，效果最好
          </span>
          <span class="due-links">
            <router-link v-if="dueSummary.dueWords > 0" to="/learning/vocabulary" class="due-link"
              >去复习单词 →</router-link
            >
            <router-link
              v-if="dueSummary.dueWrongQuestions > 0"
              to="/learning/wrong-questions"
              class="due-link"
              >去重练错题 →</router-link
            >
          </span>
        </div>

        <!-- 今日学习计划 -->
        <div class="today-plan animate-fade-up">
          <div class="section-head">
            <div class="section-title">
              <span class="meeko-eyebrow" style="margin-bottom: 0">TODAY</span>
              <h2 class="section-h2">今日学习计划</h2>
            </div>
            <a class="meeko-link" @click="$router.push('/plan/overview')">编辑计划 →</a>
          </div>

          <div v-if="todayTasks.length" class="plan-progress">
            <span>已完成 {{ planStore.completedCount }} / {{ planStore.totalTasks }} 项</span>
            <span class="dot">·</span>
            <span>累计 {{ planStore.completedDuration }} 分钟</span>
            <div class="progress-bar" role="progressbar">
              <div class="progress-fill" :style="{ width: progressPct + '%' }"></div>
            </div>
          </div>

          <div v-if="planLoading" class="plan-loading">加载中...</div>

          <template v-else-if="todayTasks.length">
            <!-- 未完成 -->
            <section v-if="pendingTasks.length" class="today-group">
              <div class="group-head">
                <span class="group-eyebrow">PENDING</span>
                <span class="group-count">{{ pendingTasks.length }} 项</span>
              </div>
              <div class="today-timeline">
                <div
                  v-for="item in pendingTasks"
                  :key="item.id"
                  class="today-item"
                  @click="goToCategory(item.category, item)"
                >
                  <button
                    type="button"
                    class="check"
                    @click.stop="toggleDone(item)"
                    :aria-label="'标记完成 ' + item.name"
                  >
                    <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true">
                      <rect
                        x="3"
                        y="3"
                        width="18"
                        height="18"
                        rx="4"
                        fill="none"
                        stroke="currentColor"
                        stroke-width="1.5"
                      />
                    </svg>
                  </button>
                  <span class="today-time">{{ item.time }}</span>
                  <span class="today-icon">{{ getCategoryIcon(item.category) }}</span>
                  <span class="today-name">{{ item.name }}<RecommendationEvidence :evidence="item.recommendationEvidence" /></span>
                  <span class="today-dur">{{ item.duration }}分</span>
                </div>
              </div>
            </section>

            <!-- 已完成 -->
            <section v-if="completedTasks.length" class="today-group">
              <div class="group-head">
                <span class="group-eyebrow group-eyebrow-done">COMPLETED</span>
                <span class="group-count">{{ completedTasks.length }} 项</span>
              </div>
              <div class="today-timeline">
                <div
                  v-for="item in completedTasks"
                  :key="item.id"
                  class="today-item today-item-done"
                  @click="goToCategory(item.category, item)"
                >
                  <button
                    type="button"
                    class="check check-done"
                    @click.stop="toggleDone(item)"
                    :aria-label="'取消完成 ' + item.name"
                  >
                    <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true">
                      <rect
                        x="3"
                        y="3"
                        width="18"
                        height="18"
                        rx="4"
                        fill="currentColor"
                        stroke="currentColor"
                        stroke-width="1.5"
                      />
                      <path
                        d="M8 12.5l2.5 2.5L16.5 9"
                        fill="none"
                        stroke="#fff"
                        stroke-width="2"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                      />
                    </svg>
                  </button>
                  <span class="today-time">{{ item.time }}</span>
                  <span class="today-icon">{{ getCategoryIcon(item.category) }}</span>
                  <span class="today-name">{{ item.name }}<RecommendationEvidence :evidence="item.recommendationEvidence" /></span>
                  <span class="today-dur">{{ item.duration }}分</span>
                </div>
              </div>
            </section>
          </template>

          <div v-else class="plan-empty">
            <p>暂无今日计划</p>
            <a class="meeko-link" @click="$router.push('/plan/overview')">去生成学习计划 →</a>
          </div>
        </div>

        <!-- 模块卡 - 极简文字列表式 -->
        <div class="module-list animate-fade-up" style="animation-delay: 0.15s">
          <div
            v-for="(m, i) in modules"
            :key="m.name"
            class="module-row"
            :style="{ animationDelay: 0.06 * i + 's' }"
            @click="goToModule(m.route)"
          >
            <div class="module-num">{{ String(i + 1).padStart(2, '0') }}</div>
            <div class="module-info">
              <h4>{{ m.name }}</h4>
              <p>{{ m.desc }}</p>
            </div>
            <div v-if="getModuleStat(m.category)" class="module-stat">
              <span class="stat-text"
                >今日 {{ getModuleStat(m.category).done }}/{{
                  getModuleStat(m.category).total
                }}
                项</span
              >
              <span
                class="stat-dot"
                :class="{
                  'stat-dot-done':
                    getModuleStat(m.category).done === getModuleStat(m.category).total
                }"
              ></span>
            </div>
            <span class="module-arrow">→</span>
          </div>

          <!-- 错题本入口卡：未解决数角标醒目提示 -->
          <div
            class="module-row"
            :style="{ animationDelay: 0.06 * modules.length + 's' }"
            @click="goToModule(wrongBookCard.route)"
          >
            <div class="module-num">{{ String(modules.length + 1).padStart(2, '0') }}</div>
            <div class="module-info">
              <h4>{{ wrongBookCard.name }}</h4>
              <p>{{ wrongBookCard.desc }}</p>
            </div>
            <div v-if="unresolvedWrong > 0" class="module-stat">
              <span class="stat-text wrong-badge">{{ unresolvedWrong }} 道待解决</span>
            </div>
            <span class="module-arrow">→</span>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import RecommendationEvidence from '@/components/learning/RecommendationEvidence.vue'
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { useAuth } from '@/composables/useAuth'
import { wrongQuestionsAPI } from '@/api/modules/wrongQuestions'

const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()
const { openLogin } = useAuth()
const planLoading = ref(false)
// 到期复习汇总（C4）：{dueWords, dueWrongQuestions}
const dueSummary = ref(null)
// 未解决错题数（错题本入口角标）
const unresolvedWrong = ref(0)

const modules = [
  { name: '背单词', desc: '高频词库 + 间隔重复', route: '/learning/vocabulary', category: 'vocab' },
  {
    name: '听力训练',
    desc: '听力材料 + TTS 播放',
    route: '/learning/listening',
    category: 'listen'
  },
  { name: '口语陪练', desc: 'AI 对话 + 发音评测', route: '/learning/speaking', category: 'speak' },
  { name: '阅读理解', desc: '阅读材料 + AI 出题', route: '/learning/reading', category: 'read' },
  {
    name: '语法专项',
    desc: '语法要点 + 专项练习',
    route: '/learning/grammar',
    category: 'grammar'
  },
  { name: '写作训练', desc: 'AI 批改 + 完成度评估', route: '/learning/writing', category: 'write' },
  {
    name: '翻译训练',
    desc: '中英互译 + AI 评估',
    route: '/learning/translation',
    category: 'write'
  }
]

// 错题本入口卡：带未解决角标（与模块卡同款式）
const wrongBookCard = {
  name: '错题本',
  desc: '错题留痕 · 同类题重练',
  route: '/learning/wrong-questions'
}

// 分类图标映射
const categoryIcons = {
  vocab: '📖',
  listen: '🎧',
  speak: '🗣️',
  read: '📝',
  grammar: '✍️',
  write: '📊',
  VOCABULARY: '📖',
  LISTENING: '🎧',
  SPEAKING: '🗣️',
  READING: '📝',
  GRAMMAR: '✍️',
  WRITING: '📊'
}

// 分类路由映射 - 所有分类都有对应的在线页面
const categoryRoutes = {
  vocab: '/learning/vocabulary',
  listen: '/learning/listening',
  speak: '/learning/speaking',
  read: '/learning/reading',
  grammar: '/learning/grammar',
  write: '/learning/writing'
}

// 从 planStore 提取今日任务（扁平化时间轴）并带入完成态
const todayTasks = computed(() => {
  const result = []
  planStore.timeSlots.forEach((slot) => {
    slot.items.forEach((item) => {
      const done = planStore.isItemCompleted(slot.id, item.moduleId)
      result.push({
        id: `${slot.id}-${item.moduleId}`,
        slotId: slot.id,
        moduleId: item.moduleId,
        time: slot.label,
        name: item.name,
        duration: item.duration,
        category: item.category,
        completed: done
      })
    })
  })
  return result
})

const pendingTasks = computed(() => todayTasks.value.filter((t) => !t.completed))
const completedTasks = computed(() => todayTasks.value.filter((t) => t.completed))

const progressPct = computed(() => {
  if (!planStore.totalTasks) return 0
  return Math.round((planStore.completedCount / planStore.totalTasks) * 100)
})

// 按模块聚合今日任务统计 { vocab: { total, done }, ... }
const moduleStats = computed(() => {
  const stats = {}
  todayTasks.value.forEach((t) => {
    if (!stats[t.category]) stats[t.category] = { total: 0, done: 0 }
    stats[t.category].total++
    if (t.completed) stats[t.category].done++
  })
  return stats
})

const getModuleStat = (category) => moduleStats.value[category] || null

const getCategoryIcon = (category) => categoryIcons[category] || '📌'

// 跳转到对应训练模块，携带 slot/moduleId/taskName 供训练页完成后回传勾选
const goToCategory = (category, item) => {
  // 翻译训练模块（写作分类下的 w5）跳转到翻译训练页
  if (item && item.moduleId === 'w5') {
    const q = {}
    if (item.slotId) q.slot = item.slotId
    if (item.moduleId) q.moduleId = item.moduleId
    if (item.name) q.taskName = item.name
    if (item.duration) q.duration = item.duration
    router.push({ path: '/learning/translation', query: q })
    return
  }
  const route = categoryRoutes[category]
  if (!route) return
  const query = {}
  if (item) {
    if (item.slotId) query.slot = item.slotId
    if (item.moduleId) query.moduleId = item.moduleId
    if (item.name) query.taskName = item.name
    if (item.duration) query.duration = item.duration
  }
  router.push({ path: route, query })
}

const toggleDone = (item) => {
  planStore.toggleItemComplete(item.slotId, item.moduleId)
}

onMounted(async () => {
  if (!userStore.isLoggedIn) return
  // 加载今日计划
  planLoading.value = true
  try {
    await planStore.loadTodayPlan(userStore.getUserId)
  } finally {
    planLoading.value = false
  }
  // 到期复习汇总（失败静默，不影响主体）
  try {
    dueSummary.value = await wrongQuestionsAPI.dueSummary()
  } catch (e) {
    console.error('加载到期复习汇总失败:', e)
  }
  try {
    const count = await wrongQuestionsAPI.unresolvedCount()
    unresolvedWrong.value = count?.count || 0
  } catch (e) {
    console.error('加载错题计数失败:', e)
  }
})

const goToModule = (route) => router.push(route)
</script>

<style scoped lang="scss">
.tasks-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

/* 到期复习提醒卡（C4） */
.due-banner {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  border: 1px solid rgba(240, 122, 0, 0.35);
  background: rgba(240, 122, 0, 0.07);
  padding: 14px 18px;
  margin-bottom: 20px;

  .due-icon {
    font-size: 20px;
  }
  .due-text {
    flex: 1;
    font-size: 14px;
    color: var(--text-1);
    b {
      color: #b45309;
      font-size: 16px;
    }
  }
  .due-links {
    display: flex;
    gap: 14px;
    .due-link {
      font-size: 13px;
      font-weight: 600;
      color: #2b6de5;
      text-decoration: underline;
      text-underline-offset: 3px;
    }
  }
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

/* 空状态 - 极简 */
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

/* 今日学习计划 */
.today-plan {
  margin-bottom: 80px;
}

/* 进度汇总 */
.plan-progress {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 0 24px;
  border-bottom: 1px solid var(--border-light);
  margin-bottom: 24px;
  font-size: var(--fs-link);
  color: var(--text-2);
  letter-spacing: var(--tracking-tight);
  font-variant-numeric: tabular-nums;
  font-weight: var(--fw-medium);
  flex-wrap: wrap;

  .dot {
    color: var(--text-4);
  }

  .progress-bar {
    flex: 1 1 100%;
    margin-top: 14px;
    height: 2px;
    background: var(--border-light);
    position: relative;
  }

  .progress-fill {
    height: 100%;
    background: var(--text-1);
    transition: width 0.4s ease;
  }
}

/* 分组标题 */
.today-group {
  margin-bottom: 40px;

  &:last-child {
    margin-bottom: 0;
  }
}

.group-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
  padding: 0 2px;
}

.group-eyebrow {
  font-size: 11px;
  letter-spacing: 0.18em;
  font-weight: var(--fw-heavy);
  color: var(--text-1);
}

.group-eyebrow-done {
  color: var(--text-3);
}

.group-count {
  font-size: var(--fs-small);
  color: var(--text-3);
  letter-spacing: var(--tracking-tight);
}

.today-timeline {
  border-top: 1px solid var(--border-light);
}

.today-item {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 0;
  border-bottom: 1px solid var(--border-light);
  cursor: pointer;
  transition: var(--transition);

  &:hover {
    .today-name {
      text-decoration: underline;
      text-underline-offset: 3px;
    }
    padding-left: 8px;
  }

  .check {
    flex-shrink: 0;
    width: 22px;
    height: 22px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: none;
    border: none;
    padding: 0;
    color: var(--text-3);
    cursor: pointer;
    transition: var(--transition);

    &:hover {
      color: var(--text-1);
      transform: scale(1.05);
    }
  }

  .check-done {
    color: var(--text-1);
  }

  .today-time {
    flex-shrink: 0;
    width: 60px;
    font-size: var(--fs-link);
    font-weight: var(--fw-medium);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
    letter-spacing: var(--tracking-tight);
  }

  .today-icon {
    flex-shrink: 0;
    font-size: 20px;
  }

  .today-name {
    flex: 1;
    font-size: 15px;
    color: var(--text-1);
    font-weight: var(--fw-medium);
    transition: var(--transition);
  }

  .today-dur {
    flex-shrink: 0;
    font-size: var(--fs-small);
    color: var(--text-3);
  }
}

.today-item-done {
  opacity: 0.55;

  &:hover {
    .today-name {
      text-decoration: line-through underline;
    }
  }

  .today-name {
    text-decoration: line-through;
    text-decoration-color: var(--text-3);
  }
  .today-time,
  .today-dur {
    color: var(--text-3);
  }
}

.plan-loading {
  padding: 32px 0;
  text-align: center;
  font-size: var(--fs-link);
  color: var(--text-3);
}

.plan-empty {
  padding: 32px 0;
  text-align: center;

  p {
    font-size: var(--fs-link);
    color: var(--text-3);
    margin-bottom: 12px;
  }
}

/* 模块卡 - 极简文字列表式 */
.module-list {
  border-top: 1px solid var(--border-light);
  margin-bottom: 80px;
}

.module-row {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 28px 0;
  border-bottom: 1px solid var(--border-light);
  cursor: pointer;
  transition: var(--transition);

  &:hover {
    .module-info h4 {
      text-decoration: underline;
      text-underline-offset: 3px;
    }
    .module-arrow {
      transform: translateX(4px);
      color: var(--primary);
    }
  }

  .module-num {
    flex-shrink: 0;
    font-size: var(--fs-link);
    font-weight: var(--fw-medium);
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
    width: 32px;
    letter-spacing: var(--tracking-tight);
  }

  .module-info {
    flex: 1;

    h4 {
      font-size: 22px;
      color: var(--text-1);
      margin: 0 0 6px;
      font-weight: var(--fw-heavy);
      letter-spacing: var(--tracking-tight);
      transition: var(--transition);
    }

    p {
      margin: 0;
      font-size: var(--fs-small);
      color: var(--text-3);
    }
  }

  .module-arrow {
    font-size: 20px;
    color: var(--text-1);
    transition: var(--transition);
    font-weight: var(--fw-medium);
  }

  .module-stat {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    gap: 8px;
    margin-right: 8px;

    .stat-text {
      font-size: var(--fs-small);
      color: var(--text-3);
      font-variant-numeric: tabular-nums;
      letter-spacing: var(--tracking-tight);

      // 错题本角标：有待解决错题时醒目
      &.wrong-badge {
        color: #c53537;
        font-weight: 600;
      }
    }

    .stat-dot {
      width: 6px;
      height: 6px;
      border-radius: 50%;
      background: var(--text-1);
      transition: var(--transition);
    }

    .stat-dot-done {
      background: transparent;
      border: 1px solid var(--text-3);
    }
  }
}

@media (max-width: 768px) {
  .section-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 16px;
  }
}
</style>
