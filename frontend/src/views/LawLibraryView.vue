<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppPageShell from '@/components/AppPageShell.vue'
import {
  deleteLawDocument,
  fetchLawCategories,
  fetchLawDocumentDetail,
  fetchLawDocuments,
  formatFileSize,
  rechunkLawDocument,
  uploadLawDocument,
  type LawCategory,
  type LawDocument,
} from '@/api/knowledge'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const loading = ref(false)
const uploading = ref(false)
const rechunking = ref(false)
const categories = ref<LawCategory[]>([])
const documents = ref<LawDocument[]>([])
const filterCategory = ref('')
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<LawDocument | null>(null)

const form = reactive({
  category: '',
  title: '',
  file: null as File | null,
})

const categoryOptions = computed(() => [{ code: '', label: '全部分类' }, ...categories.value])

const loadCategories = async () => {
  categories.value = await fetchLawCategories()
  if (!form.category && categories.value.length) {
    form.category = categories.value[0]!.code
  }
}

const loadDocuments = async () => {
  loading.value = true
  try {
    documents.value = await fetchLawDocuments(filterCategory.value || undefined)
  } finally {
    loading.value = false
  }
}

const onFileChange = (uploadFile: { raw?: File }) => {
  form.file = uploadFile.raw ?? null
}

const clearFile = () => {
  form.file = null
}

const handleUpload = async () => {
  if (!form.file) {
    ElMessage.warning('请选择 pdf / docx / doc / txt / md 文件')
    return
  }
  if (!form.category) {
    ElMessage.warning('请选择文献分类')
    return
  }
  uploading.value = true
  try {
    await uploadLawDocument(form.file, form.category, form.title || undefined)
    ElMessage.success('已上传并完成切片入库，对话检索可引用')
    form.title = ''
    form.file = null
    await loadDocuments()
  } finally {
    uploading.value = false
  }
}

const openDetail = async (row: LawDocument) => {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await fetchLawDocumentDetail(row.id)
  } finally {
    detailLoading.value = false
  }
}

