<template>
  <LearningGuestPage
    v-if="!userStore.isLoggedIn"
    eyebrow="PERSONAL KNOWLEDGE GRAPH"
    title="知识图谱"
    description="从六维能力出发，了解自己的学习状态"
    login-title="登录后查看您的知识图谱"
    login-description="同步个人画像、六维能力与当前学习进度，找到适合自己的训练方向"
  />
  <div v-else class="kg-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">PERSONAL KNOWLEDGE GRAPH</span>
        <h1>我的知识图谱</h1>
        <p>把六维能力连接到你的个人画像，让每一次学习都有方向。</p>
      </div>

      <div class="sync-bar">
        <span aria-live="polite">{{ syncLabel }}</span>
        <button
          type="button"
          class="meeko-btn"
          :disabled="learning.loading"
          @click="learning.refresh()"
        >
          {{ learning.loading ? '正在同步…' : '同步最新学情 ↻' }}
        </button>
      </div>

      <div v-if="learning.states.profile === 'error'" class="state-message is-error" role="alert">
        最新个人画像加载失败，请重试同步。
      </div>
      <div v-if="learning.loading && !profile" class="state-message" role="status">
        正在读取个人画像与学习进度…
      </div>
      <div
        v-if="learning.states.profile === 'ready' && !profile"
        class="state-message profile-empty"
      >
        <div>
          <strong>还没有个人画像</strong>
          <p>完成学情诊断后，六个能力节点将按你的实际分数着色。</p>
        </div>
        <router-link class="meeko-btn" to="/diagnosis">去学情诊断 →</router-link>
      </div>

      <template v-if="learning.states.profile === 'ready' || profile">
        <div class="stats-row">
          <div class="stat">
            <span>已评估维度</span><strong>{{ assessed.length }}<small> / 6</small></strong>
          </div>
          <div class="stat">
            <span>画像平均分</span><strong>{{ average == null ? '—' : average + '%' }}</strong
            ><small>按 {{ assessed.length }} 个已评估维度计算</small>
          </div>
          <div class="stat">
            <span>待巩固维度</span><strong>{{ weakAbilities.length }}<small> 项</small></strong
            ><small>已评估且低于 60 分</small>
          </div>
        </div>

        <div class="main-area animate-fade-up">
          <section ref="graphPanel" class="graph-panel">
            <div class="panel-head">
              <h2>个人六维能力</h2>
              <span>画像分数 / 100 → 节点百分比</span>
            </div>
            <PersonalAbilityGraph
              ref="knowledgeGraph"
              :branches="learning.knowledgeBranches"
              :selected-key="selectedKey"
              :selected-point-id="selectedPointId"
              @select="selectDimension"
              @select-point="selectKnowledgePoint"
            />
          </section>

          <aside ref="detailPanel" class="detail-panel">
            <AbilityDetail
              v-if="selected"
              :branch="selected"
              :selected-point-id="selectedPointId"
              :records-state="learning.states.records"
              @show-dimension="selectedPointId = ''"
              @select-point="selectKnowledgePoint({ dimensionKey: selected.key, pointId: $event })"
            />
            <section class="profile-summary">
              <div class="panel-head">
                <h2>个人画像</h2>
                <router-link class="meeko-link" to="/plan/overview">查看详情 →</router-link>
              </div>
              <dl v-if="profile">
                <div>
                  <dt>学习者</dt>
                  <dd>{{ userStore.getNickname }}</dd>
                </div>
                <div>
                  <dt>考试目标</dt>
                  <dd>{{ profile.examType || '未设置' }}</dd>
                </div>
                <div>
                  <dt>目标分数</dt>
                  <dd>{{ profile.targetScore ?? '未设置' }}</dd>
                </div>
                <div>
                  <dt>最近评估</dt>
                  <dd>{{ formatTime(profile.updatedAt || profile.diagnosedAt) }}</dd>
                </div>
              </dl>
              <p v-else>诊断后将展示你的学习目标与画像。</p>
              <div v-if="weaknesses.length" class="profile-tags">
                <span>画像薄弱项</span
                ><span v-for="tag in weaknesses" :key="tag" class="tag">{{ tag }}</span>
              </div>
            </section>
            <button type="button" class="return-to-points meeko-link" @click="returnToPoints">
              ↑ 返回知识图谱
            </button>
          </aside>
        </div>
      </template>

      <section class="learning-progress">
        <div class="panel-head">
          <h2>当前学习进度</h2>
          <router-link class="meeko-link" to="/learning/tasks">查看学习任务 →</router-link>
        </div>
        <p v-if="learning.states.progress === 'loading'">正在同步学习进度…</p>
        <p v-else-if="learning.states.progress === 'error'" class="is-error" role="alert">
          学习进度同步失败，请重试同步。
        </p>
        <template v-else-if="learning.progress">
          <div class="plan-progress-head">
            <div>
              <strong>{{ learning.progress.plan.planName }}</strong>
              <p>
                已完成 {{ learning.progress.completedTasks }} /
                {{ learning.progress.totalTasks }} 项计划任务
              </p>
            </div>
            <strong class="progress-percent">{{ learning.progress.overallProgress }}%</strong>
          </div>
          <div
            class="progress-track"
            role="progressbar"
            aria-label="当前计划完成进度"
            aria-valuemin="0"
            aria-valuemax="100"
            :aria-valuenow="learning.progress.overallProgress"
          >
            <div :style="{ width: learning.progress.overallProgress + '%' }"></div>
          </div>
          <p class="progress-note">进度来自已提交的计划任务；六维分数来自个人画像，分别记录。</p>
        </template>
        <p v-else>
          还没有生效的学习计划。<router-link class="meeko-link" to="/plan/overview"
            >制定学习计划 →</router-link
          >
        </p>
      </section>
      <p class="page-note">
        诊断、训练或反思更新画像后会自动同步；六维画像分数用于学习参考，不代表考试成绩提高。
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, nextTick } from 'vue'
import LearningGuestPage from '@/components/learning/LearningGuestPage.vue'
import PersonalAbilityGraph from '@/components/learning/PersonalAbilityGraph.vue'
import AbilityDetail from '@/components/learning/AbilityDetail.vue'
import { useStudentStore } from '@/stores/modules/student'
import { useLearningProfile } from '@/composables/useLearningProfile'
import { profileTags } from '@/utils/abilityProfile'

