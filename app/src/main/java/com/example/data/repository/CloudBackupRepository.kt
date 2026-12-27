
package com.example.data.repository

import android.content.Context
import android.database.Cursor
import android.util.Base64
import com.example.data.local.AppDatabase
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CloudBackupRepository(context: Context) {

    private val db =
        AppDatabase.getInstance(context.applicationContext)

    private val auth = FirebaseAuth.getInstance()
    private val cloud = FirebaseFirestore.getInstance()

    private val prefs =
        context.applicationContext.getSharedPreferences(
            "cloud_vault_owner",
            Context.MODE_PRIVATE
        )

    companion object {
        private val lock = Mutex()
    }

    private val tables = listOf(
        "user_profiles",
        "accounts",
        "categories",
        "import_batches",
        "transactions",
        "budgets",
        "monthly_archives",
        "reminders",
        "holdings",
        "cashflows",
        "categorization_rules",
        "counterparty_entries",
        "settlements",
        "loans",
        "income_sources",
        "subscriptions",
        "commitment_payments"
    )

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { c ->
            addOnSuccessListener {
                if (c.isActive) c.resume(it)
            }
            addOnFailureListener {
                if (c.isActive) c.resumeWithException(it)
            }
            addOnCanceledListener {
                c.cancel()
            }
        }

    private fun uid(): String {
        val user = auth.currentUser
            ?: error("Sign in first")

        require(!user.isAnonymous) {
            "Permanent account required"
        }

        return user.uid
    }

    private fun verifyOwner(id: String) {
        require(
            uid() == id &&
            prefs.getString("owner_uid", null) == id
        ) {
            "Confirm local vault ownership first"
        }
    }

    // Call only after explicit confirmation
    // of the displayed signed-in account.

    suspend fun confirmVaultOwner(
        expectedUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                require(uid() == expectedUid)

                val old =
                    prefs.getString("owner_uid", null)

                require(
                    old == null || old == expectedUid
                ) {
                    "Vault belongs to another account"
                }

                check(
                    prefs.edit()
                        .putString("owner_uid", expectedUid)
                        .commit()
                )
            }
        }
    }

    private fun root(id: String) =
        cloud.collection("users")
            .document(id)
            .collection("backups")

    private fun hash(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") {
                "%02x".format(it.toInt() and 255)
            }

    suspend fun backupToCloud(): Result<Unit> =
        withContext(Dispatchers.IO) {
            lock.withLock {
                try {
                    val id = uid()
                    verifyOwner(id)

                    val sql =
                        db.openHelper.writableDatabase

                    val data = JSONObject()

                    sql.beginTransaction()

                    try {
                        for (table in tables) {
                            val rows = JSONArray()

                            sql.query(
                                "SELECT * FROM `$table` WHERE userId = ?",
                                arrayOf<Any>(LOCAL_VAULT_USER_ID)
                            ).use { cursor ->

                                while (cursor.moveToNext()) {
                                    val row = JSONObject()

                                    for (
                                        i in 0 until cursor.columnCount
                                    ) {
                                        val value: Any =
                                            when (cursor.getType(i)) {
                                                Cursor.FIELD_TYPE_NULL ->
                                                    JSONObject.NULL

                                                Cursor.FIELD_TYPE_INTEGER ->
                                                    cursor.getLong(i)

                                                Cursor.FIELD_TYPE_FLOAT ->
                                                    cursor.getDouble(i)

                                                Cursor.FIELD_TYPE_STRING ->
                                                    cursor.getString(i)

                                                else ->
                                                    error(
                                                        "Unsupported column type in $table"
                                                    )
                                            }

                                        row.put(
                                            cursor.getColumnName(i),
                                            value
                                        )
                                    }

                                    rows.put(row)
                                }
                            }

                            data.put(table, rows)
                        }

                        sql.setTransactionSuccessful()

                    } finally {
                        sql.endTransaction()
                    }

                    val bytes = JSONObject()
                        .put("ownerUid", id)
                        .put("tables", data)
                        .toString()
                        .toByteArray(Charsets.UTF_8)

                    val chunks = Base64.encodeToString(
                        bytes,
                        Base64.NO_WRAP
                    ).chunked(400000)

                    require(chunks.size in 1..100) {
                        "Backup too large"
                    }

                    val backupId =
                        UUID.randomUUID().toString()

                    val backup =
                        root(id).document(backupId)

                    for ((index, chunk) in chunks.withIndex()) {

                        verifyOwner(id)

                        backup.collection("chunks")
                            .document(index.toString())
                            .set(mapOf("data" to chunk))
                            .awaitResult()
                    }

                    verifyOwner(id)

                    val batch = cloud.batch()

                    batch.set(
                        backup,
                        mapOf(
                            "ownerUid" to id,
                            "schemaVersion" to 2L,
                            "databaseVersion" to sql.version,
                            "chunkCount" to chunks.size,
                            "checksum" to hash(bytes),
                            "createdAtMillis" to
                                System.currentTimeMillis()
                        )
                    )

                    batch.set(
                        root(id).document("latest"),
                        mapOf("backupId" to backupId)
                    )

                    batch.commit().awaitResult()

                    Result.success(Unit)

                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    
    suspend fun verifyCloudBackup(): Result<Unit> =
        withContext(Dispatchers.IO) {
            lock.withLock {
                try {
                    val id = uid()

                    val latest = root(id).document("latest")
                        .get(Source.SERVER).awaitResult()

                    val backupId = latest.getString("backupId")
                        ?: error("No cloud backup found")

                    require(
                        UUID.fromString(backupId).toString() == backupId
                    ) { "Invalid backup ID" }

                    val backup = root(id).document(backupId)
                    val meta = backup.get(Source.SERVER)
                        .awaitResult()

                    require(meta.getString("ownerUid") == id) {
                        "Backup owner mismatch"
                    }

                    require(meta.getLong("schemaVersion") == 2L) {
                        "Unsupported backup format"
                    }

                    require(
                        meta.getLong("databaseVersion") ==
                            db.openHelper.readableDatabase.version.toLong()
                    ) { "Database version mismatch" }

                    val count = meta.getLong("chunkCount")
                        ?: error("Missing chunk count")

                    require(count in 1L..100L) {
                        "Invalid chunk count"
                    }

                    val encoded = StringBuilder()

                    for (index in 0 until count.toInt()) {
                        require(uid() == id)

                        val chunk = backup.collection("chunks")
                            .document(index.toString())
                            .get(Source.SERVER).awaitResult()
                            .getString("data")
                            ?: error("Missing backup chunk")

                        require(chunk.length in 1..400000)
                        encoded.append(chunk)
                    }

                    val bytes = Base64.decode(
                        encoded.toString(), Base64.NO_WRAP
                    )

                    require(hash(bytes) == meta.getString("checksum")) {
                        "Backup checksum mismatch"
                    }

                    val payload = JSONObject(
                        String(bytes, Charsets.UTF_8)
                    )

                    require(payload.getString("ownerUid") == id)

                    val data = payload.getJSONObject("tables")

                    require(
                        data.keys().asSequence().toSet() == tables.toSet()
                    ) { "Backup table mismatch" }

                    for (table in tables) {
                        val rows = data.getJSONArray(table)

                        for (i in 0 until rows.length()) {
                            require(
                                rows.getJSONObject(i)
                                    .getString("userId") ==
                                    LOCAL_VAULT_USER_ID
                            ) { "Invalid vault record" }
                        }
                    }

                    require(uid() == id)

                    Result.success(Unit)

                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }
        
    suspend fun restoreFromCloud(selectedBackupId: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            lock.withLock {
                try {
                    val id = uid()
                    verifyOwner(id)

                    val backupId = selectedBackupId ?: (
    root(id).document("latest")
        .get(Source.SERVER).awaitResult()
        .getString("backupId")
        ?: error("No cloud backup found")
)

                    require(
                        UUID.fromString(backupId).toString() == backupId
                    ) { "Invalid backup ID" }

                    val backup = root(id).document(backupId)
                    val meta = backup.get(Source.SERVER).awaitResult()

                    require(meta.getString("ownerUid") == id) {
                        "Backup owner mismatch"
                    }

                    require(meta.getLong("schemaVersion") == 2L) {
                        "Unsupported backup format"
                    }

                    val sql = db.openHelper.writableDatabase

                    require(
                        meta.getLong("databaseVersion") ==
                            sql.version.toLong()
                    ) { "Database version mismatch" }

                    val count = meta.getLong("chunkCount")
                        ?: error("Missing chunk count")

                    require(count in 1L..100L) {
                        "Invalid chunk count"
                    }

                    val encoded = StringBuilder()

                    for (index in 0 until count.toInt()) {
                        verifyOwner(id)

                        val chunk = backup.collection("chunks")
                            .document(index.toString())
                            .get(Source.SERVER).awaitResult()
                            .getString("data")
                            ?: error("Missing backup chunk")

                        require(chunk.length in 1..400000)
                        encoded.append(chunk)
                    }

                    val bytes = Base64.decode(
                        encoded.toString(),
                        Base64.NO_WRAP
                    )

                    require(hash(bytes) == meta.getString("checksum")) {
                        "Backup checksum mismatch"
                    }

                    val payload = JSONObject(
                        String(bytes, Charsets.UTF_8)
                    )

                    require(payload.getString("ownerUid") == id)

                    val data = payload.getJSONObject("tables")

                    require(
                        data.keys().asSequence().toSet() ==
                            tables.toSet()
                    ) { "Backup table mismatch" }

                    for (table in tables) {
                        val rows = data.getJSONArray(table)
                        val ids = mutableSetOf<String>()

                        for (i in 0 until rows.length()) {
                            val row = rows.getJSONObject(i)

                            require(
                                row.getString("userId") ==
                                    LOCAL_VAULT_USER_ID
                            ) { "Invalid vault record" }

                            val rowId = row.getString("id")

                            require(
                                rowId.isNotBlank() &&
                                    ids.add(rowId)
                            ) { "Invalid or duplicate record ID" }

                            if (table == "user_profiles") {
                                require(rowId == LOCAL_VAULT_USER_ID)
                            }
                        }
                    }

                    verifyOwner(id)
                    currentCoroutineContext().ensureActive()

                    db.runInTransaction {
                        verifyOwner(id)

                        val security = android.content.ContentValues()

                        security.put("appLockEnabled", 0)
                        security.put("biometricEnabled", 0)
                        security.putNull("pinHash")
                        security.putNull("pinSalt")

                        sql.query(
                            "SELECT appLockEnabled, biometricEnabled, " +
                                "pinHash, pinSalt FROM user_profiles " +
                                "WHERE id = ? AND userId = ?",
                            arrayOf<Any>(
                                LOCAL_VAULT_USER_ID,
                                LOCAL_VAULT_USER_ID
                            )
                        ).use { cursor ->
                            if (cursor.moveToFirst()) {
                                security.put(
                                    "appLockEnabled",
                                    cursor.getInt(0)
                                )
                                security.put(
                                    "biometricEnabled",
                                    cursor.getInt(1)
                                )
                                security.put(
                                    "pinHash",
                                    cursor.getString(2)
                                )
                                security.put(
                                    "pinSalt",
                                    cursor.getString(3)
                                )
                            }
                        }

                        for (table in tables.asReversed()) {
                            sql.execSQL(
                                "DELETE FROM `$table` WHERE userId = ?",
                                arrayOf<Any>(LOCAL_VAULT_USER_ID)
                            )
                        }

                        for (table in tables) {
                            verifyOwner(id)

                            val columns = mutableSetOf<String>()

                            sql.query(
                                "PRAGMA table_info(`$table`)"
                            ).use { cursor ->
                                val nameIndex =
                                    cursor.getColumnIndexOrThrow("name")

                                while (cursor.moveToNext()) {
                                    columns.add(
                                        cursor.getString(nameIndex)
                                    )
                                }
                            }

                            val rows = data.getJSONArray(table)

                            for (i in 0 until rows.length()) {
                                val row = rows.getJSONObject(i)

                                require(
                                    row.keys().asSequence().toSet() ==
                                        columns
                                ) { "Column mismatch in $table" }

                                val values =
                                    android.content.ContentValues()

                                for (key in columns) {
                                    when (val value = row.get(key)) {
                                        JSONObject.NULL ->
                                            values.putNull(key)

                                        is String ->
                                            values.put(key, value)

                                        is Int ->
                                            values.put(key, value)

                                        is Long ->
                                            values.put(key, value)

                                        is Double ->
                                            values.put(key, value)

                                        is Boolean ->
                                            values.put(
                                                key,
                                                if (value) 1 else 0
                                            )

                                        else ->
                                            error("Unsupported value in $table")
                                    }
                                }

                                if (table == "user_profiles") {
                                    values.putAll(security)
                                }

                                if (
                                    table == "counterparty_entries" ||
                                    table == "settlements"
                                ) {
                                    values.putNull("receiptUri")
                                }

                                val inserted = sql.insert(
                                    table,
                                    android.database.sqlite.SQLiteDatabase
                                        .CONFLICT_ABORT,
                                    values
                                )

                                check(inserted != -1L) {
                                    "Restore failed in $table"
                                }
                            }
                        }

                        sql.query(
                            "PRAGMA foreign_key_check"
                        ).use { cursor ->
                            require(!cursor.moveToFirst()) {
                                "Database relationship check failed"
                            }
                        }

                        verifyOwner(id)
                    }

                    Result.success(Unit)

                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }


    suspend fun hasCloudBackup(): Boolean =
        withContext(Dispatchers.IO) {
            val id = uid()

            root(id)
                .document("latest")
                .get(Source.SERVER)
                .awaitResult()
                .exists()
        }

    suspend fun getLastBackupTime(): Long? =
        withContext(Dispatchers.IO) {

            val id = uid()

            val backupId = root(id)
                .document("latest")
                .get(Source.SERVER)
                .awaitResult()
                .getString("backupId")

            if (backupId == null) {
                null
            } else {
                root(id)
                    .document(backupId)
                    .get(Source.SERVER)
                    .awaitResult()
                    .getLong("createdAtMillis")
            }
        }
    data class BackupInfo(
        val backupId: String,
        val createdAtMillis: Long,
        val recordCounts: Map<String, Int>
    )

    suspend fun getBackupHistory(): Result<List<BackupInfo>> =
        withContext(Dispatchers.IO) {
            lock.withLock {
                try {
                    val id = uid()
                    val documents = root(id)
                        .whereEqualTo("ownerUid", id)
                        .get(Source.SERVER)
                        .awaitResult()

                    val history = mutableListOf<BackupInfo>()

                    for (meta in documents.documents) {
                        require(uid() == id)
                        val backupId = meta.id

                        require(
                            UUID.fromString(backupId).toString() == backupId
                        )

                        require(meta.getString("ownerUid") == id)
                        require(meta.getLong("schemaVersion") == 2L)

                        val count = meta.getLong("chunkCount")
                            ?: error("Missing chunk count")

                        require(count in 1L..100L)

                        val encoded = StringBuilder()

                        for (index in 0 until count.toInt()) {
                            require(uid() == id)

                            val chunk = meta.reference
                                .collection("chunks")
                                .document(index.toString())
                                .get(Source.SERVER)
                                .awaitResult()
                                .getString("data")
                                ?: error("Missing backup chunk")

                            require(chunk.length in 1..400000)
                            encoded.append(chunk)
                        }

                        val bytes = Base64.decode(
                            encoded.toString(),
                            Base64.NO_WRAP
                        )

                        require(
                            hash(bytes) == meta.getString("checksum")
                        ) {
                            "Backup checksum mismatch"
                        }

                        val payload = JSONObject(
                            String(bytes, Charsets.UTF_8)
                        )

                        require(payload.getString("ownerUid") == id)

                        val data = payload.getJSONObject("tables")

                        require(
                            data.keys().asSequence().toSet() ==
                                tables.toSet()
                        )

                        val counts = tables.associateWith { table ->
                            val rows = data.getJSONArray(table)

                            for (i in 0 until rows.length()) {
                                require(
                                    rows.getJSONObject(i)
                                        .getString("userId") ==
                                        LOCAL_VAULT_USER_ID
                                )
                            }

                            rows.length()
                        }

                        history.add(
                            BackupInfo(
                                backupId = backupId,
                                createdAtMillis =
                                    meta.getLong("createdAtMillis")
                                        ?: error("Missing backup date"),
                                recordCounts = counts
                            )
                        )
                    }

                    require(uid() == id)

                    Result.success(
                        history.sortedByDescending {
                            it.createdAtMillis
                        }
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }
}
