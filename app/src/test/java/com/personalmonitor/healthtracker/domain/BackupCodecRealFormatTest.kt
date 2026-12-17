package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「手机端真实备份格式」的兼容性回归。
 *
 * fixture 是从真机上导出的备份里**脱敏提取的结构**（键名、键省略规则、`periodTag` 用枚举名），
 * 数值与姓名都换掉了，不含任何真实个人数据。目的：以后改动 `BackupCodec` 时，
 * 一旦把格式改得不兼容（例如把 null 写成 `"periodTag": null`、或把枚举名改成中文标签），
 * 这里立刻会红。
 */
class BackupCodecRealFormatTest {
    /** 与真机导出一致的结构：null 指标/时段直接省略键，periodTag 存枚举名。 */
    private val realFormatFixture =
        """
        {
          "app": "personal-monitor",
          "version": 1,
          "exportedAt": 1797164761588,
          "profile": { "name": "张三", "heightCm": 175 },
          "records": [
            { "measuredAt": 1792886400000, "createdAt": 1793608983981,
              "systolic": 129, "diastolic": 96, "pulse": 77, "weightKg": 92.9 },
            { "measuredAt": 1797000000000, "createdAt": 1797000000000,
              "systolic": 131, "diastolic": 87, "pulse": 73, "weightKg": 90,
              "periodTag": "WAKE" },
            { "measuredAt": 1797100000000, "createdAt": 1797100000000,
              "pulse": 68, "periodTag": "BEFORE_SLEEP" }
          ]
        }
        """.trimIndent()

    @Test
    fun `能解码手机端导出的真实格式`() {
        val result = BackupCodec.decode(realFormatFixture)

        assertTrue("应解析成功，实际：$result", result is BackupResult.Success)
        val payload = (result as BackupResult.Success).payload
        assertEquals("张三", payload.profile?.name)
        assertEquals(175.0, payload.profile!!.heightCm, 1.0E-9)
        assertEquals(3, payload.records.size)
        assertEquals(1797164761588L, payload.exportedAt)
    }

    @Test
    fun `缺失的键被解析为 null 而不是 0`() {
        val payload = (BackupCodec.decode(realFormatFixture) as BackupResult.Success).payload
        val withOnlyPulse = payload.records.last()

        assertNull(withOnlyPulse.systolic)
        assertNull(withOnlyPulse.diastolic)
        assertEquals(68, withOnlyPulse.pulse)
        assertNull(withOnlyPulse.weightKg)
        assertEquals("BEFORE_SLEEP", withOnlyPulse.periodTag)
    }

    @Test
    fun `只有时段标签、没有任何指标的旧记录被过滤`() {
        val legacyEmptyRecord =
            """
            {
              "app": "personal-monitor",
              "version": 1,
              "exportedAt": 1797164761588,
              "records": [
                { "measuredAt": 1797100000000, "createdAt": 1797100000000, "periodTag": "BEFORE_SLEEP" },
                { "measuredAt": 1797100000001, "createdAt": 1797100000001, "pulse": 68 }
              ]
            }
            """.trimIndent()

        val payload = (BackupCodec.decode(legacyEmptyRecord) as BackupResult.Success).payload

        assertEquals(1, payload.records.size)
        assertEquals(68, payload.records.single().pulse)
    }

    @Test
    fun `时段标签按枚举名解析与回写`() {
        val payload = (BackupCodec.decode(realFormatFixture) as BackupResult.Success).payload
        val byTag = payload.records.associateBy { it.periodTag }

        assertTrue("应保留 WAKE", byTag.containsKey("WAKE"))
        assertTrue("应保留 BEFORE_SLEEP", byTag.containsKey("BEFORE_SLEEP"))

        val reEncoded = BackupCodec.encode(payload.profile, payload.records)
        assertTrue("回写时应保留枚举名 WAKE", reEncoded.contains("\"WAKE\""))
        assertTrue("回写时应保留枚举名 BEFORE_SLEEP", reEncoded.contains("\"BEFORE_SLEEP\""))
    }

    @Test
    fun `编码时 null 的时段标签不写键`() {
        val records =
            listOf(
                VitalsRecordEntity(measuredAt = 1L, systolic = 120, diastolic = 80, createdAt = 1L),
            )

        val encoded = BackupCodec.encode(null, records)

        assertTrue("不应写成 null 键，实际：$encoded", !encoded.contains("\"periodTag\":null"))
        assertTrue("应省略 periodTag 键", !encoded.contains("periodTag"))
    }

    @Test
    fun `解码再编码再解码数据不丢`() {
        val first = (BackupCodec.decode(realFormatFixture) as BackupResult.Success).payload
        val reEncoded = BackupCodec.encode(first.profile, first.records)
        val second = (BackupCodec.decode(reEncoded) as BackupResult.Success).payload

        assertEquals(first.records.size, second.records.size)
        assertEquals(first.profile?.name, second.profile?.name)
        assertEquals(
            first.records.map { it.measuredAt }.sorted(),
            second.records.map { it.measuredAt }.sorted(),
        )
    }
}
