<template>
  <div class="home-page">
    <!-- Hero 区域 - 超大黑色 H1 + 蓝色链接 + 柔和色块圆装饰 -->
    <section class="hero">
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
            <span class="incentive-value">{{ incentiveStore.totalPoints }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/points')">
            <span class="incentive-label">火花</span>
            <span class="incentive-value">🔥 {{ incentiveStore.currentStreak }} 天</span>
          </div>
          <div class="incentive-item" :class="{ 'has-alert': hasDue }" @click="$router.push('/learning/vocabulary')">
            <span class="incentive-label">到期复习</span>
            <span class="incentive-value">{{ dueSummary ? dueSummary.dueWords : 0 }} 词</span>
          </div>
          <div class="incentive-item" :class="{ 'has-alert': unresolvedWrong > 0 }" @click="$router.push('/learning/wrong-questions')">
            <span class="incentive-label">待解决错题</span>
            <span class="incentive-value">{{ unresolvedWrong }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/knowledge-graph')">
            <span class="incentive-label">平均掌握度</span>
            <span class="incentive-value">{{ avgMastery != null ? avgMastery + '%' : '—' }}</span>
          </div>
          <div class="incentive-item" @click="$router.push('/group')">
            <span class="incentive-label">小组</span>
            <span class="incentive-value">{{ incentiveStore.myGroups.length }} 个</span>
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
import { useAuth } from '@/composables/useAuth'
import { wrongQuestionsAPI } from '@/api/modules/wrongQuestions'
import { kgAPI } from '@/api/modules/knowledgeGraph'

const router = useRouter()
const userStore = useStudentStore()
const incentiveStore = useIncentiveStore()
const { openRegister, requireAuth } = useAuth()
const featuresRef = ref(null)

// 学习概览（登录后展示）：到期复习 / 待解决错题 / 平均掌握度
const dueSummary = ref(null)
const unresolvedWrong = ref(0)
const avgMastery = ref(null)
const hasDue = computed(
  () => (dueSummary.value?.dueWords || 0) + (dueSummary.value?.dueWrongQuestions || 0) > 0
)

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

onMounted(() => {
  if (userStore.isLoggedIn) {
    incentiveStore.fetchPoints(userStore.getUserId)
    incentiveStore.fetchMyGroups(userStore.getUserId)
    // 学习概览数据（失败静默，不影响营销区渲染）
    wrongQuestionsAPI
      .dueSummary()
      .then((data) => {
        dueSummary.value = data
      })
      .catch(() => {})
    wrongQuestionsAPI
      .unresolvedCount()
      .then((data) => {
        unresolvedWrong.value = data?.count || 0
      })
      .catch(() => {})
    kgAPI
      .getMastery(userStore.getUserId)
      .then((list) => {
        const levels = (Array.isArray(list) ? list : [])
          .map((m) => m.masteryLevel)
          .filter((v) => v != null)
        avgMastery.value = levels.length
          ? Math.round(levels.reduce((a, b) => a + b, 0) / levels.length)
          : null
      })
      .catch(() => {})
  }
})
</script>

<style scoped lang="scss">
.home-page {
  background: var(--bg-page);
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
