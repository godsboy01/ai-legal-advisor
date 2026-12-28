/**
 * 前端路由：咨询、文献库、工作台、人员管理、登录注册。
 * 守卫先放行公开页，再拦未登录，最后拦非管理员。
 */
import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import ChatView from '@/views/ChatView.vue'
import HomeView from '@/views/HomeView.vue'
import LawLibraryView from '@/views/LawLibraryView.vue'
import LlmWorkbenchView from '@/views/LlmWorkbenchView.vue'
import LoginView from '@/views/LoginView.vue'
import RegisterView from '@/views/RegisterView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      name: 'chat',
      component: ChatView,
      meta: { requiresAuth: true },
    },
    {
      path: '/users',
      name: 'users',
      component: HomeView,
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/law-library',
      name: 'law-library',
      component: LawLibraryView,
      meta: { requiresAuth: true },
    },
    {
      path: '/workbench',
      name: 'workbench',
      component: LlmWorkbenchView,
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { public: true },
    },
    {
      path: '/register',
      name: 'register',
      component: RegisterView,
      meta: { public: true },
    },
  ],
})

router.beforeEach((to) => {
  const userStore = useUserStore()
  // 【学习】先放行公开页；未登录再拦 requiresAuth；管理员页放最后，避免顺序反了误放行
  if (to.meta.public) {
    if (userStore.isLoggedIn && (to.name === 'login' || to.name === 'register')) {
      return { path: '/' }
    }
    return true
  }
  if (to.meta.requiresAuth && !userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !userStore.isAdmin) {
    return { path: '/' }
  }
  return true
})

export default router
