import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import {
  fetchCurrentUser,
  login as loginApi,
  register as registerApi,
  type LoginPayload,
  type RegisterPayload,
  type UserProfile,
} from '@/api/auth'

export const useUserStore = defineStore(
  'user',
  () => {
    const token = ref('')
    const profile = ref<UserProfile | null>(null)

    const isLoggedIn = computed(() => Boolean(token.value))
    const displayName = computed(
      () => profile.value?.nickname || profile.value?.username || '',
    )
    const isAdmin = computed(() => (profile.value?.role || '').toUpperCase() === 'ADMIN')

    const setSession = (newToken: string, user: UserProfile) => {
      token.value = newToken
      profile.value = user
    }

    const login = async (payload: LoginPayload) => {
      const data = await loginApi(payload)
      setSession(data.token, data.user)
      return data
    }

    const register = async (payload: RegisterPayload) => {
      return registerApi(payload)
    }

    const loadProfile = async () => {
      if (!token.value) {
        return null
      }
      profile.value = await fetchCurrentUser()
      return profile.value
    }

    const logout = () => {
      token.value = ''
      profile.value = null
    }

    return {
      token,
      profile,
      isLoggedIn,
      displayName,
      isAdmin,
      login,
      register,
      loadProfile,
      logout,
      setSession,
    }
  },
  {
    persist: {
      key: 'ai-legal-advisor-user',
      pick: ['token', 'profile'],
    },
  },
)
