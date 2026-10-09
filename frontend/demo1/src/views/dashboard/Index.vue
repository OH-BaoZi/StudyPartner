<template>
  <div class="home-page">
    <section v-if="userStore.isLoggedIn" class="study-dashboard">
      <div class="study-dashboard-inner">
        <div class="study-dashboard-head">
          <div>
            <span class="meeko-eyebrow">TODAY</span>
            <h1>今天学什么</h1>
            <p>{{ dashboardSummary }}</p>
          </div>
          <button class="meeko-btn" @click="goPrimaryAction">{{ primaryActionLabel }}</button>
        </div>

        <div v-if="dashboardErrors.length" class="dashboard-alert" role="alert">
          <span>部分学习数据加载失败：{{ dashboardErrors.join('、') }}</span>
          <button type="button" @click="loadDashboardData">重试</button>
        </div>

        <div class="study-grid">
          <section class="study-panel task-panel">
            <div class="panel-head">
              <h2>今日待完成任务</h2>
              <a class="meeko-link" @click="$router.push('/learning/tasks')">查看全部 →</a>
            </div>
            <div v-if="dataState.tasks === 'loading'" class="panel-status">正在加载今日任务...</div>
            <div v-else-if="dataState.tasks === 'error'" class="panel-status is-error">今日任务加载失败</div>
            <div v-else-if="todayTasks.length" class="dashboard-task-list">
              <div v-for="task in todayTasks" :key="task.key" class="dashboard-task">
                <span class="task-time">{{ task.time }}</span>
                <span class="task-name">{{ task.name }}</span>
                <span class="task-duration">{{ task.duration }} 分钟</span>
              </div>
            </div>
            <div v-else class="panel-empty">
              暂无今日任务，先完成学情诊断生成个性化计划。
            </div>
          </section>

          <section class="study-panel review-panel">
            <div class="panel-head"><h2>到期复习提醒</h2></div>
            <div v-if="dataState.review === 'loading'" class="panel-status">正在加载复习提醒...</div>
            <div v-else-if="dataState.review === 'error'" class="panel-status is-error">复习提醒加载失败</div>
            <div v-else class="review-counts">
              <button @click="$router.push('/learning/vocabulary')">
                <strong>{{ dueSummary?.dueWords || 0 }}</strong><span>个单词</span>
              </button>
              <button @click="$router.push('/learning/wrong-questions')">
                <strong>{{ dueSummary?.dueWrongQuestions || 0 }}</strong><span>道错题</span>
              </button>
            </div>
          </section>

          <section class="study-panel weak-panel">
            <div class="panel-head">
              <h2>当前薄弱项</h2>
              <a class="meeko-link" @click="$router.push('/knowledge-graph')">查看图谱 →</a>
            </div>
            <div v-if="dataState.mastery === 'loading'" class="panel-status">正在加载薄弱项...</div>
            <div v-else-if="dataState.mastery === 'error'" class="panel-status is-error">薄弱项加载失败</div>
            <div v-else-if="weakPoints.length" class="weak-list">
              <span v-for="point in weakPoints" :key="point.knowledgeId">
                {{ point.name }} <b>{{ point.masteryLevel }}%</b>
              </span>
            </div>
            <div v-else class="panel-empty">完成诊断与练习后，这里会显示优先补强项。</div>
          </section>

          <section class="study-panel progress-panel">
            <div class="panel-head">
              <h2>最近学习进步</h2>
              <a class="meeko-link" @click="$router.push('/learning/report')">学习报告 →</a>
            </div>
            <div v-if="dataState.progress === 'loading'" class="panel-status">正在加载学习进步...</div>
            <div v-else-if="dataState.progress === 'error'" class="panel-status is-error">学习进步加载失败</div>
            <template v-else>
              <strong class="progress-value">{{ recentProgress.value }}</strong>
              <p>{{ recentProgress.label }}</p>
            </template>
          </section>
        </div>
      </div>
    </section>

    <!-- Hero 区域 - 超大黑色 H1 + 蓝色链接 + 柔和色块圆装饰 -->
    <section v-else class="hero">
      <div class="hero-inner">
        <!-- 柔和装饰圆 -->
        <div class="deco-circle deco-blue"></div>
        <div class="deco-circle deco-yellow"></div>

        <div class="hero-text" v-reveal>
          <div class="hero-eyebrow">
            <span class="meeko-eyebrow">AI STUDY COMPANION</span>
          </div>
          <h1>让 AI 成为你的<br />专属英语学伴</h1>
          <p class="hero-desc">
            智能学情诊断 · 个性化学习计划 · 多维功能训练 · 持续跟踪调整<br />
            一个闭环,让每个学生都能真正学会英语
          </p>
          <div class="hero-actions">
            <a class="hero-link" @click="startExperience"> 立即开始 → </a>
            <a class="meeko-link" @click="scrollToFeatures">了解更多</a>
          </div>
        </div>

        <!-- Hero 统计 - 极简数字 -->
        <div class="hero-stats" v-reveal="0.15">
          <div class="stat">
            <span class="stat-num">04</span>
            <span class="stat-label">核心能力</span>
          </div>
          <div class="stat">
            <span class="stat-num">05+</span>
            <span class="stat-label">学习模块</span>
          </div>
          <div class="stat">
            <span class="stat-num">AI</span>
            <span class="stat-label">智能驱动</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 激励概览 - 登录后显示积分与火花 -->
    <section v-if="userStore.isLoggedIn" class="incentive-bar">
      <div class="section-inner">
        <div class="incentive-row">
          <div class="incentive-item" @click="$router.push('/points')">
            <span class="incentive-label">积分</span>
            <span class="incentive-value">{{ dataState.incentive === 'ready' ? incentiveStore.totalPoints : '—' }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/points')">
            <span class="incentive-label">火花</span>
            <span class="incentive-value">{{ dataState.incentive === 'ready' ? `🔥 ${incentiveStore.currentStreak} 天` : '—' }}</span>
          </div>
          <div class="incentive-item" :class="{ 'has-alert': hasDue }" @click="$router.push('/learning/vocabulary')">
            <span class="incentive-label">到期复习</span>
            <span class="incentive-value">{{ dataState.review === 'ready' ? (dueSummary?.dueWords || 0) + ' 词' : '—' }}</span>
          </div>
          <div class="incentive-item" :class="{ 'has-alert': unresolvedWrong > 0 }" @click="$router.push('/learning/wrong-questions')">
            <span class="incentive-label">待解决错题</span>
            <span class="incentive-value">{{ dataState.review === 'ready' ? unresolvedWrong : '—' }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/knowledge-graph')">
            <span class="incentive-label">平均掌握度</span>
            <span class="incentive-value">{{ dataState.mastery === 'ready' && avgMastery != null ? avgMastery + '%' : '—' }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/group')">
            <span class="incentive-label">小组</span>
            <span class="incentive-value">{{ dataState.incentive === 'ready' ? incentiveStore.myGroups.length + ' 个' : '—' }}</span>
          </div>
          <div class="incentive-item incentive-cta">
            <a class="meeko-link" @click="$router.push('/learning/tasks')">进入学习中心 →</a>
          </div>
        </div>
      </div>
    </section>

    <!-- 四大核心能力 - 序号 (01)-(04) + 平面无阴影 -->
    <section class="features" ref="featuresRef">
      <div class="section-inner">
        <div class="section-head" v-reveal>
          <span class="meeko-eyebrow">(01) — FEATURES</span>
          <h2 class="meeko-h2">四大核心能力</h2>
          <p class="section-subtitle">对标智能教育赛题要求,构建完整学习闭环</p>
        </div>
        <div class="feature-list">
          <div v-for="(f, i) in features" :key="f.title" class="feature-card" v-reveal="0.08 * i">
            <span class="meeko-num feature-num">({{ String(i + 1).padStart(2, '0') }})</span>
            <h3 class="meeko-h4">{{ f.title }}</h3>
            <p>{{ f.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 学习流程 - 序号小字 + 极简 -->
    <section class="workflow section-soft">
      <div class="section-inner">
        <div class="section-head" v-reveal>
          <span class="meeko-eyebrow">(02) — WORKFLOW</span>
          <h2 class="meeko-h2">智能学习闭环</h2>
          <p class="section-subtitle">四步循环,持续优化</p>
        </div>
        <div class="workflow-steps">
          <div v-for="(step, idx) in steps" :key="idx" class="step" v-reveal="0.08 * idx">
            <span class="meeko-num step-num">{{ String(idx + 1).padStart(2, '0') }}</span>
            <h4>{{ step.title }}</h4>
            <p>{{ step.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 功能模块展示 - 平面化悬停下划线 -->
    <section class="modules">
      <div class="section-inner">
        <div class="section-head" v-reveal>
          <span class="meeko-eyebrow">(03) — MODULES</span>
          <h2 class="meeko-h2">学习功能模块</h2>
          <p class="section-subtitle">覆盖英语学习全场景</p>
        </div>
        <div class="module-list">
          <div
            v-for="(m, i) in modules"
            :key="m.name"
            class="module-card"
            v-reveal="0.08 * i"
            @click="goToModule(m.route)"
          >
            <div class="module-head">
              <h4 class="meeko-card-title module-title">{{ m.name }}</h4>
              <span class="module-arrow">→</span>
            </div>
            <p class="module-desc">{{ m.desc }}</p>
            <span class="module-link">进入学习</span>
          </div>
        </div>
      </div>
    </section>

    <!-- CTA - 白底黑色大字 + 蓝色链接 -->
    <section class="cta">
      <div class="section-inner">
        <div class="cta-inner" v-reveal>
          <span class="meeko-eyebrow">(04) — GET STARTED</span>
          <h2 class="meeko-h2 cta-title">准备好开始了吗？</h2>
          <p class="cta-desc">注册即可免费体验 AI 智能学伴</p>
          <a class="cta-link" @click="startExperience"> 立即开始学习 → </a>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { useIncentiveStore } from '@/stores/modules/incentive'
import { usePlanStore } from '@/stores/modules/plan'
import { useAuth } from '@/composables/useAuth'
import { wrongQuestionsAPI } from '@/api/modules/wrongQuestions'
import { kgAPI } from '@/api/modules/knowledgeGraph'
import { learningAPI } from '@/api/modules/learning'

const router = useRouter()
const userStore = useStudentStore()
const incentiveStore = useIncentiveStore()
const planStore = usePlanStore()
const { requireAuth } = useAuth()
const featuresRef = ref(null)

// 学习概览（登录后展示）：到期复习 / 待解决错题 / 平均掌握度
const dueSummary = ref(null)
const unresolvedWrong = ref(0)
const avgMastery = ref(null)
const learningStats = ref(null)
const masteryList = ref([])
const knowledgeNames = ref(new Map())
const dataState = ref({
  tasks: 'loading',
  review: 'loading',
  mastery: 'loading',
  progress: 'loading',
  incentive: 'loading'
})
const stateLabels = {
  tasks: '今日任务',
  review: '复习提醒',
  mastery: '薄弱项',
  progress: '学习进步',
  incentive: '积分与小组'
}
const dashboardErrors = computed(() =>
  Object.entries(dataState.value)
    .filter(([, state]) => state === 'error')
    .map(([key]) => stateLabels[key])
)
const hasDue = computed(
  () => (dueSummary.value?.dueWords || 0) + (dueSummary.value?.dueWrongQuestions || 0) > 0
)

const todayTasks = computed(() =>
  planStore.timeSlots
    .flatMap((slot) =>
      slot.items.map((item) => ({
        ...item,
        time: slot.label,
        slotId: slot.id,
        key: `${slot.id}|${item.moduleId}`
      }))
    )
    .filter((item) => !planStore.isItemCompleted(item.slotId, item.moduleId))
    .slice(0, 4)
)

const weakPoints = computed(() =>
  [...masteryList.value]
    .filter((item) => item?.masteryLevel != null)
    .sort((a, b) => a.masteryLevel - b.masteryLevel)
    .slice(0, 3)
    .map((item) => ({
      ...item,
      name: knowledgeNames.value.get(item.knowledgeId) || item.knowledgeId
    }))
)

const recentProgress = computed(() => {
  const trend = learningStats.value?.weeklyTrend || []
  if (trend.length >= 2) {
    const latest = trend[trend.length - 1]
    const previous = trend[trend.length - 2]
    const diff = Number(latest.avgScore || 0) - Number(previous.avgScore || 0)
    return {
      value: `${diff >= 0 ? '+' : ''}${diff} 分`,
      label: `最近一周平均分 ${latest.avgScore || 0}，较上周${diff >= 0 ? '提升' : '变化'} ${Math.abs(diff)} 分`
    }
  }
  return {
    value: learningStats.value?.averageScore ? `${learningStats.value.averageScore} 分` : '待积累',
    label: learningStats.value?.completedTasks
      ? `最近 30 条记录已完成 ${learningStats.value.completedTasks} 项`
      : '完成一次练习后即可看到进步'
  }
})

const primaryActionLabel = computed(() => (planStore.currentPlan ? '继续学习' : '开始诊断'))
const dashboardSummary = computed(() => {
  const pending = planStore.pendingCount || 0
  const due = (dueSummary.value?.dueWords || 0) + (dueSummary.value?.dueWrongQuestions || 0)
  return pending || due ? `还有 ${pending} 项计划任务、${due} 项到期复习` : '今日任务已清空，保持节奏。'
})

const goPrimaryAction = () => {
  router.push(planStore.currentPlan ? '/learning/tasks' : '/diagnosis')
}

const features = [
  { title: '学情诊断', desc: '通过对话动态分析学生水平,构建完整画像' },
  { title: '路径规划', desc: '基于画像生成个性化学习路线和每日任务' },
  { title: '实时干预', desc: '学习过程中给予引导式反馈和即时帮助' },
  { title: '记忆与反思', desc: '跨会话记忆,持续优化学习计划' }
]

const steps = [
  { title: '数据录取', desc: 'AI 对话收集目标、水平、薄弱项' },
  { title: 'AI 规划', desc: '生成长期目标 → 周里程碑 → 每日任务' },
  { title: '功能调度', desc: '调用背单词/听力/口语/阅读模块执行' },
  { title: '跟踪调整', desc: '记录数据,定期反思,动态调整计划' }
]

const modules = [
  { name: '背单词', desc: '高频词库 + 间隔重复复习', route: '/learning/tasks' },
  { name: '听力训练', desc: '听力材料 + 语音合成播放', route: '/learning/tasks' },
  { name: '口语陪练', desc: 'AI 对话 + 语音识别评测', route: '/learning/tasks' },
  { name: '阅读理解', desc: '阅读材料 + AI 生成题目解析', route: '/learning/tasks' }
]

const startExperience = () => {
  if (userStore.isLoggedIn) {
    router.push('/diagnosis')
  } else {
    requireAuth(() => router.push('/diagnosis'))
  }
}

const scrollToFeatures = () => {
  featuresRef.value?.scrollIntoView({ behavior: 'smooth' })
}

const goToModule = (route) => {
  requireAuth(() => router.push(route))
}

const loadPart = async (key, loader) => {
  dataState.value[key] = 'loading'
  try {
    await loader()
    dataState.value[key] = 'ready'
  } catch (error) {
    console.error(`首页${stateLabels[key]}加载失败:`, error)
    dataState.value[key] = 'error'
  }
}

const loadDashboardData = async () => {
  if (!userStore.isLoggedIn) return
  const studentId = userStore.getUserId
  await Promise.all([
    loadPart('tasks', async () => {
      await planStore.loadTodayPlan(studentId)
      if (planStore.error) throw planStore.error
    }),
    loadPart('review', async () => {
      const [summary, unresolved] = await Promise.all([
        wrongQuestionsAPI.dueSummary(),
        wrongQuestionsAPI.unresolvedCount()
      ])
      dueSummary.value = summary
      unresolvedWrong.value = unresolved?.count || 0
    }),
    loadPart('progress', async () => {
      learningStats.value = await learningAPI.getStats(studentId)
    }),
    loadPart('mastery', async () => {
      const [nodes, list] = await Promise.all([kgAPI.getAll(), kgAPI.getMastery(studentId)])
      knowledgeNames.value = new Map(
        (Array.isArray(nodes) ? nodes : []).map((node) => [node.knowledgeId || node.id, node.name])
      )
      masteryList.value = Array.isArray(list) ? list : []
      const levels = masteryList.value.map((item) => item.masteryLevel).filter((value) => value != null)
      avgMastery.value = levels.length
        ? Math.round(levels.reduce((sum, value) => sum + value, 0) / levels.length)
        : null
    }),
    loadPart('incentive', async () => {
      await incentiveStore.fetchPoints(studentId)
      const pointsError = incentiveStore.error
      await incentiveStore.fetchMyGroups(studentId)
      if (pointsError || incentiveStore.error) throw pointsError || incentiveStore.error
    })
  ])
}

onMounted(loadDashboardData)
</script>

<style scoped lang="scss">
.home-page {
  background: var(--bg-page);
}

.study-dashboard {
  background: var(--bg-page);
  border-bottom: 1px solid var(--border-light);
}

.study-dashboard-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 56px 24px 64px;
}

.study-dashboard-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 32px;
  margin-bottom: 36px;

  h1 {
    margin: 8px 0 10px;
    font-size: 46px;
    line-height: 1.1;
    letter-spacing: 0;
  }

  p {
    color: var(--text-3);
  }
}

.dashboard-alert {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin: -16px 0 24px;
  padding: 12px 0;
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);
  color: var(--text-2);
  font-size: 14px;

  button {
    border: 0;
    background: transparent;
    color: var(--primary);
    cursor: pointer;
    font: inherit;
  }
}

.panel-status {
  min-height: 58px;
  display: flex;
  align-items: center;
  color: var(--text-3);
  font-size: 14px;

  &.is-error {
    color: var(--danger, #b42318);
  }
}

.study-grid {
  display: grid;
  grid-template-columns: 1.4fr 0.8fr;
  border-top: 1px solid var(--border-light);
}

.study-panel {
  min-width: 0;
  padding: 26px 0;
  border-bottom: 1px solid var(--border-light);

  &:nth-child(odd) {
    padding-right: 32px;
    border-right: 1px solid var(--border-light);
  }

  &:nth-child(even) {
    padding-left: 32px;
  }
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;

  h2 {
    font-size: 18px;
    letter-spacing: 0;
  }
}

.dashboard-task-list {
  display: grid;
  gap: 0;
}

.dashboard-task {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) auto;
  gap: 14px;
  align-items: center;
  min-height: 40px;
  border-top: 1px dashed var(--border-light);
  font-size: 14px;

  .task-time,
  .task-duration {
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
  }

  .task-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.review-counts {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 1px;
  background: var(--border-light);

  button {
    display: flex;
    align-items: baseline;
    gap: 8px;
    min-height: 76px;
    padding: 16px;
    border: 0;
    background: var(--bg-page);
    cursor: pointer;
    text-align: left;
  }

  strong {
    font-size: 30px;
    font-variant-numeric: tabular-nums;
  }

  span {
    color: var(--text-3);
    font-size: 13px;
  }
}

.weak-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;

  span {
    padding: 8px 10px;
    border: 1px solid var(--border-light);
    font-size: 13px;
  }

  b {
    margin-left: 6px;
    color: #b45309;
    font-variant-numeric: tabular-nums;
  }
}

.progress-value {
  display: block;
  margin-bottom: 8px;
  font-size: 32px;
  font-variant-numeric: tabular-nums;
}

.progress-panel p,
.panel-empty {
  color: var(--text-3);
  font-size: 13px;
  line-height: 1.6;
}

/* ===== Hero - 超大黑色 H1 + 蓝色链接 + 柔和色块圆装饰 ===== */
.hero {
  position: relative;
  background: var(--bg-page);
  padding: 80px 24px 100px;
  overflow: hidden;
}

.hero-inner {
  position: relative;
  max-width: 1200px;
  margin: 0 auto;
}

.hero-text {
  position: relative;
  z-index: 2;
  max-width: 900px;

  h1 {
    font-size: var(--fs-hero);
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-hero);
    line-height: 1.05;
    color: var(--text-1);
    margin-bottom: 28px;
  }

  .hero-desc {
    font-size: 17px;
    color: var(--text-2);
    line-height: 1.7;
    margin-bottom: 36px;
    max-width: 620px;
  }
}

.hero-eyebrow {
  margin-bottom: 24px;
}

.hero-actions {
  display: flex;
  align-items: center;
  gap: 28px;
  margin-bottom: 0;
}

.hero-link {
  font-size: 16px;
  font-weight: var(--fw-medium);
  color: var(--text-1);
  text-decoration: underline;
  text-underline-offset: 4px;
  cursor: pointer;
  transition: var(--transition-fast);

  &:hover {
    color: var(--primary);
  }
}

/* 柔和装饰圆色块 - 静态不动画 */
.deco-circle {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
  z-index: 1;
}

.deco-blue {
  width: 360px;
  height: 360px;
  background: var(--primary-soft);
  top: -80px;
  right: -100px;
  opacity: 0.7;
}

.deco-yellow {
  width: 220px;
  height: 220px;
  background: var(--accent-soft);
  bottom: -60px;
  right: 240px;
  opacity: 0.6;
}

/* Hero 统计 - 极简数字 */
.hero-stats {
  position: relative;
  z-index: 2;
  display: flex;
  gap: 64px;
  margin-top: 80px;
  padding-top: 40px;
  border-top: 1px solid var(--border-light);

  .stat {
    display: flex;
    flex-direction: column;

    .stat-num {
      font-size: 36px;
      font-weight: var(--fw-heavy);
      letter-spacing: var(--tracking-tight);
      color: var(--text-1);
      line-height: 1;
      margin-bottom: 8px;
      font-variant-numeric: tabular-nums;
    }

    .stat-label {
      font-size: var(--fs-link);
      color: var(--text-3);
      letter-spacing: var(--tracking-tight);
    }
  }
}

/* ===== Section 通用 ===== */
.section-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 96px 24px;
}

.section-soft {
  background: var(--bg-soft);
}

.section-head {
  margin-bottom: 64px;
  max-width: 720px;

  .section-subtitle {
    font-size: var(--fs-body);
    color: var(--text-3);
    margin-top: 12px;
  }
}

/* ===== Features - 序号 (01)-(04) 平面无阴影 ===== */
.features {
  background: var(--bg-page);
}

.feature-list {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 32px;
}

.feature-card {
  padding: 28px 0;
  border-top: 1px solid var(--border-light);
  transition: var(--transition);

  &:hover {
    border-top-color: var(--text-1);

    .feature-num {
      color: var(--text-1);
    }
  }

  .feature-num {
    display: block;
    margin-bottom: 32px;
    color: var(--text-3);
    transition: var(--transition);
  }

  h3 {
    margin-bottom: 12px;
  }

  p {
    font-size: var(--fs-small);
    color: var(--text-3);
    line-height: 1.65;
  }
}

/* ===== Workflow - 序号小字 + 极简 ===== */
.workflow-steps {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 32px;
}

.step {
  padding: 28px 0;
  border-top: 1px solid var(--border-dashed);

  .step-num {
    display: block;
    margin-bottom: 24px;
    color: var(--text-1);
    font-weight: var(--fw-bold);
    font-size: var(--fs-small);
  }

  h4 {
    font-size: 18px;
    color: var(--text-1);
    margin-bottom: 10px;
    font-weight: var(--fw-bold);
    letter-spacing: var(--tracking-tight);
  }

  p {
    font-size: var(--fs-small);
    color: var(--text-3);
    line-height: 1.65;
  }
}

/* ===== Modules - 平面化悬停下划线 ===== */
.modules {
  background: var(--bg-page);
}

.module-list {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 0;
  border-top: 1px solid var(--border-light);
}

.module-card {
  padding: 36px 24px;
  border-bottom: 1px solid var(--border-light);
  border-right: 1px solid var(--border-light);
  cursor: pointer;
  transition: var(--transition);

  &:nth-child(2n) {
    border-right: none;
  }

  &:hover {
    background: var(--bg-hover);

    .module-title {
      text-decoration: underline;
      text-underline-offset: 4px;
    }

    .module-arrow {
      transform: translateX(4px);
      color: var(--primary);
    }
  }

  .module-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 16px;
  }

  .module-title {
    font-size: 26px;
    transition: var(--transition);
  }

  .module-arrow {
    font-size: 22px;
    color: var(--text-1);
    transition: var(--transition);
    font-weight: var(--fw-medium);
  }

  .module-desc {
    font-size: var(--fs-small);
    color: var(--text-3);
    line-height: 1.65;
    margin-bottom: 24px;
  }

  .module-link {
    font-size: 14px;
    color: var(--text-1);
    text-decoration: underline;
    text-underline-offset: 3px;
    font-weight: var(--fw-medium);
    transition: var(--transition-fast);

    &:hover {
      color: var(--primary);
    }
  }
}

/* ===== CTA - 白底黑色大字 + 蓝色链接 ===== */
.cta {
  background: var(--bg-page);
  border-top: 1px solid var(--border-light);
}

/* ===== 激励概览栏 ===== */
.incentive-bar {
  background: var(--bg-page);
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);

  .section-inner {
    padding: 0 24px;
  }
}

