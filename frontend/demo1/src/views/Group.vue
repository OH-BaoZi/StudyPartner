<template>
  <div class="group-page">
    <div class="page-wrap">
      <div class="page-head">
        <span class="meeko-eyebrow">STUDY GROUP</span>
        <h1>学习小组</h1>
        <p>组队学习，积分加成，共同续火花</p>
      </div>

      <div v-if="!userStore.isLoggedIn" class="empty-state">
        <h3>登录后加入学习小组</h3>
        <p>和伙伴一起学，积分翻倍</p>
        <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
      </div>

      <template v-else>
        <!-- 操作栏 -->
        <div class="actions">
          <button class="meeko-btn" @click="showCreate = true">创建小组</button>
          <button class="meeko-btn btn-outline" @click="showJoin = true">加入小组</button>
        </div>

        <!-- 创建小组弹窗 -->
        <div v-if="showCreate" class="modal-overlay" @click.self="showCreate = false">
          <div class="modal-card">
            <h3>创建学习小组</h3>
            <div class="form-group">
              <label>小组名称</label>
              <input v-model="createForm.name" placeholder="给你的小组起个名字" maxlength="50" />
            </div>
            <div class="form-group">
              <label>简介（选填）</label>
              <input
                v-model="createForm.description"
                placeholder="简单介绍下小组"
                maxlength="200"
              />
            </div>
            <div class="modal-actions">
              <button class="meeko-btn btn-outline" @click="showCreate = false">取消</button>
              <button
                class="meeko-btn"
                @click="handleCreate"
                :disabled="!createForm.name || creating"
              >
                {{ creating ? '创建中...' : '创建' }}
              </button>
            </div>
          </div>
        </div>

        <!-- 加入小组弹窗 -->
        <div v-if="showJoin" class="modal-overlay" @click.self="showJoin = false">
          <div class="modal-card">
            <h3>加入学习小组</h3>
            <div class="form-group">
              <label>邀请码</label>
              <input v-model="joinCode" placeholder="输入6位邀请码" maxlength="8" />
            </div>
            <div class="modal-actions">
              <button class="meeko-btn btn-outline" @click="showJoin = false">取消</button>
              <button class="meeko-btn" @click="handleJoin" :disabled="!joinCode || joining">
                {{ joining ? '加入中...' : '加入' }}
              </button>
            </div>
            <p v-if="joinError" class="form-error">{{ joinError }}</p>
          </div>
        </div>

        <!-- 我的小组 -->
        <div v-if="store.loading" class="loading">加载中...</div>

        <template v-else-if="store.myGroups.length">
          <div class="group-list">
            <div v-for="g in store.myGroups" :key="g.id" class="group-card" @click="selectGroup(g)">
              <div class="group-header">
                <div class="group-name">{{ g.name }}</div>
                <div class="group-streak" v-if="g.groupStreak > 0">🔥 {{ g.groupStreak }} 天</div>
              </div>
              <div class="group-meta">
                <span>{{ g.currentMembers }}/{{ g.maxMembers }} 人</span>
                <span class="meta-dot">·</span>
                <span>{{ g.totalPoints || 0 }} 积分</span>
                <span class="meta-dot">·</span>
                <span v-if="g.allStudiedToday" class="all-done">今日全员学习 ✓</span>
                <span v-else class="not-all">今日未全员学习</span>
              </div>
              <div class="group-code">邀请码：{{ g.inviteCode }}</div>
            </div>
          </div>

          <!-- 小组详情 -->
          <div v-if="selectedGroup" class="group-detail">
            <div class="detail-head">
              <h3>{{ selectedGroup.name }}</h3>
              <button class="leave-btn" @click="handleLeave">退出小组</button>
            </div>

            <div class="detail-stats">
              <div class="detail-stat">
                <span class="stat-label">小组积分</span>
                <span class="stat-value">{{ selectedGroup.totalPoints || 0 }}</span>
              </div>
              <div class="detail-stat">
                <span class="stat-label">小组火花</span>
                <span class="stat-value">🔥 {{ selectedGroup.groupStreak || 0 }} 天</span>
              </div>
              <div class="detail-stat">
                <span class="stat-label">成员</span>
                <span class="stat-value"
                  >{{ selectedGroup.currentMembers }}/{{ selectedGroup.maxMembers }}</span
                >
              </div>
            </div>

            <div class="detail-section">
              <h4>小组成员</h4>
              <div v-if="members.length" class="member-list">
                <div v-for="m in members" :key="m.studentId" class="member-row">
                  <span class="member-name">{{ m.nickname?.trim() || '学习伙伴' }}</span>
                  <span class="member-contribution">{{ m.contributionPoints || 0 }} 贡献</span>
                  <span class="member-status" :class="{ studied: m.studiedToday }">
                    {{ m.studiedToday ? '今日已学' : '今日未学' }}
                  </span>
                </div>
              </div>
              <p v-else class="no-data">暂无成员数据</p>
            </div>

            <div class="detail-section">
              <h4>邀请码</h4>
              <div class="invite-box">
                <code>{{ selectedGroup.inviteCode }}</code>
                <span class="invite-hint">分享给好友一起加入</span>
              </div>
            </div>
          </div>
        </template>

        <div v-else class="no-group">
          <p>还没有加入任何学习小组</p>
          <p class="sub">创建或加入一个小组，和伙伴一起学习，积分加倍</p>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { useIncentiveStore } from '@/stores/modules/incentive'
