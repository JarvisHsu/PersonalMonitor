package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * [BackupCodec] 的 JSON 备份往返测试。
 *
 * 备份是用户换机时唯一的救命渠道，所以这里锁两层东西：
 * 1. 自己写出去的文件必须能被自己原样读回来（条数、字段、时间戳、档案）；
 * 2. 脏文件（缺版本、版本过高、缺记录列表、非法 JSON）必须落到
 *    [BackupResult.Failure] 的固定文案，让界面层能直接展示。
 */
class BackupCodecTest {
    // ---- 编码 ----

    @Test
    fun `encode 写出顶层字段并按测量时间升序排列`() {
        val late =
            record(
                measuredAt = 2_000L,
                systolic = 130,
                diastolic = 85,
                pulse = 72,
                weightKg = 70.5,
                createdAt = 3_000L,
                periodTag = "MORNING",
            )
        val early = record(measuredAt = 1_000L, weightKg = 65.0, createdAt = 1_500L)

        val root = JSONObject(BackupCodec.encode(sampleProfile, listOf(late, early), fixedNow))

        assertEquals("personal-monitor", root.getString("app"))
        assertEquals(1, BackupCodec.VERSION)
        assertEquals(BackupCodec.VERSION, root.getInt("version"))
        assertEquals(fixedNow, root.getLong("exportedAt"))
        val profile = root.getJSONObject("profile")
        assertEquals("张三", profile.getString("name"))
        assertEquals(175.0, profile.getDouble("heightCm"), 0.0)

        val records = root.getJSONArray("records")
        assertEquals(2, records.length())
        assertEquals(1_000L, records.getJSONObject(0).getLong("measuredAt"))
        assertEquals(2_000L, records.getJSONObject(1).getLong("measuredAt"))
        // 没有填的指标直接省略键，而不是写 null
        val first = records.getJSONObject(0)
        assertFalse(first.has("systolic"))
        assertFalse(first.has("diastolic"))
        assertFalse(first.has("pulse"))
        assertFalse(first.has("periodTag"))
        assertEquals(65.0, first.getDouble("weightKg"), 0.0)
        assertEquals(1_500L, first.getLong("createdAt"))
        assertEquals(130, records.getJSONObject(1).getInt("systolic"))
        assertEquals("MORNING", records.getJSONObject(1).getString("periodTag"))
    }

    @Test
    fun `encode 没有档案与记录时同样能生成文件`() {
        val root = JSONObject(BackupCodec.encode(profile = null, records = emptyList(), now = fixedNow))

        assertFalse(root.has("profile"))
        assertEquals(0, root.getJSONArray("records").length())
        assertEquals(fixedNow, root.getLong("exportedAt"))
    }

    // ---- 往返 ----

    @Test
    fun `encode 之后 decode 能完整还原档案与记录`() {
        val records =
            listOf(
                record(
                    measuredAt = 1_000L,
                    systolic = 120,
                    diastolic = 80,
                    pulse = 70,
                    weightKg = 65.0,
                    createdAt = 1_100L,
                    periodTag = "WAKE",
                ),
                record(
                    measuredAt = 2_000L,
                    systolic = 130,
                    diastolic = 85,
                    weightKg = 70.5,
                    createdAt = 2_100L,
                ),
            )

        val payload = payloadOf(BackupCodec.decode(BackupCodec.encode(sampleProfile, records, fixedNow)))

        assertEquals(fixedNow, payload.exportedAt)
        assertEquals(sampleProfile, payload.profile)
        assertEquals(records, payload.records)
    }

    // ---- 版本号 ----

    @Test
    fun `decode 拒绝高于当前版本的备份`() {
        val text = """{"app":"personal-monitor","version":2,"exportedAt":1,"records":[]}"""

        assertEquals(
            "备份文件版本（v2）高于当前应用支持的版本（v1），请先升级应用",
            failureOf(BackupCodec.decode(text)),
        )
    }

    @Test
    fun `decode 缺少版本号时给出专门文案`() {
        val noVersion = """{"app":"personal-monitor","records":[]}"""
        val zeroVersion = """{"app":"personal-monitor","version":0,"records":[]}"""

        assertEquals("备份文件缺少版本信息，可能不是本应用导出的", failureOf(BackupCodec.decode(noVersion)))
        assertEquals("备份文件缺少版本信息，可能不是本应用导出的", failureOf(BackupCodec.decode(zeroVersion)))
    }

    // ---- 失败分支 ----

