<script setup lang="ts">
/** 管理员 LLM 工作台：维护厂商配置、设默认、测连通。编辑时 Key 留空表示不改。 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppPageShell from '@/components/AppPageShell.vue'
import {
  createLlmProvider,
  deleteLlmProvider,
  fetchLlmPresets,
  fetchLlmProviders,
  setDefaultLlmProvider,
  testLlmProvider,
  updateLlmProvider,
  type LlmProvider,
  type LlmVendorPreset,
} from '@/api/llm'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const drawerVisible = ref(false)
const editingId = ref<number | null>(null)
const providers = ref<LlmProvider[]>([])
const presets = ref<LlmVendorPreset[]>([])

const form = reactive({
  code: '',
  name: '',
  vendor: 'DEEPSEEK',
  baseUrl: '',
  apiKey: '',
  model: '',
  enabled: true,
  isDefault: false,
  sortOrder: 0,
})

const drawerTitle = computed(() => (editingId.value ? '编辑厂商配置' : '新增厂商配置'))

const load = async () => {
  loading.value = true
  try {
    const [list, presetList] = await Promise.all([fetchLlmProviders(), fetchLlmPresets()])
    providers.value = list
    presets.value = presetList
  } finally {
    loading.value = false
  }
}

const applyVendorPreset = (vendor: string) => {
  const preset = presets.value.find((p) => p.code === vendor)
  if (!preset) return
  // 【学习】编辑已有配置时，已填的 baseUrl/model 不要被厂商预设覆盖
  if (!form.baseUrl || editingId.value == null) {
    form.baseUrl = preset.defaultBaseUrl || form.baseUrl
  }
  if (!form.model || editingId.value == null) {
    form.model = preset.defaultModel || form.model
  }
  if (!form.name) {
    form.name = preset.label
  }
  if (!form.code) {
    form.code = vendor.toLowerCase()
  }
}

const openCreate = () => {
  editingId.value = null
  form.code = 'deepseek'
  form.name = 'DeepSeek'
  form.vendor = 'DEEPSEEK'
  form.baseUrl = ''
  form.apiKey = ''
  form.model = ''
  form.enabled = true
  form.isDefault = providers.value.length === 0
  form.sortOrder = 0
  applyVendorPreset('DEEPSEEK')
  drawerVisible.value = true
}

const openEdit = (row: LlmProvider) => {
  editingId.value = row.id
  form.code = row.code
  form.name = row.name
  form.vendor = row.vendor
  form.baseUrl = row.baseUrl
  // 【学习】编辑时不回填密钥，留空表示不改；避免把掩码当新 Key 提交
  form.apiKey = ''
  form.model = row.model
  form.enabled = row.enabled
  form.isDefault = row.isDefault
  form.sortOrder = row.sortOrder
  drawerVisible.value = true
}

const handleSave = async () => {
  if (!form.code.trim() || !form.name.trim() || !form.baseUrl.trim() || !form.model.trim()) {
    ElMessage.warning('请填写编码、名称、baseUrl、模型')
    return
  }
  if (editingId.value == null && form.vendor !== 'CUSTOM' && !form.apiKey.trim()) {
    ElMessage.warning('请填写 API Key')
    return
  }
  saving.value = true
  try {
    const payload = {
      code: form.code.trim(),
      name: form.name.trim(),
      vendor: form.vendor,
      baseUrl: form.baseUrl.trim(),
      apiKey: form.apiKey.trim() || undefined, // 【学习】空串改成 undefined，配合后端「留空不改」
      model: form.model.trim(),
      enabled: form.enabled,
      isDefault: form.isDefault,
      sortOrder: form.sortOrder,
    }
    if (editingId.value == null) {
      await createLlmProvider(payload)
      ElMessage.success('已新增')
    } else {
      await updateLlmProvider(editingId.value, payload)
      ElMessage.success('已更新')
    }
    drawerVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row: LlmProvider) => {
  await ElMessageBox.confirm(`确认删除「${row.name}」？`, '删除配置', { type: 'warning' })
  await deleteLlmProvider(row.id)
  ElMessage.success('已删除')
  await load()
}

const handleSetDefault = async (row: LlmProvider) => {
  await setDefaultLlmProvider(row.id)
  ElMessage.success('已设为默认')
  await load()
}

const handleTestSaved = async (row: LlmProvider) => {
  testing.value = true
  try {
    const result = await testLlmProvider({ providerId: row.id })
    ElMessage.success(`连通成功：${result.reply || 'ok'}`)
  } finally {
    testing.value = false
  }
}

const handleTestForm = async () => {
  if (!form.baseUrl.trim() || !form.model.trim()) {
    ElMessage.warning('请先填写 baseUrl 与 model')
    return
  }
  if (!form.apiKey.trim() && editingId.value == null && form.vendor !== 'CUSTOM') {
    ElMessage.warning('测试需填写 API Key')
    return
  }
  testing.value = true
  try {
    const result = await testLlmProvider(
      editingId.value != null && !form.apiKey.trim()
        ? { providerId: editingId.value }
        : {
            baseUrl: form.baseUrl.trim(),
            apiKey: form.apiKey.trim() || undefined,
            model: form.model.trim(),
          },
    )
    ElMessage.success(`连通成功：${result.reply || 'ok'}`)
  } finally {
    testing.value = false
  }
}

onMounted(() => {
  void userStore.loadProfile().catch(() => undefined)
  void load()
})
</script>

<template>
  <AppPageShell
    title="LLM 工作台"
    subtitle="管理员配置 DeepSeek / 通义千问或本地 OpenAI 兼容端点；自定义厂商可不填 Key。聊天页可切换已启用模型。"
  >
    <el-card class="card" shadow="never">
      <template #header>
        <div class="list-header">
          <span>厂商配置</span>
          <div>
            <el-button @click="load">刷新</el-button>
            <el-button type="primary" @click="openCreate">新增</el-button>
          </div>
        </div>
      </template>

      <el-table v-loading="loading" :data="providers" stripe empty-text="暂无配置，将回落 yml/环境变量 DeepSeek">
        <el-table-column prop="name" label="名称" min-width="120" />
        <el-table-column prop="vendorLabel" label="厂商" width="110" />
        <el-table-column prop="model" label="模型" min-width="120" show-overflow-tooltip />
        <el-table-column prop="baseUrl" label="Base URL" min-width="180" show-overflow-tooltip />
        <el-table-column prop="apiKeyMasked" label="API Key" width="130" />
        <el-table-column label="启用" width="72">
          <template #default="{ row }">{{ row.enabled ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column label="默认" width="72">
          <template #default="{ row }">{{ row.isDefault ? '是' : '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="success" :loading="testing" @click="handleTestSaved(row)">测试</el-button>
            <el-button link @click="handleSetDefault(row)">默认</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-drawer v-model="drawerVisible" :title="drawerTitle" size="480px" destroy-on-close>
      <el-form label-width="96px" @submit.prevent>
        <el-form-item label="厂商" required>
          <el-select v-model="form.vendor" style="width: 100%" @change="applyVendorPreset">
            <el-option
              v-for="item in presets"
              :key="item.code"
              :label="item.label"
              :value="item.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="编码" required>
          <el-input v-model="form.code" placeholder="如 deepseek / qwen-plus" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="Base URL" required>
          <el-input v-model="form.baseUrl" placeholder="https://api.deepseek.com" />
        </el-form-item>
        <el-form-item label="模型" required>
          <el-input v-model="form.model" placeholder="deepseek-chat / qwen-plus" />
        </el-form-item>
        <el-form-item label="API Key" :required="!editingId && form.vendor !== 'CUSTOM'">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            :placeholder="editingId ? '留空表示不修改' : (form.vendor === 'CUSTOM' ? '本地服务可留空，也可填自定义 Key' : '必填')"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="设为默认">
          <el-switch v-model="form.isDefault" />
        </el-form-item>
        <el-form-item>
          <el-button :loading="testing" @click="handleTestForm">测试连通</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
        </el-form-item>
      </el-form>
    </el-drawer>
  </AppPageShell>
</template>

<style scoped>
.card {
  margin-bottom: 20px;
}

.list-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
</style>