import { useAuth } from '@/composables/useAuth'
import { incentiveAPI } from '@/api/modules/incentive'
import { ElMessage } from 'element-plus'

const userStore = useStudentStore()
const store = useIncentiveStore()
const { openLogin } = useAuth()

const showCreate = ref(false)
const showJoin = ref(false)
const createForm = ref({ name: '', description: '' })
const joinCode = ref('')
const joinError = ref('')
const joining = ref(false)
const creating = ref(false)
const selectedGroup = ref(null)
const members = ref([])

const handleCreate = async () => {
  creating.value = true
  try {
    await store.createGroup(
      userStore.getUserId,
      createForm.value.name,
      createForm.value.description
    )
    showCreate.value = false
    createForm.value = { name: '', description: '' }
    ElMessage.success('小组创建成功')
  } catch (e) {
    ElMessage.error(e.message || '创建失败')
  } finally {
    creating.value = false
  }
}

const handleJoin = async () => {
  joinError.value = ''
  joining.value = true
  try {
    await store.joinGroup(userStore.getUserId, joinCode.value)
    showJoin.value = false
    joinCode.value = ''
    ElMessage.success('加入成功')
  } catch (e) {
    joinError.value = e.message || '加入失败'
  } finally {
    joining.value = false
  }
}

const selectGroup = async (g) => {
  selectedGroup.value = g
  try {
    const data = await incentiveAPI.getGroupMembers(g.id)
    members.value = data || []
  } catch {
    members.value = []
  }
}

const handleLeave = async () => {
  if (!selectedGroup.value) return
  try {
    await store.leaveGroup(userStore.getUserId, selectedGroup.value.id)
    selectedGroup.value = null
    members.value = []
    ElMessage.success('已退出小组')
  } catch (e) {
    ElMessage.error(e.message || '退出失败')
  }
}

onMounted(() => {
  if (userStore.isLoggedIn) {
    store.fetchMyGroups(userStore.getUserId)
  }
})
</script>

<style scoped lang="scss">
.group-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.page-wrap {
  max-width: 900px;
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

.actions {
  display: flex;
  gap: 12px;
  margin-bottom: 48px;
}

/* 小组卡片 */
.group-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
  background: var(--border-light);
  border: 1px solid var(--border-light);
  margin-bottom: 48px;
}

.group-card {
  background: var(--bg-page);
  padding: 28px 24px;
  cursor: pointer;
  transition: background 0.15s;
  &:hover {
    background: var(--bg-soft);
  }

  .group-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 12px;
  }

  .group-name {
    font-size: 20px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    letter-spacing: var(--tracking-tight);
  }

  .group-streak {
    font-size: 14px;
    color: #f07a00;
    font-weight: var(--fw-medium);
  }

  .group-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: var(--fs-small);
    color: var(--text-3);
    margin-bottom: 8px;
    .meta-dot {
      color: var(--text-4);
    }
    .all-done {
      color: #0e9384;
    }
    .not-all {
      color: var(--text-3);
    }
  }

  .group-code {
    font-size: 12px;
    color: var(--text-3);
    font-family: monospace;
    letter-spacing: 0.08em;
  }
}