    @Test
    fun `decode 空白内容与非法 JSON 分别报错`() {
        val truncated = """{"version":1,"records":["""

        assertEquals("备份文件内容为空", failureOf(BackupCodec.decode("")))
        assertEquals("备份文件内容为空", failureOf(BackupCodec.decode("  \n\t ")))
        assertEquals("文件不是有效的备份格式", failureOf(BackupCodec.decode("这不是 JSON")))
        assertEquals("文件不是有效的备份格式", failureOf(BackupCodec.decode(truncated)))
        assertEquals("文件不是有效的备份格式", failureOf(BackupCodec.decode("[]")))
    }

    @Test
    fun `decode 缺少记录列表时给出专门文案`() {
        val noRecordsKey = """{"app":"personal-monitor","version":1}"""
        val recordsIsString = """{"app":"personal-monitor","version":1,"records":"oops"}"""
        val recordsIsObject = """{"app":"personal-monitor","version":1,"records":{}}"""

        assertEquals("备份文件里没有记录列表", failureOf(BackupCodec.decode(noRecordsKey)))
        assertEquals("备份文件里没有记录列表", failureOf(BackupCodec.decode(recordsIsString)))
        assertEquals("备份文件里没有记录列表", failureOf(BackupCodec.decode(recordsIsObject)))
    }

    @Test
    fun `decode 空记录数组返回空列表而不是失败`() {
        // 空备份由界面层再提示一次（BackupScreen 会显示「备份文件里没有记录」）
        val payload = payloadOf(BackupCodec.decode("""{"app":"personal-monitor","version":1,"records":[]}"""))

        assertTrue(payload.records.isEmpty())
        assertNull(payload.profile)
        assertEquals(0L, payload.exportedAt)
    }

    // ---- 记录的宽松解析 ----

    @Test
    fun `decode 跳过 measuredAt 非法的条目`() {
        val text =
            """
            {"app":"personal-monitor","version":1,"records":[
              {"measuredAt":0,"pulse":70},
              {"measuredAt":-5,"pulse":70},
              1,
              "x",
              null,
              {"measuredAt":1000,"pulse":80}
            ]}
            """.trimIndent()

        val payload = payloadOf(BackupCodec.decode(text))

        assertEquals(1, payload.records.size)
        assertEquals(1_000L, payload.records.single().measuredAt)
        assertEquals(80, payload.records.single().pulse)
        // 缺少 createdAt 时回退为 measuredAt
        assertEquals(1_000L, payload.records.single().createdAt)
    }

    @Test
    fun `decode 把缺失或 null 的指标解析为 null`() {
        val text =
            """
            {"app":"personal-monitor","version":1,"records":[
              {"measuredAt":1000,"systolic":null,"diastolic":null,"pulse":70,"weightKg":null,"periodTag":""}
            ]}
            """.trimIndent()

        val record = payloadOf(BackupCodec.decode(text)).records.single()

        assertNull(record.systolic)
        assertNull(record.diastolic)
        assertEquals(70, record.pulse)
        assertNull(record.weightKg)
        assertNull(record.periodTag)
    }

    @Test
    fun `decode 丢弃没有任何指标的记录`() {
        val text =
            """
            {"app":"personal-monitor","version":1,"records":[
              {"measuredAt":1000,"periodTag":"WAKE"},
              {"measuredAt":2000,"systolic":null,"weightKg":null,"periodTag":"BEFORE_SLEEP"},
              {"measuredAt":3000,"pulse":80}
            ]}
            """.trimIndent()

        val records = payloadOf(BackupCodec.decode(text)).records

        assertEquals(1, records.size)
        assertEquals(3000L, records.single().measuredAt)
        assertEquals(80, records.single().pulse)
    }

    @Test
    fun `decode 只在姓名与身高都有效时还原档案，无效档案标记 profileDropped`() {
        val prefix = """{"app":"personal-monitor","version":1,"records":[],"profile":"""
        val profileJson = """{"name":"张三","heightCm":175.0}"""
        val valid = payloadOf(BackupCodec.decode(prefix + profileJson + "}"))
        assertEquals(sampleProfile, valid.profile)
        assertFalse(valid.profileDropped)

        // 姓名空白 / 身高缺失 / 身高为 0 时丢弃档案，同时通过 profileDropped 告诉界面提示「档案未恢复」
        val blankNameJson = """{"name":" ","heightCm":175}"""
        val blank = payloadOf(BackupCodec.decode(prefix + blankNameJson + "}"))
        assertNull(blank.profile)
        assertTrue(blank.profileDropped)
        val noHeightJson = """{"name":"张三"}"""
        val noHeight = payloadOf(BackupCodec.decode(prefix + noHeightJson + "}"))
        assertNull(noHeight.profile)
        assertTrue(noHeight.profileDropped)
        val zeroHeightJson = """{"name":"张三","heightCm":0}"""
        val zeroHeight = payloadOf(BackupCodec.decode(prefix + zeroHeightJson + "}"))
        assertNull(zeroHeight.profile)
        assertTrue(zeroHeight.profileDropped)
    }

