import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import App from './App.vue'
import router from './router'
import { logout, refreshUser } from './store'

window.addEventListener('studyroom:unauthorized', () => {
  logout()
  if (router.currentRoute.value.matched.length && router.currentRoute.value.path !== '/login') router.replace('/login')
})

async function start() {
  try {
    await refreshUser()
  } catch {
    // The router displays the login screen without an active session.
  }
  const app = createApp(App)
  app.use(router)
  app.use(ElementPlus, { locale: zhCn })
  app.mount('#app')
}

start()