/* 详情 */
.group-detail {
  border-top: 1px solid var(--border-light);
  padding-top: 40px;
}

.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 32px;

  h3 {
    font-size: 24px;
    color: var(--text-1);
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
    margin: 0;
  }
}

.leave-btn {
  padding: 8px 16px;
  border: 1px solid #d90429;
  background: none;
  color: #d90429;
  font-size: 13px;
  cursor: pointer;
  font-weight: var(--fw-medium);
  transition: all 0.15s;
  &:hover {
    background: #d90429;
    color: #fff;
  }
}

.detail-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1px;
  background: var(--border-light);
  border: 1px solid var(--border-light);
  margin-bottom: 40px;
}

.detail-stat {
  background: var(--bg-page);
  padding: 24px;
  text-align: center;
  .stat-label {
    font-size: 11px;
    letter-spacing: 0.15em;
    color: var(--text-3);
    display: block;
    margin-bottom: 8px;
  }
  .stat-value {
    font-size: 24px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
  }
}

.detail-section {
  margin-bottom: 40px;

  h4 {
    font-size: 16px;
    color: var(--text-1);
    font-weight: var(--fw-bold);
    margin: 0 0 16px;
    letter-spacing: var(--tracking-tight);
  }
}

.member-list {
  border-top: 1px solid var(--border-light);
}

.member-row {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 0;
  border-bottom: 1px solid var(--border-light);

  .member-name {
    flex: 1;
    min-width: 0;
    overflow-wrap: anywhere;
    font-size: 14px;
    color: var(--text-1);
    font-weight: var(--fw-medium);
  }
  .member-contribution {
    font-size: 13px;
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
  }
  .member-status {
    font-size: 12px;
    color: var(--text-3);
    &.studied {
      color: #0e9384;
    }
  }
}

.invite-box {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 0;
  border-top: 1px solid var(--border-light);

  code {
    font-size: 20px;
    letter-spacing: 0.16em;
    color: var(--text-1);
    font-weight: var(--fw-bold);
    background: var(--bg-soft);
    padding: 6px 12px;
  }
  .invite-hint {
    font-size: var(--fs-small);
    color: var(--text-3);
  }
}

.no-data {
  font-size: var(--fs-small);
  color: var(--text-3);
  padding: 16px 0;
}

/* 弹窗 */
.modal-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.15);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 200;
}

.modal-card {
  background: var(--bg-page);
  padding: 40px;
  max-width: 420px;
  width: 90%;

  h3 {
    font-size: 22px;
    color: var(--text-1);
    margin: 0 0 28px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  .form-group {
    margin-bottom: 20px;
    label {
      display: block;
      font-size: 13px;
      color: var(--text-2);
      margin-bottom: 8px;
      font-weight: var(--fw-medium);
    }
    input {
      width: 100%;
      padding: 10px 0;
      border: none;
      border-bottom: 1px solid var(--border-light);
      font-size: 15px;
      color: var(--text-1);
      outline: none;
      background: transparent;
      font-family: inherit;
      &:focus {
        border-bottom-color: var(--text-1);
      }
      &::placeholder {
        color: var(--text-4);
      }
    }
  }

  .modal-actions {
    display: flex;
    gap: 12px;
    margin-top: 32px;
  }

  .form-error {
    font-size: 13px;
    color: #d90429;
    margin-top: 12px;
  }
}

.no-group {
  padding: 64px 0;
  text-align: center;
  p {
    font-size: var(--fs-body);
    color: var(--text-3);
    margin: 0;
  }
  .sub {
    margin-top: 8px;
    font-size: var(--fs-small);
  }
}

.loading {
  padding: 32px 0;
  text-align: center;
  font-size: var(--fs-link);
  color: var(--text-3);
}

@media (max-width: 768px) {
  .detail-stats {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
