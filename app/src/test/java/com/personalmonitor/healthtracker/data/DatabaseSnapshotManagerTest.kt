package com.personalmonitor.healthtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * [DatabaseSnapshotManager] 的纯文件行为：命名、复制、保留 3 份、失败处理、回滚。
 *
 * 时钟 / 复制函数 / 版本读取都可注入，所以「磁盘满」「不可写」这类场景不需要真的把磁盘写满。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseSnapshotManagerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var directory: File
    private lateinit var databaseFile: File

    @Before
    fun setUp() {
        directory = temp.newFolder("databases")
        databaseFile = File(directory, "health.db")
    }

    @Test
    fun `数据库文件不存在时不生成快照`() {
        val snapshot = manager().snapshotBeforeUpgrade(currentVersion = 2)

        assertNull(snapshot)
        assertEquals(emptyList<String>(), snapshotNames())
    }

    @Test
    fun `版本号不落后时不生成快照`() {
        databaseFile.writeText("already-v2")

        val snapshot =
            manager(readVersion = { 2 }).snapshotBeforeUpgrade(currentVersion = 2)

        assertNull(snapshot)
        assertEquals(emptyList<String>(), snapshotNames())
    }

    @Test
    fun `快照复制主库与 WAL SHM 且命名含旧版本与时间戳`() {
        databaseFile.writeText("main-bytes")
        File(databaseFile.path + "-wal").writeText("wal-bytes")
        File(databaseFile.path + "-shm").writeText("shm-bytes")
        val manager = manager(clock = { FIXED_TIMESTAMP })

        val snapshot = manager.snapshotBeforeUpgrade(currentVersion = 2)

        assertNotNull(snapshot)
        val main = requireNotNull(snapshot)
        assertEquals(manager.snapshotFileName(1, FIXED_TIMESTAMP), main.name)
        assertTrue("命名应含旧版本 v1", main.name.startsWith("health.db.pre-v1-"))
        assertEquals("main-bytes", main.readText())
        assertEquals("wal-bytes", File(main.path + "-wal").readText())
        assertEquals("shm-bytes", File(main.path + "-shm").readText())
        assertTrue("主快照大小应大于 0", main.length() > 0)
    }

    @Test
    fun `只保留最近三份快照并清掉旧 sidecar`() {
        val names =
            (1..5).map { index ->
                "health.db.pre-v1-20260101-00000$index"
            }
        names.forEach { name -> File(directory, name).writeText(name) }
        File(directory, "${names[0]}-wal").writeText("old-wal")
        File(directory, "${names[0]}-shm").writeText("old-shm")

        manager().pruneOldSnapshots()

        assertEquals(
            listOf(names[2], names[3], names[4]),
            snapshotNames().sorted(),
        )
        assertFalse(File(directory, "${names[0]}-wal").exists())
        assertFalse(File(directory, "${names[0]}-shm").exists())
        assertFalse(File(directory, "${names[1]}-wal").exists())
    }

    @Test
    fun `快照复制失败抛 SnapshotFailedException 且不留下半份快照`() {
        databaseFile.writeText("main-bytes")
        File(databaseFile.path + "-wal").writeText("wal-bytes")
        val failingCopy: (File, File) -> Unit = { source, target ->
            if (source.name.endsWith("-wal")) {
                throw IOException("No space left on device")
            }
            source.copyTo(target, overwrite = true)
        }

        val error =
            assertThrows(SnapshotFailedException::class.java) {
                manager(copyFile = failingCopy).snapshotBeforeUpgrade(currentVersion = 2)
            }

        assertEquals(SnapshotFailedException.Reason.COPY_FAILED, error.reason)
        assertEquals("存储空间不足，暂无法升级，请清理后重试", error.userMessage)
        assertEquals(emptyList<String>(), snapshotNames())
        assertEquals("主库不应被改动", "main-bytes", databaseFile.readText())
    }

    @Test
    fun `旧库读不出 user_version 时抛 SnapshotFailedException`() {
        databaseFile.writeText("this is not a sqlite database")

        val error =
            assertThrows(SnapshotFailedException::class.java) {
                DatabaseSnapshotManager(databaseFile).snapshotBeforeUpgrade(currentVersion = 2)
            }

        assertEquals(SnapshotFailedException.Reason.VERSION_UNREADABLE, error.reason)
        assertEquals("数据库文件暂时无法读取，请稍后重试", error.userMessage)
    }

    @Test
    fun `恢复快照会覆盖主库并清掉线上旧 WAL`() {
        val snapshot = File(directory, "health.db.pre-v1-20260101-000000")
        snapshot.writeText("old-main")
        File(snapshot.path + "-wal").writeText("old-wal")
        databaseFile.writeText("new-main")
        File(databaseFile.path + "-wal").writeText("stale-wal")
        File(databaseFile.path + "-shm").writeText("stale-shm")

        manager().restoreSnapshot(snapshot)

        assertEquals("old-main", databaseFile.readText())
        assertEquals("old-wal", File(databaseFile.path + "-wal").readText())
        assertFalse("旧 SHM 必须删掉，不能套在回滚后的主库上", File(databaseFile.path + "-shm").exists())
        assertFalse("临时文件不应残留", File(databaseFile.path + ".restore-tmp").exists())
    }

    @Test
    fun `安装前快照不比较版本且命名 pre-update`() {
        databaseFile.writeText("main-bytes")
        File(databaseFile.path + "-wal").writeText("wal-bytes")
        val manager = manager()

        val snapshot = manager.snapshotBeforeInstall(FIXED_TIMESTAMP)

        assertNotNull(snapshot)
        val main = requireNotNull(snapshot)
        assertEquals(manager.installSnapshotFileName(FIXED_TIMESTAMP), main.name)
        assertTrue("命名应含 pre-update", main.name.startsWith("health.db.pre-update-"))
        assertEquals("main-bytes", main.readText())
        assertEquals("wal-bytes", File(main.path + "-wal").readText())
    }

    @Test
    fun `安装前快照失败抛 SnapshotFailedException`() {
        databaseFile.writeText("main-bytes")
        val failingCopy: (File, File) -> Unit = { _, _ ->
            throw IOException("No space left on device")
        }

        val error =
            assertThrows(SnapshotFailedException::class.java) {
                manager(copyFile = failingCopy).snapshotBeforeInstall(FIXED_TIMESTAMP)
            }

        assertEquals(SnapshotFailedException.Reason.COPY_FAILED, error.reason)
        assertEquals(emptyList<String>(), snapshotNames())
    }

    private fun manager(
        clock: () -> Long = { FIXED_TIMESTAMP },
        copyFile: (File, File) -> Unit = { source, target -> source.copyTo(target, overwrite = true) },
        readVersion: (File) -> Int = { 1 },
    ): DatabaseSnapshotManager =
        DatabaseSnapshotManager(
            databaseFile = databaseFile,
            clock = clock,
            copyFile = copyFile,
            readVersion = readVersion,
        )

    private fun snapshotNames(): List<String> =
        (directory.listFiles() ?: emptyArray())
            .map { it.name }
            .filter { it.startsWith("health.db.pre-") && !it.endsWith("-wal") && !it.endsWith("-shm") }

    private companion object {
        /** 2026-01-01 00:00:00 UTC 附近的一个固定时刻，只用于稳定命名。 */
        const val FIXED_TIMESTAMP = 1_767_225_600_000L
    }
}
