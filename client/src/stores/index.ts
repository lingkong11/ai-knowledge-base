/**
 * Pinia 状态管理
 *
 * 注意：API 拦截器已解包 { code, data, message } 响应格式，
 * 所有 API 调用返回的直接就是业务数据（数组或对象），
 * 不需要 .then(r => r.data) 解包。
 */
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { knowledgeApi, documentApi, chatApi } from '../api'

export const useKnowledgeBaseStore = defineStore('knowledgeBase', () => {
  // State
  const knowledgeBases = ref<any[]>([])
  const currentKnowledgeBase = ref<any>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  // Getters
  const activeKnowledgeBases = computed(() =>
    knowledgeBases.value.filter((kb: any) => kb.status === 'ACTIVE')
  )

  // Actions
  async function fetchKnowledgeBases() {
    loading.value = true
    error.value = null
    try {
      // API拦截器已解包，直接返回 data（数组）
      knowledgeBases.value = await knowledgeApi.list()
    } catch (e: any) {
      error.value = e.message
      console.error('[Store] 获取知识库失败:', e)
    } finally {
      loading.value = false
    }
  }

  async function createKnowledgeBase(data: any) {
    loading.value = true
    error.value = null
    try {
      const kb = await knowledgeApi.create(data)
      knowledgeBases.value.push(kb)
      return kb
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function updateKnowledgeBase(id: string, data: any) {
    loading.value = true
    error.value = null
    try {
      const kb = await knowledgeApi.update(id, data)
      const index = knowledgeBases.value.findIndex((k: any) => k.id === id)
      if (index !== -1) {
        knowledgeBases.value[index] = kb
      }
      return kb
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function deleteKnowledgeBase(id: string) {
    loading.value = true
    error.value = null
    try {
      await knowledgeApi.delete(id)
      knowledgeBases.value = knowledgeBases.value.filter((k: any) => k.id !== id)
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  function setCurrentKnowledgeBase(kb: any) {
    currentKnowledgeBase.value = kb
  }

  return {
    knowledgeBases,
    currentKnowledgeBase,
    loading,
    error,
    activeKnowledgeBases,
    fetchKnowledgeBases,
    createKnowledgeBase,
    updateKnowledgeBase,
    deleteKnowledgeBase,
    setCurrentKnowledgeBase
  }
})

export const useDocumentStore = defineStore('document', () => {
  // State
  const documents = ref<any[]>([])
  const loading = ref(false)
  const error = ref<string | null>(null)
  const currentKnowledgeBaseId = ref<string | null>(null)

  // Actions
  async function fetchDocuments(knowledgeBaseId: string) {
    loading.value = true
    error.value = null
    currentKnowledgeBaseId.value = knowledgeBaseId
    try {
      documents.value = await documentApi.list(knowledgeBaseId)
    } catch (e: any) {
      error.value = e.message
      console.error('[Store] 获取文档列表失败:', e)
    } finally {
      loading.value = false
    }
  }

  async function uploadDocument(knowledgeBaseId: string, file: File) {
    loading.value = true
    error.value = null
    try {
      const doc = await documentApi.upload(knowledgeBaseId, file)
      documents.value.unshift(doc)
      return doc
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function deleteDocument(id: string) {
    loading.value = true
    error.value = null
    try {
      await documentApi.delete(id)
      documents.value = documents.value.filter((d: any) => d.id !== id)
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  function clearDocuments() {
    documents.value = []
    currentKnowledgeBaseId.value = null
  }

  return {
    documents,
    loading,
    error,
    currentKnowledgeBaseId,
    fetchDocuments,
    uploadDocument,
    deleteDocument,
    clearDocuments
  }
})

export const useChatStore = defineStore('chat', () => {
  // State
  const sessions = ref<any[]>([])
  const currentSession = ref<any>(null)
  const messages = ref<any[]>([])
  const loading = ref(false)
  const error = ref<string | null>(null)

  // Actions
  async function fetchSessions(knowledgeBaseId: string) {
    loading.value = true
    error.value = null
    try {
      sessions.value = await chatApi.getSessions(knowledgeBaseId)
    } catch (e: any) {
      error.value = e.message
      console.error('[Store] 获取会话列表失败:', e)
    } finally {
      loading.value = false
    }
  }

  async function createSession(knowledgeBaseId: string, title?: string) {
    loading.value = true
    error.value = null
    try {
      const session = await chatApi.createSession(knowledgeBaseId, title)
      sessions.value.unshift(session)
      currentSession.value = session
      messages.value = []
      return session
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function selectSession(sessionId: string) {
    loading.value = true
    error.value = null
    try {
      const history = await chatApi.getHistory(sessionId)
      messages.value = history

      const session = sessions.value.find((s: any) => s.id === sessionId)
      if (session) {
        currentSession.value = session
      }

      return history
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function sendMessage(sessionId: string, question: string) {
    loading.value = true
    error.value = null
    try {
      // 添加用户消息
      messages.value.push({
        id: Date.now(),
        role: 'USER',
        content: question,
        createdAt: new Date().toISOString()
      })

      // 发送问题
      const response = await chatApi.query(sessionId, question)

      // 添加AI回复
      messages.value.push(response)

      return response
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  async function deleteSession(sessionId: string) {
    loading.value = true
    error.value = null
    try {
      await chatApi.deleteSession(sessionId)
      sessions.value = sessions.value.filter((s: any) => s.id !== sessionId)

      if (currentSession.value?.id === sessionId) {
        currentSession.value = null
        messages.value = []
      }
    } catch (e: any) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }

  function clearChat() {
    sessions.value = []
    currentSession.value = null
    messages.value = []
  }

  return {
    sessions,
    currentSession,
    messages,
    loading,
    error,
    fetchSessions,
    createSession,
    selectSession,
    sendMessage,
    deleteSession,
    clearChat
  }
})
