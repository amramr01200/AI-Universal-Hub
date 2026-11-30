package com.aiuniversalhub.brain

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** Local-first durable memory. Secrets must remain in SecureStore, never here. */
class HubKnowledgeStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "hub_brain.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE knowledge(id TEXT PRIMARY KEY, category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, source TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE lessons(id TEXT PRIMARY KEY, task TEXT NOT NULL, outcome TEXT NOT NULL, lesson TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE projects(id TEXT PRIMARY KEY, repo TEXT NOT NULL, name TEXT, summary TEXT, tech TEXT, compatibility TEXT, analyzed_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE runs(id TEXT PRIMARY KEY, task TEXT NOT NULL, status TEXT NOT NULL, plan TEXT, result TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_knowledge_category ON knowledge(category)")
        db.execSQL("CREATE INDEX idx_runs_created ON runs(created_at DESC)")
        db.execSQL("CREATE TABLE audit(id TEXT PRIMARY KEY, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT, outcome TEXT NOT NULL, detail TEXT, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_audit_created ON audit(created_at DESC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS audit(id TEXT PRIMARY KEY, actor TEXT NOT NULL, action TEXT NOT NULL, target TEXT, outcome TEXT NOT NULL, detail TEXT, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_audit_created ON audit(created_at DESC)")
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

    fun hasKnowledge(id: String): Boolean = readableDatabase.query(
        "knowledge", arrayOf("id"), "id=?", arrayOf(id), null, null, null, "1"
    ).use { it.moveToFirst() }

    fun insertKnowledgeIfMissing(item: KnowledgeItem): Boolean {
        if (hasKnowledge(item.id)) return false
        val values = ContentValues().apply {
            put("id", item.id); put("category", item.category); put("title", item.title)
            put("body", item.body); put("source", item.source)
            put("created_at", item.createdAt); put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.insertWithOnConflict("knowledge", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun deleteKnowledge(id: String): Int = writableDatabase.delete("knowledge", "id=?", arrayOf(id))

    fun counts(): Map<String,Int> = listOf("knowledge","lessons","projects","runs","audit").associateWith { table -> readableDatabase.rawQuery("SELECT COUNT(*) FROM $table",null).use { if(it.moveToFirst()) it.getInt(0) else 0 } }
}
data class KnowledgeItem(val id:String,val category:String,val title:String,val body:String,val source:String?,val createdAt:Long)
