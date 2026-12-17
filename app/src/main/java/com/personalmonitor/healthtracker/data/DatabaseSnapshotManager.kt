package com.personalmonitor.healthtracker.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 升级前数据库快照，纯文件 / SQLite 头读写，不依赖 Room。
 *
 * [HealthDatabase.get] 在 `Room.databaseBuilder(...)` **之前**调用
 * [snapshotBeforeUpgrade]：只要磁盘上的 `user_version` 比当前版本旧，就先把
 * `health.db`（以及可能存在的 `-wal` / `-shm`）原样复制一份，再让 Room 去迁移。
 * 复制失败会抛 [SnapshotFailedException]，调用方必须**放弃打开数据库**——
 * 宁可这次不进应用，也不能拿用户数据去赌迁移一定成功。
 *
 * 快照与数据库同目录，命名规则（同 [HealthDatabase.DB_NAME]）：
 *
 * ```
 * health.db.pre-v<旧版本号>-<yyyyMMdd-HHmmss>          // 数据库迁移前
 * health.db.pre-update-<yyyyMMdd-HHmmss>               // 应用内更新（安装新 APK）前
 * health.db.pre-...-wal
 * health.db.pre-...-shm
 * ```
 *
 * 两种快照共享同一个「最近 [maxSnapshots] 份」的保留策略。
 *
 * 构造参数全部可注入（时钟、复制函数、版本读取函数），测试不用真的把磁盘写满。
 */
