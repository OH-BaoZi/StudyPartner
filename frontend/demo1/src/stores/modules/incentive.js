import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { incentiveAPI } from '@/api/modules/incentive'

export const useIncentiveStore = defineStore('incentive', () => {
  const points = ref(null)
  const records = ref([])
  const myGroups = ref([])
  const loading = ref(false)
  const error = ref(null)

  const totalPoints = computed(() => points.value?.totalPoints ?? 0)
  const currentStreak = computed(() => points.value?.currentStreak ?? 0)
  const maxStreak = computed(() => points.value?.maxStreak ?? 0)
  const hasCheckedIn = computed(() => {
    if (!points.value?.lastStudyDate) return false
    const today = new Date().toISOString().slice(0, 10)
    return points.value.lastStudyDate === today
  })

  async function fetchPoints(studentId) {
    if (!studentId) return
    error.value = null
    try {
      const data = await incentiveAPI.getPoints(studentId)
      points.value = data
    } catch (err) {
      error.value = err
    }
  }

  async function fetchRecords(studentId, limit = 20) {
    if (!studentId) return
    try {
      const data = await incentiveAPI.getRecords(studentId, limit)
      records.value = data || []
    } catch {
      records.value = []
    }
  }

  async function checkin(studentId) {
    const data = await incentiveAPI.dailyCheckin(studentId)
    await fetchPoints(studentId)
    return data
  }

  async function fetchMyGroups(studentId) {
    if (!studentId) return
    loading.value = true
    error.value = null
    try {
      const data = await incentiveAPI.getMyGroups(studentId)
      myGroups.value = data || []
    } catch (err) {
      error.value = err
      myGroups.value = []
    } finally {
      loading.value = false
    }
  }

  async function createGroup(studentId, name, description) {
    const data = await incentiveAPI.createGroup({ studentId, name, description })
    await fetchMyGroups(studentId)
    return data
  }

  async function joinGroup(studentId, inviteCode) {
    const data = await incentiveAPI.joinGroup({ studentId, inviteCode })
    await fetchMyGroups(studentId)
    return data
  }

  async function leaveGroup(studentId, groupId) {
    await incentiveAPI.leaveGroup({ studentId, groupId })
    await fetchMyGroups(studentId)
  }

  return {
    points,
    records,
    myGroups,
    loading,
    error,
    totalPoints,
    currentStreak,
    maxStreak,
    hasCheckedIn,
    fetchPoints,
    fetchRecords,
    checkin,
    fetchMyGroups,
    createGroup,
    joinGroup,
    leaveGroup
  }
})
