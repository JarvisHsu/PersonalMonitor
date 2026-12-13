package com.personalmonitor.healthtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迁移策略的「硬约束」。
 *
 * 规则只有一条：**数据库版本号 +1 时，必须同时补上对应的迁移**。
 * 少了迁移，老用户升级会崩或者被 Room 清库；这类错误在开发机上很难被发现，
 * 所以把它变成一条会红的测试，而不是靠人记住。
 */
class HealthDatabaseMigrationPolicyTest {
    @Test
    fun `迁移链从 1 开始且首尾相接`() {
        assertTrue("至少要有一条迁移", HealthDatabase.MIGRATIONS.isNotEmpty())

        var expectedStart = 1
        for (migration in HealthDatabase.MIGRATIONS) {
            assertEquals(
                "迁移链断在 v$expectedStart 上：应为 $expectedStart→${expectedStart + 1}",
                expectedStart,
                migration.startVersion,
            )
            assertEquals(expectedStart + 1, migration.endVersion)
            expectedStart += 1
        }
    }

    @Test
    fun `迁移链恰好覆盖到当前数据库版本`() {
        val covered =
            HealthDatabase.MIGRATIONS.map { it.endVersion }.max()

        assertEquals(
            "DB_VERSION=${HealthDatabase.DB_VERSION} 但迁移只覆盖到 v$covered：" +
                "版本升级时必须同时新增迁移",
            HealthDatabase.DB_VERSION,
            covered,
        )
    }

    @Test
    fun `迁移数量等于版本号减一`() {
        assertEquals(
            "从 v1 升到 v${HealthDatabase.DB_VERSION} 需要 ${HealthDatabase.DB_VERSION - 1} 条迁移",
            HealthDatabase.DB_VERSION - 1,
            HealthDatabase.MIGRATIONS.size,
        )
    }
}
