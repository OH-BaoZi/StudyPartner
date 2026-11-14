import { computed, onScopeDispose, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { diagnosisAPI } from '@/api/modules/diagnosis'
import { learningAPI } from '@/api/modules/learning'
import { useStudentStore } from './student'
import { profileAbilities } from '@/utils/abilityProfile'
import { personalAbilityKnowledge } from '@/utils/abilityKnowledge'
import { subscribeLearningUpdates } from '@/utils/learningUpdates'
import type { AbilityLearningRecord, AbilityPlanProgress } from '@/types/ability'
import type { LoadState, StudentProfile } from '@/types/learning'

export const useLearningProfileStore = defineStore('learningProfile', () => {
  const student = useStudentStore()
  const profile = ref<StudentProfile | null>(null)
  const progress = ref<AbilityPlanProgress | null>(null)
  const records = ref<AbilityLearningRecord[]>([])
  const states = ref<Record<'profile' | 'progress' | 'records', LoadState>>({
    profile: 'idle',
    progress: 'idle',
    records: 'idle'
  })
  const lastSyncedAt = ref(0)
  const lastAttemptAt = ref(0)
  const abilities = computed(() => profileAbilities(profile.value))
  const knowledgeBranches = computed(() =>
    personalAbilityKnowledge(profile.value, records.value, student.getUserId || undefined)
  )
  const loading = computed(() => Object.values(states.value).some((state) => state === 'loading'))
  let version = 0
  let inFlight: Promise<void> | null = null
  let controller: AbortController | null = null
  let consumers = 0
  let dirty = false

  function refresh(): Promise<void> {
    if (!student.isLoggedIn || !student.getUserId) return Promise.resolve()
    if (inFlight) return inFlight
    const studentId = student.getUserId
    const token = student.token
    const currentVersion = ++version
    dirty = false
    controller = new AbortController()
    const config = { signal: controller.signal, skipErrorMessage: true }
    lastAttemptAt.value = Date.now()
    states.value = {
      profile: 'loading',
      progress: 'loading',
      records: 'loading'
    }
    inFlight = (async () => {
      const [profileResult, progressResult, recordsResult] =
        await Promise.allSettled([
          diagnosisAPI.getProfile(studentId, config),
          learningAPI.getActivePlanOverview(studentId, config),
          learningAPI.getRecords(studentId, 30, config)
        ])
      // 账号切换或退出后，旧请求不得回填到新会话。
      if (version !== currentVersion || student.getUserId !== studentId || student.token !== token)
        return
      // 本轮读取期间已保存新学情时，丢弃旧响应，交由补读取得最新结果。
      if (dirty) return
      if (profileResult.status === 'fulfilled') {
        profile.value = profileResult.value || null
        states.value.profile = 'ready'
      } else {
        profile.value = null
        states.value.profile = 'error'
      }
      if (progressResult.status === 'fulfilled') {
        progress.value = progressResult.value || null
        states.value.progress = 'ready'
      } else if (
        (progressResult.reason?.status || progressResult.reason?.response?.status) === 404
      ) {
        // 尚未制定计划是有效空状态。
        progress.value = null
        states.value.progress = 'ready'
      } else states.value.progress = 'error'
      if (recordsResult.status === 'fulfilled') {
        records.value = Array.isArray(recordsResult.value)
          ? recordsResult.value.filter((record) => record?.studentId === studentId)
          : []
        states.value.records = 'ready'
      } else states.value.records = 'error'
      if (
        states.value.profile === 'ready' &&
        states.value.progress === 'ready' &&
        states.value.records === 'ready'
      )
        lastSyncedAt.value = Date.now()
    })().finally(() => {
      if (version !== currentVersion) return
      inFlight = null
      // 提交可能发生在本轮读取过程中，完成后补读一次，避免把较早结果当成最新数据。
      if (dirty && consumers > 0) {
        dirty = false
        return refresh()
      }
    })
    return inFlight
  }

  function activate() {
    consumers++
    void refresh()
    return () => {
      consumers = Math.max(0, consumers - 1)
    }
  }

  const unsubscribe = subscribeLearningUpdates(() => {
    // 诊断页可能没有画像订阅者，但离开计划页前的旧读取仍在途中。
    // 保留失效标记，重新进入时必须在旧读取结束后补读最新结果。
    dirty = true
    if (consumers > 0 && !inFlight) void refresh()
  })

  watch(
    () => [student.getUserId, student.token],
    () => {
      version++
      controller?.abort()
      inFlight = null
      dirty = false
      profile.value = null
      progress.value = null
      records.value = []
      lastSyncedAt.value = 0
      lastAttemptAt.value = 0
      states.value = { profile: 'idle', progress: 'idle', records: 'idle' }
      if (consumers > 0) void refresh()
    },
    { flush: 'sync' }
  )

  onScopeDispose(() => {
    version++
    controller?.abort()
    unsubscribe()
  })

  return {
    profile,
    progress,
    records,
    knowledgeBranches,
    states,
    abilities,
    loading,
    lastSyncedAt,
    lastAttemptAt,
    refresh,
    activate
  }
})
