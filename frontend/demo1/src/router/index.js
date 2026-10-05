import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '@/utils/auth'

const routes = [
  {
    path: '/',
    component: () => import('@/layout/DefaultLayout.vue'),
    children: [
      { path: '', name: 'Home', component: () => import('@/views/dashboard/Index.vue') },
      {
        path: 'diagnosis',
        name: 'Diagnosis',
        component: () => import('@/views/diagnosis/Index.vue')
      },
      {
        path: 'diagnosis/result',
        name: 'DiagnosisResult',
        component: () => import('@/views/diagnosis/Result.vue')
      },
      { path: 'chat', name: 'Chat', component: () => import('@/views/chat/Index.vue') },
      {
        path: 'plan/overview',
        name: 'PlanOverview',
        component: () => import('@/views/plan/Overview.vue')
      },
      {
        path: 'plan/detail/:id',
        name: 'PlanDetail',
        component: () => import('@/views/plan/Detail.vue')
      },
      {
        path: 'plan/adjust/:id',
        name: 'PlanAdjust',
        component: () => import('@/views/plan/Adjust.vue')
      },
      {
        path: 'learning/tasks',
        name: 'LearningTasks',
        component: () => import('@/views/learning/Tasks.vue')
      },
      {
        path: 'learning/wrong-questions',
        name: 'WrongQuestions',
        component: () => import('@/views/learning/WrongQuestions.vue')
      },
      {
        path: 'knowledge-graph',
        name: 'KnowledgeGraph',
        component: () => import('@/views/learning/KnowledgeGraph.vue')
      },
      {
        path: 'learning/vocabulary',
        name: 'Vocabulary',
        component: () => import('@/views/learning/Vocabulary.vue')
      },
      {
        path: 'learning/listening',
        name: 'Listening',
        component: () => import('@/views/learning/Listening.vue')
      },
      {
        path: 'learning/speaking',
        name: 'Speaking',
        component: () => import('@/views/learning/Speaking.vue')
      },
      {
        path: 'learning/reading',
        name: 'Reading',
        component: () => import('@/views/learning/Reading.vue')
      },
      {
        path: 'learning/grammar',
        name: 'Grammar',
        component: () => import('@/views/learning/Grammar.vue')
      },
      {
        path: 'learning/writing',
        name: 'Writing',
        component: () => import('@/views/learning/Writing.vue')
      },
      {
        path: 'learning/translation',
        name: 'Translation',
        component: () => import('@/views/learning/Translation.vue')
      },
      {
        path: 'learning/report',
        name: 'LearningReport',
        component: () => import('@/views/learning/Report.vue')
      },
      { path: 'points', name: 'Points', component: () => import('@/views/Points.vue') },
      { path: 'group', name: 'Group', component: () => import('@/views/Group.vue') },
      { path: 'profile', name: 'Profile', component: () => import('@/views/profile/Index.vue') }
    ]
  },
  // 独立登录/注册页（可选，仍保留）
  {
    path: '/auth',
    component: () => import('@/layout/AuthLayout.vue'),
    children: [
      { path: 'login', name: 'LoginPage', component: () => import('@/views/auth/Login.vue') },
      {
        path: 'register',
        name: 'RegisterPage',
        component: () => import('@/views/auth/Register.vue')
      }
    ]
  },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFound.vue') }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  if (to.name === 'Profile' && !getToken()) {
    return '/'
  }
})

export default router