const userStore = useStudentStore()
const learning = useLearningProfile()
const profile = computed(() => learning.profile)
const selectedKey = ref('vocabularyScore')
const selectedPointId = ref('')
const detailPanel = ref(null)
const graphPanel = ref(null)
const knowledgeGraph = ref(null)
const selected = computed(() =>
  learning.knowledgeBranches.find((branch) => branch.key === selectedKey.value)
)
const assessed = computed(() => learning.abilities.filter((node) => node.score != null))
const average = computed(() =>
  assessed.value.length
    ? Math.round(assessed.value.reduce((sum, node) => sum + node.score, 0) / assessed.value.length)
    : null
)
const weakAbilities = computed(() => assessed.value.filter((node) => node.score < 60))
const weaknesses = computed(() => profileTags(profile.value?.weaknesses))
const syncLabel = computed(() => {
  if (learning.loading) return '正在同步个人画像、学习反馈与学习进度'
  if (
    learning.states.profile === 'error' ||
    learning.states.progress === 'error' ||
    learning.states.records === 'error'
  )
    return '部分数据同步失败'
  return learning.lastSyncedAt ? '最近同步：' + formatTime(learning.lastSyncedAt) : '尚未同步'
})
function selectDimension(key, options = {}) {
  selectedKey.value = key
  selectedPointId.value = ''
  if (options.revealDetail !== false) showDetail()
}
function selectKnowledgePoint({ dimensionKey, pointId }) {
  selectedKey.value = dimensionKey
  selectedPointId.value = pointId
  showDetail()
}
async function showDetail() {
  await nextTick()
  if (window.matchMedia?.('(max-width: 900px)').matches) {
    detailPanel.value?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  } else if (detailPanel.value) {
    detailPanel.value.scrollTop = 0
  }
}
function returnToPoints() {
  knowledgeGraph.value?.focusSelection()
  graphPanel.value?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
}
function formatTime(value) {
  if (!value) return '暂无记录'
  const date = new Date(typeof value === 'string' ? value.replace(' ', 'T') : value)
  return Number.isNaN(date.getTime())
    ? '暂无记录'
    : date.toLocaleString('zh-CN', {
        month: 'numeric',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit'
      })
}
</script>