const handleDelete = async (row: LawDocument) => {
  await ElMessageBox.confirm(`确认删除「${row.title}」及其全部切片？`, '删除文献', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  await deleteLawDocument(row.id)
  ElMessage.success('已删除')
  if (detail.value?.id === row.id) {
    detailVisible.value = false
  }
  await loadDocuments()
}

const handleRechunk = async (row: LawDocument) => {
  await ElMessageBox.confirm(
    `确认按法条策略重新切片「${row.title}」？将替换现有切片并重建检索索引。`,
    '重新切片',
    {
      type: 'warning',
      confirmButtonText: '重切',
      cancelButtonText: '取消',
    },
  )
  rechunking.value = true
  try {
    const updated = await rechunkLawDocument(row.id)
    ElMessage.success(`已重切为 ${updated.chunkCount} 个切片`)
    if (detailVisible.value && detail.value?.id === row.id) {
      detail.value = updated
    }
    await loadDocuments()
  } finally {
    rechunking.value = false
  }
}

onMounted(() => {
  void userStore.loadProfile().catch(() => undefined)
  void loadCategories().then(loadDocuments)
})
</script>

<template>
  <AppPageShell
    title="法律文献知识库"
    subtitle="按分类上传法规/案例文本；优先按「第×条」切片入库，对话时可引用为参考依据。"
  >
    <el-card v-if="userStore.isAdmin" class="card" shadow="never">
      <template #header>分类上传</template>
      <el-form label-width="88px" @submit.prevent>
        <el-form-item label="分类" required>
          <el-select v-model="form.category" placeholder="选择分类" style="width: 240px">
            <el-option
              v-for="item in categories"
              :key="item.code"
              :label="item.label"
              :value="item.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input
            v-model="form.title"
            placeholder="可选；默认用文件名"
            maxlength="120"
            show-word-limit
            style="max-width: 420px"
          />
        </el-form-item>
        <el-form-item label="文件" required>
          <el-upload
            :auto-upload="false"
            :limit="1"
            :on-change="onFileChange"
            :on-remove="clearFile"
            accept=".pdf,.docx,.doc,.txt,.md,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document,text/plain,text/markdown"
          >
            <el-button>选择文件</el-button>
            <template #tip>
              <div class="tip">支持 pdf / Word(docx、doc) / txt / md，最大 10MB</div>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="uploading" @click="handleUpload">上传并入库</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-alert
      v-else
      class="card"
      type="info"
      show-icon
      :closable="false"
      title="只读模式"
      description="仅管理员可上传、重切或删除文献；你可以浏览并在对话中引用。"
    />

    <el-card class="card" shadow="never" v-loading="loading">
      <template #header>
        <div class="list-header">
          <span>文献列表</span>
          <div class="list-actions">
            <el-select
              v-model="filterCategory"
              clearable
              placeholder="按分类筛选"
              style="width: 160px"
              @change="loadDocuments"
            >
              <el-option
                v-for="item in categoryOptions"
                :key="item.code || 'all'"
                :label="item.label"
                :value="item.code"
              />
            </el-select>
            <el-button @click="loadDocuments">刷新</el-button>
          </div>
        </div>
      </template>

      <el-table
        :data="documents"
        stripe
        :empty-text="userStore.isAdmin ? '暂无文献，请先上传' : '暂无文献'"
      >
        <el-table-column prop="id" label="ID" width="72" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="categoryLabel" label="分类" width="110" />
        <el-table-column prop="originalName" label="文件名" min-width="140" show-overflow-tooltip />
        <el-table-column label="大小" width="90">
          <template #default="{ row }">{{ formatFileSize(row.sizeBytes) }}</template>
        </el-table-column>
        <el-table-column prop="chunkCount" label="切片" width="72" />
        <el-table-column prop="createdAt" label="上传时间" min-width="160" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看</el-button>
            <el-button
              v-if="userStore.isAdmin"
              link
              type="warning"
              :loading="rechunking"
              @click="handleRechunk(row)"
            >
              重切
            </el-button>
            <el-button v-if="userStore.isAdmin" link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-drawer v-model="detailVisible" title="文献切片" size="520px" destroy-on-close>
      <div v-loading="detailLoading">
        <template v-if="detail">
          <h3 class="detail-title">{{ detail.title }}</h3>
          <p class="meta">
            {{ detail.categoryLabel }} · {{ detail.originalName }} · {{ detail.chunkCount }} 个切片
          </p>
          <div v-for="chunk in detail.chunks || []" :key="chunk.id" class="chunk">
            <div class="chunk-title">{{ chunk.title }}</div>
            <div class="chunk-source">
              {{ chunk.source }}
              <template v-if="chunk.chunkKind"> · {{ chunk.chunkKind }}</template>
              <template v-if="chunk.articleNo"> · {{ chunk.articleNo }}</template>
            </div>
            <pre class="chunk-body">{{ chunk.content }}</pre>
          </div>
          <el-empty v-if="!(detail.chunks && detail.chunks.length)" description="暂无切片" />
        </template>
      </div>
    </el-drawer>
  </AppPageShell>
</template>

<style scoped>
.card {
  margin-bottom: 20px;
}

.tip {
  margin-top: 6px;
  color: #667085;
  font-size: 12px;
}

.list-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.list-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.detail-title {
  margin: 0 0 8px;
  font-size: 18px;
}

.meta {
  margin: 0 0 16px;
  color: #667085;
  font-size: 13px;
}

.chunk {
  margin-bottom: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid #e5e7eb;
}

.chunk-title {
  font-weight: 600;
  margin-bottom: 4px;
}

.chunk-source {
  font-size: 12px;
  color: #667085;
  margin-bottom: 8px;
}

.chunk-body {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-sans-serif, system-ui, sans-serif;
  font-size: 13px;
  line-height: 1.6;
  color: #1f2937;
}
</style>
