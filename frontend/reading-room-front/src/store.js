import { computed, reactive } from 'vue'
import http from './api'

export const state = reactive({
  user: null,
  businessTime: '',
  clockRevision: 0
})

export function setUser(user) {
  state.user = user
}

export function logout() {
  state.user = null
}

export const isManager = computed(
  () => state.user?.role === 'MANAGER'
)

export const isMember = computed(() => !!state.user && state.user.role === 'MEMBER')

/** 重新拉一次本人信息，保证信用分、余额是最新的。 */
export async function refreshUser() {
  const previous = state.user
  const me = await http.get('/users/me')
  if (state.user === previous) setUser(me)
  return me
}

export async function refreshClock() {
  const clock = await http.get('/clock')
  state.businessTime = clock.businessTime
  return clock
}

export function statusText(status) {
  return (
    {
      FREE: '空闲',
      RESERVED: '已预约',
      IN_USE: '使用中',
      TEMP_LEAVE: '暂离中',
      MAINTENANCE: '维护'
    }[status] || status
  )
}
