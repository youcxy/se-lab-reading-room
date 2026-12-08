<script>
const importedPasswords = new Map()
</script>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import { setUser } from '../store'

const router = useRouter()
const quickLoginEnabled = import.meta.env.DEV || import.meta.env.VITE_STUDYROOM_DEMO === 'true'
const form = reactive({ login: '', password: '' })
const loading = ref(false)
const passwordFile = ref(null)
const importedCount = ref(importedPasswords.size)

const demoAccounts = [
  { login: 's001', label: '张三（自习人员）' },
  { login: 's002', label: '李四（普通自习人员）' },
  { login: 's003', label: '王五（月卡有效期内）' },
  { login: 's004', label: '赵六（今天有包天卡）' },
  { login: 's005', label: '钱七（信用 55，不能预约）' },
  { login: 's006', label: '负余额测试（不能预约）' },
  { login: 'm001', label: '店长（单价、投诉、看板）' },
  { login: 'a001', label: '管理员（维护座位）' }
]

async function submit() {
  loading.value = true
  try {
    const user = await http.post('/auth/login', { login: form.login, password: form.password })
    setUser(user)
    ElMessage.success(`欢迎，${user.displayName}`)
    router.push('/seats')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function quick(login) {
  form.login = login
  form.password = importedPasswords.get(login) || ''
  if (form.password || !quickLoginEnabled) return
  form.password = '123456'
  submit()
}

async function importPasswords(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  try {
    if (file.size > 4096) throw new Error('请选择之前保存的演示账号密码文件')
    const knownAccounts = new Set(demoAccounts.map(({ login }) => login))
    const passwords = new Map()
    for (const line of (await file.text()).split(/\r?\n/)) {
      const separator = line.indexOf(':')
      if (separator < 0) continue
      const login = line.slice(0, separator).trim()
      const password = line.slice(separator + 1).trim()
      if (knownAccounts.has(login) && password) passwords.set(login, password)
    }
    if (passwords.size === 0) throw new Error('文件里没有找到试用账号密码')
    importedPasswords.clear()
    for (const [login, password] of passwords) importedPasswords.set(login, password)
    importedCount.value = importedPasswords.size
    form.password = importedPasswords.get(form.login) || ''
    ElMessage.success(`已导入 ${importedCount.value} 个试用账号的密码`)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function clearPasswords() {
  importedPasswords.clear()
  importedCount.value = 0
  form.password = ''
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <h2>智能共享自习室管理系统</h2>
      <p class="sub">项目编号 26 · 软件工程实验 · 课程原型</p>

      <el-form :model="form" label-width="72px" @submit.prevent="submit">
        <el-form-item label="账号">
          <el-input v-model="form.login" autocomplete="username" placeholder="例如 s001" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" autocomplete="current-password" type="password" show-password placeholder="请输入密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">登录</el-button>
        </el-form-item>
      </el-form>

      <el-divider>{{ quickLoginEnabled ? '一键用演示账号登录' : '可选试用账号' }}</el-divider>
      <div class="quick">
        <el-button v-for="acc in demoAccounts" :key="acc.login" size="small" @click="quick(acc.login)">
          {{ acc.label }}
        </el-button>
      </div>
      <div v-if="!quickLoginEnabled" class="import-options">
        <input ref="passwordFile" type="file" accept=".txt,text/plain" hidden @change="importPasswords" />
        <el-button size="small" @click="passwordFile.click()">导入演示密码</el-button>
        <el-button v-if="importedCount" size="small" @click="clearPasswords">清除已导入密码</el-button>
        <p>{{ importedCount ? '点选试用账号即可填入密码。' : '导入演示账号密码文件后，点选账号即可填入密码。' }}</p>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.login-wrap {
  display: flex;
  justify-content: center;
  padding-top: 48px;
}
.login-card {
  width: 560px;
}
h2 {
  margin: 8px 0 4px;
  text-align: center;
  color: #303133;
}
.sub {
  text-align: center;
  color: #909399;
  margin-top: 0;
  margin-bottom: 20px;
}
.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.quick .el-button {
  margin-left: 0;
}
.import-options {
  margin-top: 16px;
}
.import-options p {
  margin-bottom: 0;
  color: #606266;
  font-size: 13px;
}
</style>