.incentive-row {
  display: flex;
  align-items: center;
}

.incentive-item {
  padding: 24px 32px;
  cursor: pointer;
  transition: background 0.15s;
  border-right: 1px solid var(--border-light);

  &:first-child {
    padding-left: 0;
  }

  &:hover {
    background: var(--bg-soft);
  }

  // 有到期/待处理事项时醒目提示
  &.has-alert {
    .incentive-value {
      color: #b45309;
    }
  }

  .incentive-label {
    display: block;
    font-size: 11px;
    letter-spacing: 0.15em;
    color: var(--text-3);
    margin-bottom: 6px;
    font-weight: var(--fw-medium);
  }

  .incentive-value {
    font-size: 20px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    letter-spacing: var(--tracking-tight);
    font-variant-numeric: tabular-nums;
  }
}

.incentive-cta {
  border-right: none;
  flex: 1;
  text-align: right;
  cursor: default;
  padding-right: 0;

  &:hover {
    background: none;
  }

  .meeko-link {
    font-size: 14px;
    cursor: pointer;
  }
}

.cta-inner {
  text-align: left;
  max-width: 720px;

  .cta-title {
    margin: 16px 0 20px;
  }

  .cta-desc {
    font-size: var(--fs-body);
    color: var(--text-3);
    margin-bottom: 32px;
  }

  .cta-link {
    font-size: 18px;
    font-weight: var(--fw-medium);
    color: var(--text-1);
    text-decoration: underline;
    text-underline-offset: 4px;
    cursor: pointer;
    transition: var(--transition-fast);

    &:hover {
      color: var(--primary);
    }
  }
}

/* 响应式 */
@media (max-width: 768px) {
  .study-dashboard-inner {
    padding: 36px 20px 44px;
  }

  .study-dashboard-head {
    align-items: flex-start;
    flex-direction: column;

    h1 {
      font-size: 36px;
    }
  }

  .study-grid {
    grid-template-columns: 1fr;
  }

  .study-panel:nth-child(n) {
    padding: 24px 0;
    border-right: 0;
  }

  .hero-text h1 {
    font-size: 48px;
    letter-spacing: -2px;
  }

  .feature-list,
  .workflow-steps {
    grid-template-columns: 1fr;
    gap: 24px;
  }

  .module-list {
    grid-template-columns: 1fr;
  }

  .module-card:nth-child(2n) {
    border-right: 1px solid var(--border-light);
  }

  .hero-stats {
    gap: 32px;
    flex-wrap: wrap;
  }
}
</style>