class DatabaseSnapshotManager(
    private val databaseFile: File,
    private val maxSnapshots: Int = MAX_SNAPSHOTS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val copyFile: (source: File, target: File) -> Unit = ::copyFileTo,
    private val readVersion: (File) -> Int = ::readUserVersionFromFile,
) {
    init {
        require(maxSnapshots > 0) { "maxSnapshots 必须大于 0" }
    }

    /**
     * 数据库文件存在且版本落后时生成快照，返回主快照文件；无需升级返回 null。
     *
     * 这里**不**判断文件是否可写：不可写时直接抛 [SnapshotFailedException]，
     * 由调用方拦住升级。
     */
    fun snapshotBeforeUpgrade(currentVersion: Int): File? {
        if (!databaseFile.isFile) return null
        val oldVersion = readVersion(databaseFile)
        if (oldVersion >= currentVersion) return null

        val snapshot = File(databaseFile.parentFile, snapshotFileName(oldVersion, clock()))
        try {
            copyDatabaseFiles(databaseFile, snapshot)
        } catch (e: IOException) {
            deleteSnapshotFiles(snapshot)
            throw SnapshotFailedException(SnapshotFailedException.Reason.COPY_FAILED, e)
        } catch (e: SecurityException) {
            deleteSnapshotFiles(snapshot)
            throw SnapshotFailedException(SnapshotFailedException.Reason.COPY_FAILED, e)
        }
        pruneOldSnapshots()
        return snapshot
    }

    /**
     * 应用内更新前强制快照，命名 `health.db.pre-update-<yyyyMMdd-HHmmss>`。
     *
     * 与 [snapshotBeforeUpgrade] 的区别：安装新 APK 时数据库版本可能还没变，
     * 但用户仍要求「点安装前留一份」，所以这里不比较 `user_version`，文件存在就复制。
     * 失败抛 [SnapshotFailedException]，调用方必须放弃安装。
     */
    fun snapshotBeforeInstall(now: Long = clock()): File? {
        if (!databaseFile.isFile) return null
        val snapshot = File(databaseFile.parentFile, installSnapshotFileName(now))
        try {
            copyDatabaseFiles(databaseFile, snapshot)
        } catch (e: IOException) {
            deleteSnapshotFiles(snapshot)
            throw SnapshotFailedException(SnapshotFailedException.Reason.COPY_FAILED, e)
        } catch (e: SecurityException) {
            deleteSnapshotFiles(snapshot)
            throw SnapshotFailedException(SnapshotFailedException.Reason.COPY_FAILED, e)
        }
        pruneOldSnapshots()
        return snapshot
    }

    /** 当前目录下所有主快照文件（不含 `-wal` / `-shm`），按时间戳从新到旧。 */
    fun listSnapshots(): List<File> {
        val parent = databaseFile.parentFile ?: return emptyList()
        val pattern = snapshotNamePattern()
        return (parent.listFiles() ?: emptyArray())
            .filter { it.isFile && pattern.matches(it.name) }
            .sortedWith(
                compareByDescending<File> { timestampOf(it) }
                    .thenByDescending { it.name },
            )
    }

    /** 只保留最新 [maxSnapshots] 份快照；删除失败不影响本次升级（最多多占磁盘）。 */
    fun pruneOldSnapshots() {
        listSnapshots().drop(maxSnapshots).forEach { old ->
            deleteSnapshotFiles(old)
        }
    }

    /**
     * 用快照覆盖当前数据库文件，供「迁移后校验不一致」时回滚。
     *
     * 调用前必须先关闭 Room。复制顺序：先把快照复制成 `*.restore-tmp`，
     * 就绪后再删除线上文件并改名，避免复制到一半把线上库毁掉。
     */
    fun restoreSnapshot(snapshot: File) {
        require(snapshot.isFile) { "快照不存在：${snapshot.name}" }
        val parent = databaseFile.parentFile
        val restoreFile = File(parent, "${databaseFile.name}.restore-tmp")
        try {
            copyDatabaseFiles(snapshot, restoreFile)
            // 先删旧 sidecar：否则旧 WAL 会套在回滚后的主文件上，等于污染数据。
            SIDECAR_SUFFIXES.forEach { suffix -> deleteQuietly(File(databaseFile.path + suffix)) }
            replaceFile(restoreFile, databaseFile)
            SIDECAR_SUFFIXES.forEach { suffix ->
                val source = File(restoreFile.path + suffix)
                if (source.isFile) replaceFile(source, File(databaseFile.path + suffix))
            }
        } finally {
            deleteSnapshotFiles(restoreFile)
        }
    }

    /** 快照命名（测试也直接用它断言规则）。 */
    fun snapshotFileName(
        oldVersion: Int,
        timestampMillis: Long,
    ): String = "${databaseFile.name}.pre-v$oldVersion-${formatTimestamp(timestampMillis)}"

    /** 安装前快照命名，与 [snapshotFileName] 同目录、同保留策略。 */
    fun installSnapshotFileName(timestampMillis: Long): String =
        "${databaseFile.name}.pre-update-${formatTimestamp(timestampMillis)}"

    private fun snapshotNamePattern(): Regex =
        Regex("^${Regex.escape(databaseFile.name)}\\.(?:pre-v\\d+|pre-update)-(\\d{8}-\\d{6})$")

    private fun snapshotTimestampPattern(): Regex = Regex("-(\\d{8}-\\d{6})$")

    private fun timestampOf(snapshot: File): String =
        snapshotTimestampPattern()
            .find(snapshot.name)
            ?.groupValues
            ?.get(1)
            .orEmpty()

    private fun formatTimestamp(timestampMillis: Long): String =
        SimpleDateFormat(SNAPSHOT_TIMESTAMP_PATTERN, Locale.US)
            .apply { timeZone = TimeZone.getDefault() }
            .format(Date(timestampMillis))

    private fun copyDatabaseFiles(
        source: File,
        target: File,
    ) {
        copyFile(source, target)
        SIDECAR_SUFFIXES.forEach { suffix ->
            val sidecar = File(source.path + suffix)
            if (sidecar.isFile) copyFile(sidecar, File(target.path + suffix))
        }
    }

    private fun deleteSnapshotFiles(snapshot: File) {
        deleteQuietly(snapshot)
        SIDECAR_SUFFIXES.forEach { suffix -> deleteQuietly(File(snapshot.path + suffix)) }
    }

    private fun replaceFile(
        source: File,
        target: File,
    ) {
        deleteQuietly(target)
        if (!source.renameTo(target)) {
            copyFile(source, target)
            deleteQuietly(source)
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching { file.delete() }
    }

    companion object {
        /** 默认保留的快照份数。 */
        const val MAX_SNAPSHOTS: Int = 3

        private const val SNAPSHOT_TIMESTAMP_PATTERN = "yyyyMMdd-HHmmss"

        private val SIDECAR_SUFFIXES = listOf("-wal", "-shm")
    }
}

private fun copyFileTo(
    source: File,
    target: File,
) {
    target.parentFile?.mkdirs()
    FileInputStream(source).use { input ->
        FileOutputStream(target).use { output ->
            input.copyTo(output)
            // fsync：返回成功前确保快照真的落盘，而不是停在页缓存里。
            output.fd.sync()
        }
    }
    if (target.length() != source.length()) {
        throw IOException("快照复制不完整：${source.name}（${source.length()} → ${target.length()} 字节）")
    }
}

private fun readUserVersionFromFile(databaseFile: File): Int =
    try {
        SQLiteDatabase
            .openDatabase(
                databaseFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).use { db ->
                db.rawQuery("PRAGMA user_version", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }
    } catch (e: SQLiteException) {
        throw SnapshotFailedException(SnapshotFailedException.Reason.VERSION_UNREADABLE, e)
    }

/**
 * 升级前快照失败。**调用方看到它就不应该再打开数据库**。
 *
 * [userMessage] 是给界面显示的文案；技术细节在 cause 里。
 */
class SnapshotFailedException(
    val reason: Reason,
    cause: Throwable? = null,
) : IllegalStateException(
        when (reason) {
            Reason.COPY_FAILED -> COPY_FAILED_MESSAGE
            Reason.VERSION_UNREADABLE -> VERSION_UNREADABLE_MESSAGE
        },
        cause,
    ) {
    enum class Reason {
        /** 复制快照失败：磁盘满、IO 错误、目录不可写等。 */
        COPY_FAILED,

        /** 连旧库的 `user_version` 都读不出来，无法判断要不要迁移。 */
        VERSION_UNREADABLE,
    }

    /** 可以直接显示在错误页上的中文文案。 */
    val userMessage: String
        get() = message.orEmpty()

    companion object {
        /** 用户最高优先级要求：存储不足时明确提示，不进入应用。 */
        const val COPY_FAILED_MESSAGE: String = "存储空间不足，暂无法升级，请清理后重试"
        const val VERSION_UNREADABLE_MESSAGE: String = "数据库文件暂时无法读取，请稍后重试"
    }
}
