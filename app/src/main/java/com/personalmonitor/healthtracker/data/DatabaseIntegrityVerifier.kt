package com.personalmonitor.healthtracker.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File

/**
 * 迁移后逐值校验：拿**升级前快照文件**和**迁移后的 Room** 对比。
 *
 * 校验粒度选择「按 id 逐行、逐字段」而不是只比一个总校验和：
 * - 本地健康记录量级是几百到几千条，一次性全量对比的成本可以忽略；
 * - 逐行能直接指出「哪条、哪个字段」丢了，校验和只能告诉你「不一样」；
 * - 条数、值集合的相等是逐行对比的子集，所以它天然覆盖了「条数 + 校验和」这层最低要求。
 *
 * 快照里不存在的列（例如 v1 没有 `period_tag`）按 null 处理：升级前没有这项数据，
 * 升级后也应该是 null。将来若迁移会**主动填充**新列，需要同步调整这里，否则会误报。
 *
 * 调用方必须在非主线程执行（内部会查询 Room）。
 */
class DatabaseIntegrityVerifier(
    private val snapshotFile: File,
) {
    suspend fun verify(database: HealthDatabase) {
        val expected = readSnapshot()
        val actualRecords = database.vitalsRecordDao().getAll()
        val actualProfile = database.profileDao().get()

        val mismatches = mutableListOf<String>()
        compareRecords(expected.records, actualRecords, mismatches)
        compareProfile(expected.profile, actualProfile, mismatches)
        if (mismatches.isNotEmpty()) {
            val reported =
                if (mismatches.size > MAX_REPORTED_MISMATCHES) {
                    mismatches.take(MAX_REPORTED_MISMATCHES) + "…共 ${mismatches.size} 项不一致"
                } else {
                    mismatches
                }
            throw IntegrityMismatchException(reported)
        }
    }

    private fun readSnapshot(): SnapshotData {
        if (!snapshotFile.isFile) {
            throw IntegrityVerificationException("升级前快照不存在：${snapshotFile.name}")
        }
        return try {
            SQLiteDatabase
                .openDatabase(snapshotFile.path, null, SQLiteDatabase.OPEN_READONLY)
                .use { db ->
                    SnapshotData(
                        records = readRecords(db),
                        profile = readProfile(db),
                    )
                }
        } catch (e: SQLiteException) {
            throw IntegrityVerificationException("无法打开升级前快照：${snapshotFile.name}", e)
        }
    }

    private fun readRecords(db: SQLiteDatabase): List<SnapshotRecord> {
        if (!tableExists(db, TABLE_RECORDS)) return emptyList()
        return db.rawQuery("SELECT * FROM `$TABLE_RECORDS` ORDER BY `id` ASC", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        SnapshotRecord(
                            id = cursor.longOrNull("id"),
                            measuredAt = cursor.longOrNull("measured_at"),
                            systolic = cursor.longOrNull("systolic")?.toInt(),
                            diastolic = cursor.longOrNull("diastolic")?.toInt(),
                            pulse = cursor.longOrNull("pulse")?.toInt(),
                            weightKg = cursor.doubleOrNull("weight_kg"),
                            periodTag = cursor.stringOrNull("period_tag"),
                        ),
                    )
                }
            }
        }
    }

    private fun readProfile(db: SQLiteDatabase): SnapshotProfile? {
        if (!tableExists(db, TABLE_PROFILE)) return null
        return db.rawQuery("SELECT * FROM `$TABLE_PROFILE` WHERE `id` = 1", null).use { cursor ->
            if (!cursor.moveToFirst()) return null
            SnapshotProfile(
                name = cursor.stringOrNull("name"),
                heightCm = cursor.doubleOrNull("height_cm"),
            )
        }
    }

    private fun tableExists(
        db: SQLiteDatabase,
        table: String,
    ): Boolean =
        db
            .rawQuery(
                "SELECT `name` FROM `sqlite_master` WHERE `type` = 'table' AND `name` = ?",
                arrayOf(table),
            ).use { cursor -> cursor.moveToFirst() }

    private fun compareRecords(
        before: List<SnapshotRecord>,
        after: List<VitalsRecordEntity>,
        mismatches: MutableList<String>,
    ) {
        if (before.size != after.size) {
            mismatches += "记录条数不一致：升级前 ${before.size} 条，升级后 ${after.size} 条"
        }
        val afterById = after.associateBy { it.id }
        val beforeIds = HashSet<Long>()
        before.forEach { old ->
            val id = old.id
            if (id == null) {
                mismatches += "升级前快照中存在没有 id 的记录"
                return@forEach
            }
            beforeIds += id
            val new = afterById[id]
            if (new == null) {
                mismatches += "记录 id=$id 在升级后丢失"
                return@forEach
            }
            compareValue(mismatches, "id=$id.measured_at", old.measuredAt, new.measuredAt)
            compareValue(mismatches, "id=$id.period_tag", old.periodTag, new.periodTag)
            compareValue(mismatches, "id=$id.systolic", old.systolic, new.systolic)
            compareValue(mismatches, "id=$id.diastolic", old.diastolic, new.diastolic)
            compareValue(mismatches, "id=$id.pulse", old.pulse, new.pulse)
            compareValue(mismatches, "id=$id.weight_kg", old.weightKg, new.weightKg)
        }
        after
            .filter { it.id !in beforeIds }
            .forEach { mismatches += "升级后多出记录 id=${it.id}" }
    }

    private fun compareProfile(
        before: SnapshotProfile?,
        after: ProfileEntity?,
        mismatches: MutableList<String>,
    ) {
        if (before == null && after == null) return
        if (before == null) {
            mismatches += "升级前没有档案，升级后却出现了档案"
            return
        }
        if (after == null) {
            mismatches += "档案在升级后丢失"
            return
        }
        compareValue(mismatches, "profile.name", before.name, after.name)
        compareValue(mismatches, "profile.height_cm", before.heightCm, after.heightCm)
    }

    private fun compareValue(
        mismatches: MutableList<String>,
        field: String,
        before: Any?,
        after: Any?,
    ) {
        if (before != after) {
            mismatches += "$field：升级前 $before，升级后 $after"
        }
    }

    private fun Cursor.columnIndexOrNull(column: String): Int? = getColumnIndex(column).takeIf { it >= 0 }

    private fun Cursor.longOrNull(column: String): Long? {
        val index = columnIndexOrNull(column) ?: return null
        return if (isNull(index)) null else getLong(index)
    }

    private fun Cursor.doubleOrNull(column: String): Double? {
        val index = columnIndexOrNull(column) ?: return null
        return if (isNull(index)) null else getDouble(index)
    }

    private fun Cursor.stringOrNull(column: String): String? {
        val index = columnIndexOrNull(column) ?: return null
        return if (isNull(index)) null else getString(index)
    }

    private data class SnapshotData(
        val records: List<SnapshotRecord>,
        val profile: SnapshotProfile?,
    )

    private data class SnapshotRecord(
        val id: Long?,
        val measuredAt: Long?,
        val systolic: Int?,
        val diastolic: Int?,
        val pulse: Int?,
        val weightKg: Double?,
        val periodTag: String?,
    )

    private data class SnapshotProfile(
        val name: String?,
        val heightCm: Double?,
    )

    private companion object {
        const val TABLE_RECORDS = "vitals_record"
        const val TABLE_PROFILE = "profile"
        const val MAX_REPORTED_MISMATCHES = 20
    }
}

/** 迁移后数据与升级前快照不一致。调用方应恢复快照并提示用户。 */
class IntegrityMismatchException(
    val mismatches: List<String>,
) : IllegalStateException("升级后数据校验不一致：" + mismatches.joinToString("；"))

/** 校验过程本身失败（例如快照文件打不开），没有完成比对。 */
class IntegrityVerificationException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