    @Test
    fun `decode 非法数值按缺失处理，越界值也被丢弃`() {
        val text =
            """
            {"app":"personal-monitor","version":1,"records":[
              {"measuredAt":1000,"systolic":"abc","diastolic":90,"weightKg":"abc"},
              {"measuredAt":2000,"systolic":"70","diastolic":400,"pulse":1000,"weightKg":-1}
            ]}
            """.trimIndent()

        val records = payloadOf(BackupCodec.decode(text)).records

        // 第一条：非法字符串按缺失，合法的舒张压保留
        assertEquals(1, records.size)
        val first = records.single()
        assertEquals(1000L, first.measuredAt)
        assertNull(first.systolic)
        assertNull(first.weightKg)
        assertEquals(90, first.diastolic)
        // 第二条：数字字符串（非 JSON 数字）/ 越界值全被判非法 → 没有任何指标 → 整条丢弃
    }

    @Test
    fun `decode 拒绝缺少或错误 app 标识的文件`() {
        val noApp = """{"version":1,"records":[]}"""
        val wrongApp = """{"app":"other-app","version":1,"records":[]}"""

        assertEquals("这不是本应用导出的备份文件", failureOf(BackupCodec.decode(noApp)))
        assertEquals("这不是本应用导出的备份文件", failureOf(BackupCodec.decode(wrongApp)))
    }

    @Test
    fun `encode 跳过非有限体重且不抛异常`() {
        val records =
            listOf(
                record(measuredAt = 1_000L, systolic = 120, weightKg = Double.NaN, createdAt = 1_000L),
                record(measuredAt = 2_000L, weightKg = Double.POSITIVE_INFINITY, createdAt = 2_000L),
            )

        val root = JSONObject(BackupCodec.encode(null, records, fixedNow))

        val first = root.getJSONArray("records").getJSONObject(0)
        assertEquals(120, first.getInt("systolic"))
        assertFalse(first.has("weightKg"))
        val second = root.getJSONArray("records").getJSONObject(1)
        assertFalse(second.has("weightKg"))
        assertFalse(second.has("systolic"))
    }

    // ---- 合并去重 ----

    @Test
    fun `merge 只返回新增记录并统计跳过的重复数`() {
        val existing = listOf(record(measuredAt = 1_000L, systolic = 120, diastolic = 80, pulse = 70))
        val duplicateOfExisting =
            record(
                measuredAt = 1_000L,
                systolic = 120,
                diastolic = 80,
                pulse = 70,
                createdAt = 9_999L,
                periodTag = "MORNING",
            )
        val newRecord = record(measuredAt = 2_000L, systolic = 130, diastolic = 85, pulse = 75)
        val sameAsNewRecord = newRecord.copy(createdAt = 2_001L)

        val merged = BackupCodec.merge(existing, listOf(duplicateOfExisting, newRecord, sameAsNewRecord))

        // createdAt / periodTag 不参与去重，只看测量时间与四项指标
        assertEquals(listOf(newRecord), merged.added)
        assertEquals(2, merged.skipped)
    }

    @Test
    fun `identityKey 由测量时间与四项指标拼成`() {
        val record = record(measuredAt = 1_000L, systolic = 120, diastolic = 80, pulse = 70, weightKg = 70.0)

        assertEquals("1000|120|80|70|70.0", BackupCodec.identityKey(record))
    }

    // ---- 文件名 ----

    @Test
    fun `defaultFileName 使用本地日期且不含横线`() {
        assertEquals(
            "血压体重记录备份_20260102.json",
            BackupCodec.defaultFileName(fixedNow),
        )
    }

    // ---- 工具 ----

    private fun record(
        measuredAt: Long,
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
        createdAt: Long = measuredAt,
        periodTag: String? = null,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = createdAt,
            periodTag = periodTag,
        )

    private fun payloadOf(result: BackupResult): BackupPayload =
        when (result) {
            is BackupResult.Success -> result.payload
            is BackupResult.Failure -> throw AssertionError("期望 Success，实际 Failure：${result.message}")
        }

    private fun failureOf(result: BackupResult): String =
        when (result) {
            is BackupResult.Failure -> result.message
            is BackupResult.Success -> throw AssertionError("期望 Failure，实际 Success：${result.payload}")
        }

    private companion object {
        val sampleProfile = ProfileEntity(name = "张三", heightCm = 175.0)
        val fixedNow: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 1, 2, 3, 4))
    }
}
