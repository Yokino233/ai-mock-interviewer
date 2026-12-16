import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import InterviewRoomView from '../views/InterviewRoomView.vue'
import ReportView from '../views/ReportView.vue'
import GrowthView from '../views/GrowthView.vue'
import QuestionBankView from '../views/QuestionBankView.vue'
import LoginView from '../views/LoginView.vue'
import { isLoggedIn } from '../utils/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/interview', name: 'interview', component: InterviewRoomView, meta: { requiresAuth: true } },
    { path: '/report/:sessionId?', name: 'report', component: ReportView },
    { path: '/growth', name: 'growth', component: GrowthView, meta: { requiresAuth: true } },
    { path: '/questions', name: 'questions', component: QuestionBankView }
  ]
})

router.beforeEach((to) => {
  if (to.meta.requiresAuth && !isLoggedIn()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && isLoggedIn()) {
    return { path: '/' }
  }
  return true
})

export default router
