// @ts-check
import { defineStore } from 'pinia'
import { ref, computed, watch, onScopeDispose } from 'vue'
import { learningAPI } from '@/api/modules/learning'
import { planAPI } from '@/api/modules/plan'
import { useStudentStore } from './student'
import { localDateKey, todayPlanTasks, planTaskVersion } from '@/utils/planCalendar'

export const usePlanStore = defineStore('plan', () => {
  const student = useStudentStore()
  let loadSequence = 0
  const taskVersion = ref('')
  const calendarDay = ref(localDateKey())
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

  // 完成状态只来自服务端提交记录。
  const completedItemKeys = ref(new Set())
  const recordedMinutes = ref(0)
  const hydrateCompleted = () => {}
  const isItemCompleted = (slotId, moduleId) => completedItemKeys.value.has(`${slotId}|${moduleId}`)
  const toggleItemComplete = () => {}
  const setItemComplete = () => loadTodayPlan(student.getUserId)

  const applyServerTasks = (response) => {
    clearTimeline()
    recordedMinutes.value = response?.recordedMinutes || 0
    for (const task of response?.tasks || []) {
      let data = {}
      try { data = JSON.parse(task.taskData || '{}') } catch { /* 兼容旧任务 */ }
      const time = data.time || '08:00'
      let slot = timeSlots.value.find(value => value.label === time)
      if (!slot) {
        slot = { id: `time-${time}`, label: time, items: [] }
        timeSlots.value.push(slot)
      }
      const item = {
        taskId: task.id, taskType: task.taskType, moduleId: `task-${task.id}`,
        category: typeToCategory[task.taskType], name: task.taskTitle,
        duration: task.estimatedMinutes, status: task.status,
        recommendationEvidence: data.recommendationEvidence
      }
      slot.items.push(item)
      if (task.status === 'COMPLETED') completedItemKeys.value.add(`${slot.id}|${item.moduleId}`)
    }
    timeSlots.value.sort((a, b) => a.label.localeCompare(b.label))
  }

  // 常驻页面跨午夜、电脑休眠后也按当天日历刷新，避免昨天的勾选写入今天。
  const refreshCalendar = () => {
    const day = localDateKey()
    if (day === calendarDay.value) return
    calendarDay.value = day
    clearTimeline()
    if (currentPlan.value && planSaved.value) loadTodayPlan(student.getUserId)
    else hydrateCompleted()
  }
  const calendarTimer = setInterval(refreshCalendar, 30000)
  if (typeof document !== 'undefined') document.addEventListener('visibilitychange', refreshCalendar)
  onScopeDispose(() => {
    clearInterval(calendarTimer)
    if (typeof document !== 'undefined') document.removeEventListener('visibilitychange', refreshCalendar)
  })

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
  const completedDuration = computed(() => recordedMinutes.value)

  // 加载今日计划
  const loadTodayPlan = async (studentId) => {
    const sequence = ++loadSequence
    if (String(currentPlan.value?.studentId || '') !== String(studentId)) {
      currentPlan.value = null
      clearTimeline()
    }
    loading.value = true
    error.value = null
    try {
      const [plan, response] = await Promise.all([planAPI.getTodayPlan(studentId), learningAPI.getTodayTasks()])
      if (sequence !== loadSequence || studentId !== student.getUserId) return
      if (plan) {
        currentPlan.value = plan
        applyServerTasks(response)
        planSaved.value = true
      } else {
        currentPlan.value = null
        clearTimeline()
        planSaved.value = false
      }
    } catch (err) {
      if (sequence !== loadSequence || studentId !== student.getUserId) return
      console.error('加载今日计划失败:', err)
      error.value = err
      currentPlan.value = null
      clearTimeline()
      planSaved.value = false
    } finally {
      if (sequence === loadSequence) loading.value = false
    }
  }

  // type → category 映射
  const typeToCategory = {
    VOCABULARY: 'vocab',
    LISTENING: 'listen',
    SPEAKING: 'speak',
    READING: 'read',
    GRAMMAR: 'grammar',
    WRITING: 'write',
    TRANSLATION: 'write'
  }

  // 解析 planJson 填充时间轴
  const parsePlanToTimeline = (plan) => {
    calendarDay.value = localDateKey()
    clearTimeline()
    currentPlan.value = plan
    completedItemKeys.value = new Set()
    if (!plan.planJson) {
      hydrateCompleted()
      return
    }
    try {
      const planData = JSON.parse(plan.planJson)
      taskVersion.value = planTaskVersion(planData)

      // 格式1: schedule 数组（手动拖拽保存的格式）
      if (Array.isArray(planData.schedule)) {
        todayPlanTasks(planData, plan).forEach((task) => {
          let targetSlot = timeSlots.value.find((s) => s.label === task.time)
          if (!targetSlot && /^(?:[01]\d|2[0-3]):[0-5]\d$/.test(task.time)) {
            targetSlot = { id: `time-${task.time}`, label: task.time, items: [] }
            timeSlots.value.push(targetSlot)
            timeSlots.value.sort((a, b) => a.label.localeCompare(b.label))
          }
          if (targetSlot) {
            targetSlot.items.push({
              category: task.category || 'vocab',
              moduleId: targetSlot.items.some(item => item.moduleId === (task.moduleId || task.id))
                ? `${task.moduleId || task.id}-${targetSlot.items.length}` : task.moduleId || task.id,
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
        const tasks = todayPlanTasks(planData, plan)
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
        todayPlanTasks(planData, plan).forEach((task, idx) => {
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
    timeSlots.value = timeSlots.value.filter(slot => slot.id.startsWith('slot-'))
    completedItemKeys.value = new Set()
    recordedMinutes.value = 0
  }

  watch(() => student.getUserId, () => {
    ++loadSequence
    currentPlan.value = null
    taskVersion.value = ''
    clearTimeline()
    planSaved.value = false
    loading.value = false
  }, { flush: 'sync' })

  // 解析完后恢复完成态（必须在 items push 之后调用）
  const restoreCompleted = () => hydrateCompleted()

  // 标记为已修改（未保存）
  const markModified = () => {
    planSaved.value = false
  }

  // AI 智能生成计划
  const generateByAI = async (studentId, examType) => {
    if (aiGenerating.value) return null
    const sequence = ++loadSequence
    aiGenerating.value = true
    try {
      const newPlan = await planAPI.generate({
        studentId,
        targetExam: examType || 'GENERAL',
        targetScore: null,
        deadline: new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10)
      })
      if (sequence !== loadSequence || studentId !== student.getUserId) return null
      const response = await learningAPI.getTodayTasks()
      if (sequence !== loadSequence || studentId !== student.getUserId) return null
      currentPlan.value = newPlan
      applyServerTasks(response)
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
    const sequence = ++loadSequence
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
    if (sequence !== loadSequence || studentId !== student.getUserId) return null
    const response = await learningAPI.getTodayTasks()
    if (sequence !== loadSequence || studentId !== student.getUserId) return null
    currentPlan.value = plan
    applyServerTasks(response)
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
