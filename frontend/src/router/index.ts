import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import InterviewRoomView from '../views/InterviewRoomView.vue'
import ReportView from '../views/ReportView.vue'
import GrowthView from '../views/GrowthView.vue'
import QuestionBankView from '../views/QuestionBankView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/interview', name: 'interview', component: InterviewRoomView },
    { path: '/report/:sessionId?', name: 'report', component: ReportView },
    { path: '/growth', name: 'growth', component: GrowthView },
    { path: '/questions', name: 'questions', component: QuestionBankView }
  ]
})

export default router