<style scoped lang="scss">
.kg-page {
  padding: 48px 24px;
  min-height: calc(100vh - 56px);
}
.page-wrap {
  max-width: 1200px;
  margin: 0 auto;
}
.page-head {
  margin-bottom: 32px;
  text-align: center;
}
.page-head .meeko-eyebrow {
  display: block;
  margin-bottom: 12px;
}
.page-head h1 {
  font-size: var(--fs-h2);
  font-weight: var(--fw-heavy);
  color: var(--text-1);
  letter-spacing: var(--tracking-h2);
  margin: 0 0 12px;
}
.page-head p,
.page-note {
  color: var(--text-3);
  font-size: 14px;
  line-height: 1.8;
}
.sync-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
}
.sync-bar > span {
  font-size: 12px;
  color: var(--text-3);
}
.sync-bar button {
  white-space: nowrap;
}
.state-message {
  padding: 20px;
  margin-bottom: 20px;
  border: 1px solid var(--border-light);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-2);
}
.is-error {
  color: #c62d42;
}
.profile-empty {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
}
.profile-empty p {
  margin-bottom: 0;
  line-height: 1.8;
}
.stats-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}
.stat,
.graph-panel,
.detail-panel,
.learning-progress {
  border: 1px solid var(--border-light);
  background: var(--bg-card, #fff);
  border-radius: 10px;
}
.stat {
  padding: 20px 24px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.stat > span,
.stat small {
  color: var(--text-3);
  font-size: 12px;
  font-weight: 400;
}
.stat > strong {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}
.main-area {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 20px;
  align-items: start;
}
.graph-panel {
  padding: 24px;
  min-width: 0;
  scroll-margin-top: 80px;
}
.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.panel-head h2 {
  font-size: 16px;
  color: var(--text-1);
  margin: 0;
  font-weight: 700;
}
.panel-head > span {
  font-size: 12px;
  color: var(--text-3);
}
.detail-panel {
  padding: 24px;
  position: sticky;
  top: 80px;
  max-height: calc(100dvh - 104px);
  overflow-y: auto;
  min-width: 0;
  scroll-margin-top: 80px;
}
.profile-summary p,
.learning-progress p {
  font-size: 13px;
  color: var(--text-3);
  line-height: 1.8;
}
.return-to-points {
  display: none;
}
.profile-summary {
  border-top: 1px solid var(--border-light);
  margin-top: 24px;
  padding-top: 24px;
}
.profile-summary .meeko-link {
  font-size: 12px;
}
dl {
  margin: 20px 0 0;
}
dl > div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
  font-size: 12px;
}
dt {
  color: var(--text-3);
  white-space: nowrap;
}
dd {
  margin: 0;
  color: var(--text-1);
  text-align: right;
  overflow-wrap: anywhere;
}
.profile-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 20px;
  font-size: 12px;
  color: var(--text-3);
}
.profile-tags > span:first-child {
  width: 100%;
  margin-bottom: 4px;
}
.tag {
  padding: 4px 8px;
  border-radius: 4px;
  background: #fff3f3;
  color: #b8324a;
  overflow-wrap: anywhere;
}
.learning-progress {
  padding: 24px;
  margin-top: 20px;
}
.plan-progress-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  margin-top: 24px;
}
.plan-progress-head strong {
  color: var(--text-1);
}
.plan-progress-head .progress-percent {
  color: #2557e0;
  font-size: 28px;
}
.progress-track {
  height: 8px;
  background: #edf1f7;
  border-radius: 8px;
  overflow: hidden;
  margin-top: 8px;
}
.progress-track > div {
  height: 100%;
  background: #2557e0;
  transition: width 0.35s;
}
.progress-note {
  margin-bottom: 0;
}
.learning-progress .is-error {
  color: #c62d42;
}
.page-note {
  text-align: center;
  margin: 24px 0 0;
  font-size: 12px;
}
@media (max-width: 900px) {
  .main-area {
    grid-template-columns: 1fr;
  }
  .detail-panel {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 24px;
    position: static;
    max-height: none;
    overflow-y: visible;
  }
  .return-to-points {
    display: block;
    grid-column: 1 / -1;
    justify-self: start;
    border: 0;
    padding: 0;
    background: transparent;
    cursor: pointer;
    font: inherit;
    font-size: 12px;
  }
  .profile-summary {
    border-top: 0;
    border-left: 1px solid var(--border-light);
    padding: 0 0 0 24px;
    margin: 0;
  }
}
@media (max-width: 560px) {
  .page-head h1 {
    font-size: clamp(26px, 7vw, 36px);
  }
  .kg-page {
    padding: 32px 12px;
  }
  .sync-bar {
    align-items: start;
  }
  .stats-row {
    gap: 8px;
  }
  .stat {
    padding: 14px 10px;
  }
  .stat > strong {
    font-size: 23px;
  }
  .stat small {
    font-size: 11px;
    line-height: 1.6;
  }
  .graph-panel,
  .detail-panel,
  .learning-progress {
    padding: 20px 14px;
  }
  .detail-panel {
    display: block;
  }
  .return-to-points {
    margin-top: 20px;
  }
  .profile-summary {
    border-left: 0;
    border-top: 1px solid var(--border-light);
    margin-top: 24px;
    padding: 24px 0 0;
  }
  .profile-empty {
    flex-direction: column;
    align-items: start;
  }
  .learning-progress .meeko-link {
    font-size: 12px;
  }
}
</style>
