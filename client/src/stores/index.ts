import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { knowledgeApi, documentApi, chatApi } from '../api'

export const useKnowledgeBaseStore = defineStore('knowledgeBase', () => {
  // State
  const knowledgeBases = ref([])
  const currentKnowledgeBase = ref(null)
  const loading = ref(false)
  const error = ref(null)
  
  // Getters
  const activeKnowledgeBases = computed(() => 
    knowledgeBases.value.filter(kb => kb.status === 'ACTIVE')
  )
  
  // Actions
  async function fetchKnowledgeBases() {
    loading.value = true
    error.value = null
    try {
      knowledgeBases.value = await knowledgeApi.getAll()
    } catch (e) {
      error.value = e.message
      console.error('[Store] 获取知识库失败:', e)
    } finally {
      loading.value = false
    }
  }
  
  async function createKnowledgeBase(data) {
    loading.value = true
    error.value = null
    try {
      const kb = await knowledgeApi.create(data)
      knowledgeBases.value.push(kb)
      return kb
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function updateKnowledgeBase(id, data) {
    loading.value = true
    error.value = null
    try {
      const kb = await knowledgeApi.update(id, data)
      const index = knowledgeBases.value.findIndex(k => k.id === id)
      if (index !== -1) {
        knowledgeBases.value[index] = kb
      }
      return kb
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function deleteKnowledgeBase(id) {
    loading.value = true
    error.value = null
    try {
      await knowledgeApi.delete(id)
      knowledgeBases.value = knowledgeBases.value.filter(k => k.id !== id)
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  function setCurrentKnowledgeBase(kb) {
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
  const documents = ref([])
  const loading = ref(false)
  const error = ref(null)
  const currentKnowledgeBaseId = ref(null)
  
  // Actions
  async function fetchDocuments(knowledgeBaseId) {
    loading.value = true
    error.value = null
    currentKnowledgeBaseId.value = knowledgeBaseId
    try {
      documents.value = await documentApi.getByKnowledgeBase(knowledgeBaseId)
    } catch (e) {
      error.value = e.message
      console.error('[Store] 获取文档列表失败:', e)
    } finally {
      loading.value = false
    }
  }
  
  async function uploadDocument(knowledgeBaseId, file) {
    loading.value = true
    error.value = null
    try {
      const doc = await documentApi.upload(knowledgeBaseId, file)
      documents.value.unshift(doc)
      return doc
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function deleteDocument(id) {
    loading.value = true
    error.value = null
    try {
      await documentApi.delete(id)
      documents.value = documents.value.filter(d => d.id !== id)
    } catch (e) {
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
  const sessions = ref([])
  const currentSession = ref(null)
  const messages = ref([])
  const loading = ref(false)
  const error = ref(null)
  
  // Actions
  async function fetchSessions(knowledgeBaseId) {
    loading.value = true
    error.value = null
    try {
      sessions.value = await chatApi.getSessions(knowledgeBaseId)
    } catch (e) {
      error.value = e.message
      console.error('[Store] 获取会话列表失败:', e)
    } finally {
      loading.value = false
    }
  }
  
  async function createSession(knowledgeBaseId, title) {
    loading.value = true
    error.value = null
    try {
      const session = await chatApi.createSession(knowledgeBaseId, title)
      sessions.value.unshift(session)
      currentSession.value = session
      messages.value = []
      return session
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function selectSession(sessionId) {
    loading.value = true
    error.value = null
    try {
      const history = await chatApi.getSessionHistory(sessionId)
      messages.value = history
      
      // 更新当前会话
      const session = sessions.value.find(s => s.id === sessionId)
      if (session) {
        currentSession.value = session
      }
      
      return history
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function sendMessage(sessionId, question) {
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
    } catch (e) {
      error.value = e.message
      throw e
    } finally {
      loading.value = false
    }
  }
  
  async function deleteSession(sessionId) {
    loading.value = true
    error.value = null
    try {
      await chatApi.deleteSession(sessionId)
      sessions.value = sessions.value.filter(s => s.id !== sessionId)
      
      // 如果删除的是当前会话，清空
      if (currentSession.value?.id === sessionId) {
        currentSession.value = null
        messages.value = []
      }
    } catch (e) {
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