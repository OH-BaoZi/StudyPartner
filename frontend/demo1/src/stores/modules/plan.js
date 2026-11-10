// @ts-check
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { planAPI } from '@/api/modules/plan'

export const usePlanStore = defineStore('plan', () => {
  // 当前活跃计划
  const currentPlan = ref(/** @type {import('@/types/learning').LearningPlan | null} */ (null))
  const recommendationEvidence = computed(() => {
    try { return currentPlan.value?.planJson ? JSON.parse(currentPlan.value.planJson).recommendationEvidence || null : null }
    catch { return null }
  })
  // 时间轴任务（今日计划）
  const timeSlots = ref(/** @type {import('@/types/learning').TimeSlot[]} */ ([
    { id: 'slot-1', label: '08:00', items: [] },
    { id: 'slot-2', label: '09:30', items: [] },
    { id: 'slot-3', label: '11:00', items: [] },
    { id: 'slot-4', label: '14:00', items: [] },
    { id: 'slot-5', label: '15:30', items: [] },
    { id: 'slot-6', label: '19:00', items: [] }
  ]))
  // 计划是否已保存（无未保存的修改）
  const planSaved = ref(false)
  const loading = ref(false)
  const error = ref(/** @type {unknown} */ (null))
  const aiGenerating = ref(false)

  // 今日任务完成状态 key = `${slotId}|${moduleId}`
  // 按日期存 localStorage，次日自动重置
  const todayKey = () => `plan:completed:${new Date().toISOString().slice(0, 10)}`
  const completedItemKeys = ref(new Set())

  const persistCompleted = () => {
    try {
      localStorage.setItem(todayKey(), JSON.stringify([...completedItemKeys.value]))
    } catch { /* 忽略本地存储写入失败 */ }
  }

  const hydrateCompleted = () => {
    try {
      const raw = localStorage.getItem(todayKey())
      if (!raw) {
        completedItemKeys.value = new Set()
        return
      }
      const stored = new Set(JSON.parse(raw))
      // 只保留当前时间轴里真实存在的 item，清洗过期
      const valid = new Set()
      timeSlots.value.forEach((slot) => {
        slot.items.forEach((item) => {
          const k = `${slot.id}|${item.moduleId}`
          if (stored.has(k)) valid.add(k)
        })
      })
      completedItemKeys.value = valid
    } catch {
      completedItemKeys.value = new Set()
    }
  }

  const isItemCompleted = (slotId, moduleId) => completedItemKeys.value.has(`${slotId}|${moduleId}`)

  const toggleItemComplete = (slotId, moduleId) => {
    const k = `${slotId}|${moduleId}`
    const next = new Set(completedItemKeys.value)
    if (next.has(k)) next.delete(k)
    else next.add(k)
    completedItemKeys.value = next
    persistCompleted()
  }

  const setItemComplete = (slotId, moduleId, done = true) => {
    const k = `${slotId}|${moduleId}`
    const next = new Set(completedItemKeys.value)
    if (done) next.add(k)
    else next.delete(k)
    completedItemKeys.value = next
    persistCompleted()
  }

  // 统计
  const totalTasks = computed(() => timeSlots.value.reduce((s, slot) => s + slot.items.length, 0))
  const totalDuration = computed(() =>
    timeSlots.value.reduce((s, slot) => s + slot.items.reduce((a, b) => a + b.duration, 0), 0)
  )
  const completedCount = computed(() => {
    let n = 0
    timeSlots.value.forEach((slot) => {
      slot.items.forEach((item) => {
        if (completedItemKeys.value.has(`${slot.id}|${item.moduleId}`)) n++
      })
    })
    return n
  })
  const pendingCount = computed(() => totalTasks.value - completedCount.value)
  const completedDuration = computed(() => {
    let m = 0
    timeSlots.value.forEach((slot) => {
      slot.items.forEach((item) => {
        if (completedItemKeys.value.has(`${slot.id}|${item.moduleId}`)) m += item.duration
      })
    })
    return m
  })

  // 加载今日计划
  const loadTodayPlan = async (studentId) => {
    loading.value = true
    error.value = null
    try {
      const plan = await planAPI.getTodayPlan(studentId)
      if (plan) {
        currentPlan.value = plan
        parsePlanToTimeline(plan)
        planSaved.value = true
      } else {
        currentPlan.value = null
        clearTimeline()
        planSaved.value = false
      }
    } catch (err) {
      console.error('加载今日计划失败:', err)
      error.value = err
      currentPlan.value = null
      clearTimeline()
      planSaved.value = false
    } finally {
      loading.value = false
    }
  }

  // type → category 映射
  const typeToCategory = {
    VOCABULARY: 'vocab',
    LISTENING: 'listen',
    SPEAKING: 'speak',
    READING: 'read',
    GRAMMAR: 'grammar',
    WRITING: 'write'
  }

  // 解析 planJson 填充时间轴
  const parsePlanToTimeline = (plan) => {
    clearTimeline()
    completedItemKeys.value = new Set()
    if (!plan.planJson) {
      hydrateCompleted()
      return
    }
    try {
      const planData = JSON.parse(plan.planJson)

      // 格式1: schedule 数组（手动拖拽保存的格式）
      if (Array.isArray(planData.schedule)) {
        planData.schedule.forEach((task) => {
          const targetSlot = timeSlots.value.find((s) => s.label === task.time)
          if (targetSlot) {
            targetSlot.items.push({
              category: task.category || 'vocab',
              moduleId: task.moduleId || task.id,
              name: task.name || task.taskTitle,
              duration: task.duration || 30,
              recommendationEvidence: task.recommendationEvidence,
              difficulty: task.difficulty || '中级'
            })
          }
        })
        return
      }

      // 格式2: weeklyPlans（AI 生成的格式）
      if (Array.isArray(planData.weeklyPlans) && planData.weeklyPlans.length) {
        // 取第一周的任务
        const week1 = planData.weeklyPlans[0]
        const tasks = Array.isArray(week1?.tasks) ? week1.tasks : []
        // 按顺序分配到时间轴的6个时间段
        tasks.forEach((task, idx) => {
          const slotIdx = idx % timeSlots.value.length
          const category = typeToCategory[task.type] || 'vocab'
          timeSlots.value[slotIdx].items.push({
            category,
            moduleId: `${category}-${idx}`,
            name: task.detail || task.taskTitle || '学习任务',
            duration: task.duration || 20,
            recommendationEvidence: task.recommendationEvidence,
            difficulty: '中级'
          })
        })
        return
      }

      // 格式3: tasks 数组
      if (Array.isArray(planData.tasks)) {
        planData.tasks.forEach((task, idx) => {
          const slotIdx = idx % timeSlots.value.length
          timeSlots.value[slotIdx].items.push({
            category: typeToCategory[task.type] || task.category || 'vocab',
            moduleId: task.id || `task-${idx}`,
            name: task.detail || task.name || task.taskTitle || '学习任务',
            duration: task.duration || 20,
            recommendationEvidence: task.recommendationEvidence,
            difficulty: '中级'
          })
        })
      }
    } catch (e) {
      console.error('解析计划JSON失败:', e)
    } finally {
      hydrateCompleted()
    }
  }

  // 清空时间轴
  const clearTimeline = () => {
    timeSlots.value.forEach((slot) => (slot.items = []))
  }

  // 解析完后恢复完成态（必须在 items push 之后调用）
  const restoreCompleted = () => hydrateCompleted()

  // 标记为已修改（未保存）
  const markModified = () => {
    planSaved.value = false
  }

  // AI 智能生成计划
  const generateByAI = async (studentId, examType) => {
    if (aiGenerating.value) return null
    aiGenerating.value = true
    try {
      const newPlan = await planAPI.generate({
        studentId,
        targetExam: examType || 'GENERAL',
        targetScore: null,
        deadline: new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10)
      })
      currentPlan.value = newPlan
      parsePlanToTimeline(newPlan)
      planSaved.value = true
      return newPlan
    } catch (err) {
      console.error(err)
      throw err
    } finally {
      aiGenerating.value = false
    }
  }

  // 保存调整后的计划
  const savePlan = async (studentId, examType) => {
    const scheduleData = []
    timeSlots.value.forEach((slot) => {
      slot.items.forEach((item) => {
        scheduleData.push({
          time: slot.label,
          category: item.category,
          moduleId: item.moduleId,
          name: item.name,
          duration: item.duration
        })
      })
    })
    const plan = await planAPI.generate({
      studentId,
      targetExam: examType || 'GENERAL',
      targetScore: null,
      deadline: new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10),
      schedule: scheduleData
    })
    currentPlan.value = plan
    parsePlanToTimeline(plan)
    planSaved.value = true
    return plan
  }

  return {
    recommendationEvidence,
    currentPlan,
    timeSlots,
    planSaved,
    loading,
    error,
    aiGenerating,
    completedItemKeys,
    totalTasks,
    totalDuration,
    completedCount,
    pendingCount,
    completedDuration,
    isItemCompleted,
    toggleItemComplete,
    setItemComplete,
    loadTodayPlan,
    parsePlanToTimeline,
    clearTimeline,
    restoreCompleted,
    markModified,
    generateByAI,
    savePlan
  }
})
