package br.com.guerreiroai.app.data.repository

import br.com.guerreiroai.app.data.local.*
import br.com.guerreiroai.app.data.remote.OpenCodeApi
import br.com.guerreiroai.app.data.remote.Parse
import br.com.guerreiroai.app.domain.*

class Repository(private val api: OpenCodeApi, private val dao: GuerreiroDao) {
    suspend fun testConnection(): String { api.info(); return "Motor no ar e senha aceita ✅" }
    suspend fun models() = api.models()
    suspend fun remoteSessions() = api.sessions()
    suspend fun createSession(): SessionInfo {
        val s = api.createSession()
        dao.upsertSession(SessionEntity(s.id, s.title, System.currentTimeMillis()))
        return s
    }
    suspend fun localSessions(): List<SessionInfo> =
        dao.sessions().map { SessionInfo(it.id, it.title, it.updatedAt) }

    suspend fun saveLocal(session: SessionInfo, items: List<ChatItem>) {
        dao.upsertSession(SessionEntity(session.id, session.title, System.currentTimeMillis()))
        dao.clearItems(session.id)
        val now = System.currentTimeMillis()
        dao.upsertItems(items.mapIndexed { i, it ->
            ItemEntity(it.id, session.id, it.role.name, it.text, it.kind?.name, it.detail, now + i)
        })
    }

    suspend fun localItems(sessionId: String): List<ChatItem> = dao.items(sessionId).map {
        ChatItem(it.id, runCatching { ItemRole.valueOf(it.role) }.getOrDefault(ItemRole.ASSISTANT),
            it.text, it.kind?.let { k -> runCatching { CardKind.valueOf(k) }.getOrNull() }, false, it.detail)
    }

    suspend fun remoteItems(sessionId: String): List<ChatItem> = Parse.messages(api.messages(sessionId))
    suspend fun prompt(sessionId: String, text: String) = api.prompt(sessionId, text)
    suspend fun interrupt(sessionId: String) = api.interrupt(sessionId)
    suspend fun setModel(sessionId: String, model: ModelInfo) = api.setModel(sessionId, model)
    suspend fun permission(sessionId: String, id: String, allow: Boolean) = api.permissionReply(sessionId, id, allow)
    suspend fun events(onEvent: (Parse.Event) -> Unit) = api.events(onEvent)
    fun cancelActive() = api.cancelActive()
}
