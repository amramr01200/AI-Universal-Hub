package com.aiuniversalhub.brain

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

data class KnowledgeItem(
    val id: String = "",
    val category: String = "general",
    val title: String = "",
    val body: String = "",
    val source: String = "hub",
    val createdAt: Long = System.currentTimeMillis()
)



/** Local-first durable memory. Secrets must remain in SecureStore, never here. */
data class PendingSyncEntry(val id: String, val category: String, val title: String, val body: String, val source: String?, val attempts: Int, val lastError: String?, val createdAt: Long)

class HubKnowledgeStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "hub_brain.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE knowledge(id TEXT PRIMARY KEY, category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, source TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE lessons(id TEXT PRIMARY KEY, task TEXT NOT NULL, outcome TEXT NOT NULL, lesson TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE projects(id TEXT PRIMARY KEY, repo TEXT NOT NULL, name TEXT, summary TEXT, tech TEXT, compatibility TEXT, analyzed_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE runs(id TEXT PRIMARY KEY, task TEXT NOT NULL, status TEXT NOT NULL, plan TEXT, result TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_knowledge_category ON knowledge(category)")
        db.execSQL("CREATE INDEX idx_runs_created ON runs(created_at DESC)")
        db.execSQL("CREATE TABLE audit(id TEXT PRIMARY KEY, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT, outcome TEXT NOT NULL, detail TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_audit_created ON audit(created_at DESC)")
        db.execSQL("CREATE TABLE IF NOT EXISTS pending_sync(id TEXT PRIMARY KEY, category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, source TEXT, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_pending_sync_created ON pending_sync(created_at ASC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS audit(id TEXT PRIMARY KEY, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT, outcome TEXT NOT NULL, detail TEXT, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_audit_created ON audit(created_at DESC)")
            if (oldVersion < 3) {
                db.execSQL("CREATE TABLE IF NOT EXISTS pending_sync(id TEXT PRIMARY KEY, category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, source TEXT, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, created_at INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_pending_sync_created ON pending_sync(created_at ASC)")
            }
        }
    }

    fun put(category: String, title: String, body: String, source: String? = null): String {
        require(category.isNotBlank() && title.isNotBlank() && body.isNotBlank())
        val now = System.currentTimeMillis(); val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id); put("category", category.take(80)); put("title", title.take(240)); put("body", body); put("source", source); put("created_at", now); put("updated_at", now)
        }
        writableDatabase.insertOrThrow("knowledge", null, values); return id
    }

    fun search(query: String, limit: Int = 30): List<KnowledgeItem> {
        val q = query.trim().split(Regex("\\s+")).filter { it.length > 1 }.take(8)
        if (q.isEmpty()) return recent(limit)
        val where = q.joinToString(" OR ") { "title LIKE ? OR body LIKE ? OR category LIKE ?" }
        val args = q.flatMap { listOf("%$it%", "%$it%", "%$it%") }.toTypedArray()
        return readableDatabase.query("knowledge", arrayOf("id","category","title","body","source","created_at"), where, args, null, null, "updated_at DESC", limit.toString()).use { c ->
            buildList { while (c.moveToNext()) add(KnowledgeItem(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5))) }
        }
    }
    fun recent(limit: Int = 30): List<KnowledgeItem> = readableDatabase.query("knowledge", arrayOf("id","category","title","body","source","created_at"), null,null,null,null,"updated_at DESC",limit.toString()).use { c ->
        buildList { while(c.moveToNext()) add(KnowledgeItem(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5))) }
    }
    fun saveLesson(task: String, outcome: String, lesson: String) {
        val v = ContentValues().apply { put("id",UUID.randomUUID().toString()); put("task",task); put("outcome",outcome); put("lesson",lesson); put("created_at",System.currentTimeMillis()) }
        writableDatabase.insertOrThrow("lessons",null,v)
    }
    fun saveRun(task: String, status: String, plan: String, result: String = "") {
        val v=ContentValues().apply { put("id",UUID.randomUUID().toString()); put("task",task); put("status",status); put("plan",plan); put("result",result); put("created_at",System.currentTimeMillis()) }
        writableDatabase.insertOrThrow("runs",null,v)
    }
    fun audit(actor: String, action: String, target: String? = null, outcome: String, detail: String? = null) {
        val v = ContentValues().apply {
            put("id", UUID.randomUUID().toString()); put("actor", actor.take(80)); put("action", action.take(120))
            put("target", target?.take(240)); put("outcome", outcome.take(80)); put("detail", detail?.take(2000)); put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow("audit", null, v)
    }

    fun deleteKnowledge(id: String): Int = writableDatabase.delete("knowledge", "id=?", arrayOf(id))

    fun counts(): Map<String,Int> = listOf("knowledge","lessons","projects","runs","audit").associateWith { table -> readableDatabase.rawQuery("SELECT COUNT(*) FROM $table",null).use { if(it.moveToFirst()) it.getInt(0) else 0 } }

    fun enqueuePendingSync(category: String, title: String, body: String, source: String? = null, lastError: String? = null): String {
        val id = UUID.randomUUID().toString()
        val v = ContentValues().apply {
            put("id", id)
            put("category", category.take(80))
            put("title", title.take(240))
            put("body", body)
            put("source", source)
            put("attempts", 0)
            put("last_error", lastError?.take(500))
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow("pending_sync", null, v)
        return id
    }

    fun listPendingSync(limit: Int = 50): List<PendingSyncEntry> = readableDatabase.query(
        "pending_sync",
        arrayOf("id", "category", "title", "body", "source", "attempts", "last_error", "created_at"),
        null, null, null, null,
        "created_at ASC",
        limit.toString()
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    PendingSyncEntry(
                        id = c.getString(0),
                        category = c.getString(1),
                        title = c.getString(2),
                        body = c.getString(3),
                        source = c.getString(4),
                        attempts = c.getInt(5),
                        lastError = c.getString(6),
                        createdAt = c.getLong(7)
                    )
                )
            }
        }
    }

    fun markSyncAttemptFailed(id: String, error: String?) {
        writableDatabase.execSQL(
            "UPDATE pending_sync SET attempts = attempts + 1, last_error = ? WHERE id = ?",
            arrayOf(error?.take(500), id)
        )
    }

    fun removePendingSync(id: String): Int = writableDatabase.delete("pending_sync", "id=?", arrayOf(id))

    fun pendingSyncCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM pending_sync", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
    }
}
