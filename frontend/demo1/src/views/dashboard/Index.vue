<template>
  <div class="home-page">
    <section v-if="userStore.isLoggedIn" class="study-dashboard">
      <div class="study-dashboard-inner">
        <StudyOverview :dashboard-summary="dashboardSummary" :primary-action-label="primaryActionLabel" @primary="goPrimaryAction" />

        <div v-if="dashboardErrors.length" class="dashboard-alert" role="alert">
          <span>部分学习数据加载失败：{{ dashboardErrors.join('、') }}</span>
          <button type="button" @click="loadDashboardData">重试</button>
        </div>

        <div class="study-grid">
          <TodayTasks :today-tasks="todayTasks" :state="dataState.tasks" @navigate="$router.push($event)" />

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

          <LearningProgress :weak-points="weakPoints" :recent-progress="recentProgress" :mastery-state="dataState.mastery"
            :progress-state="dataState.progress" @navigate="$router.push($event)" />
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
import StudyOverview from '@/components/dashboard/StudyOverview.vue'
import TodayTasks from '@/components/dashboard/TodayTasks.vue'
import LearningProgress from '@/components/dashboard/LearningProgress.vue'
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
      : '完成练习后可查看真实批改与学习反馈'
  }
})

const primaryActionLabel = computed(() => (planStore.currentPlan ? '继续学习' : '开始诊断'))
const dashboardSummary = computed(() => {
  if (!planStore.currentPlan) return '先完成学情诊断，再制定你的学习计划。'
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

<style lang="scss" src="@/components/dashboard/dashboard.scss"></style>
