package `fun`.kirari.hanako.feature.bank

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal const val UNCLASSIFIED = "未分类"
internal data class BankImportResult(val added: Int, val classified: Int)
internal data class BankCategory(val name: String, val count: Int)

internal fun validCategoryName(value: String): String {
    val name = value.trim()
    require(name.isNotEmpty()) { "请填写分类名称" }
    require(name != UNCLASSIFIED) { "「未分类」用于存放尚未归类的题目" }
    require(name.none { it.isISOControl() }) { "分类名称不能包含换行或控制字符" }
    return name
}

/** Imported questions live outside settings and history. Both windows observe committed changes. */
internal class QuestionBankRepository(context: Context, databaseName: String? = "question_bank.db") : java.io.Closeable {
    override fun close() = database.close()

    private val database = object : SQLiteOpenHelper(context, databaseName, null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE questions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    question TEXT NOT NULL,
                    answer TEXT NOT NULL,
                    category TEXT NOT NULL DEFAULT '$UNCLASSIFIED',
                    UNIQUE(question, answer)
                )"""
            )
            db.execSQL("CREATE INDEX questions_category ON questions(category)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE questions ADD COLUMN category TEXT NOT NULL DEFAULT '$UNCLASSIFIED'")
                db.execSQL("CREATE INDEX questions_category ON questions(category)")
            }
        }

        // Earlier installations store the category only on the question. Retain
        // those names and let newly created folders exist before the first import.
        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            if (!db.isReadOnly) db.transaction {
                execSQL("CREATE TABLE IF NOT EXISTS bank_categories (name TEXT NOT NULL PRIMARY KEY)")
                execSQL("INSERT OR IGNORE INTO bank_categories(name) SELECT DISTINCT category FROM questions")
            }
        }
    }
    private val revision = MutableStateFlow(0L)

    val categories = revision.map {
        database.readableDatabase.rawQuery(
            """SELECT c.name, COUNT(q.id) FROM bank_categories c
               LEFT JOIN questions q ON q.category = c.name
               GROUP BY c.name HAVING COUNT(q.id) > 0 OR c.name <> ?
               ORDER BY c.name = ? DESC, c.name COLLATE NOCASE""",
            arrayOf(UNCLASSIFIED, UNCLASSIFIED)
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(BankCategory(cursor.getString(0), cursor.getInt(1)))
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun SQLiteDatabase.register(name: String) {
        execSQL("INSERT OR IGNORE INTO bank_categories(name) VALUES (?)", arrayOf(name))
    }

    suspend fun saveCategory(previous: String?, requested: String) = withContext(Dispatchers.IO) {
        val name = validCategoryName(requested)
        if (name == previous) return@withContext
        database.writableDatabase.transaction {
            val exists = compileStatement("SELECT COUNT(*) FROM bank_categories WHERE name = ?").use {
                it.bindString(1, name)
                it.simpleQueryForLong() != 0L
            }
            require(!exists) { "已有同名分类，请换一个名称" }
            register(name)
            if (previous != null) {
                check(delete("bank_categories", "name = ?", arrayOf(previous)) == 1)
                execSQL("UPDATE questions SET category = ? WHERE category = ?", arrayOf(name, previous))
            }
        }
        revision.update { it + 1 }
    }

    suspend fun moveQuestions(ids: Set<String>, category: String) = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        require(ids.isNotEmpty())
        database.writableDatabase.transaction {
            register(category)
            compileStatement("UPDATE questions SET category = ? WHERE id = ?").use { move ->
                move.bindString(1, category)
                for (id in ids) {
                    context.ensureActive()
                    move.bindLong(2, id.toLong())
                    check(move.executeUpdateDelete() == 1)
                }
            }
        }
        revision.update { it + 1 }
    }

    val entries = revision.map {
        val context = currentCoroutineContext()
        database.readableDatabase.rawQuery("SELECT id, question, answer, category FROM questions ORDER BY id DESC", null).use { rows ->
            buildList {
                while (rows.moveToNext()) {
                    context.ensureActive()
                    add(IndexedQuestion(QuestionEntry(rows.getLong(0).toString(), rows.getString(1),
                        rows.getString(2), category = rows.getString(3))))
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun insert(items: List<ImportedQuestion>, category: String): BankImportResult = withContext(Dispatchers.IO) {
        val name = category.trim().ifBlank { UNCLASSIFIED }
        val context = currentCoroutineContext()
        val db = database.writableDatabase
        var added = 0
        var classified = 0
        db.transaction {
            compileStatement("INSERT OR IGNORE INTO questions (question, answer, category) VALUES (?, ?, ?)").use { insert ->
                // Re-importing the original file can recover categories lost in v1.
                compileStatement("UPDATE questions SET category = ? WHERE question = ? AND answer = ? AND category = ?").use { move ->
                    insert.bindString(3, name)
                    move.bindString(1, name)
                    move.bindString(4, UNCLASSIFIED)
                    for (item in items.asReversed()) {
                        context.ensureActive()
                        insert.bindString(1, item.question)
                        insert.bindString(2, item.answer)
                        if (insert.executeInsert() != -1L) {
                            added++
                        } else if (name != UNCLASSIFIED) {
                            move.bindString(2, item.question)
                            move.bindString(3, item.answer)
                            classified += move.executeUpdateDelete()
                        }
                    }
                }
            }
            if (added + classified > 0) register(name)
        }
        if (added + classified > 0) revision.update { it + 1 }
        BankImportResult(added, classified)
    }

    suspend fun deleteCategory(name: String, expectedCount: Int) = withContext(Dispatchers.IO) {
        database.writableDatabase.transaction {
            // Roll back if another import changed the size after confirmation opened.
            check(delete("questions", "category = ?", arrayOf(name)) == expectedCount)
            check(delete("bank_categories", "name = ?", arrayOf(name)) == 1)
        }
        revision.update { it + 1 }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        database.writableDatabase.delete("questions", "id = ?", arrayOf(id))
        revision.update { it + 1 }
    }
}
