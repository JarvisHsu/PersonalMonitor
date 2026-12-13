package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * DAO 的真实 SQL 行为测试（Robolectric + 内存 Room）。
 *
 * 这里验证的不是 Kotlin 逻辑，而是**写进 SQL 的语义**：排序、区间闭开、取最新一条、
 * upsert 单行档案、级联删除等。这些如果写错，UI 看起来正常但数据会悄悄错。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HealthDaoTest {
    private lateinit var database: HealthDatabase
    private lateinit var recordDao: VitalsRecordDao
    private lateinit var profileDao: ProfileDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        recordDao = database.vitalsRecordDao()
        profileDao = database.profileDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun record(
        measuredAt: Long,
        systolic: Int? = 120,
        diastolic: Int? = 80,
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

    // ---- 写入与读取 ----

    @Test
    fun `插入后能按原字段读回`() =
        runBlocking {
            val id =
                recordDao.insert(
                    record(
                        measuredAt = 1_000L,
                        systolic = 130,
                        diastolic = 85,
                        pulse = 70,
                        weightKg = 68.5,
                        periodTag = "晨起",
                    ),
                )

            val saved = recordDao.observeAll().first().single()
            assertTrue(id > 0)
            assertEquals(id, saved.id)
            assertEquals(1_000L, saved.measuredAt)
            assertEquals(130, saved.systolic)
            assertEquals(85, saved.diastolic)
            assertEquals(70, saved.pulse)
            assertEquals(68.5, saved.weightKg!!, 1.0E-9)
            assertEquals("晨起", saved.periodTag)
        }

    @Test
    fun `可空指标存成 null 而不是 0`() =
        runBlocking {
            recordDao.insert(
                record(measuredAt = 1_000L, systolic = null, diastolic = null, pulse = null, weightKg = null),
            )

            val saved = recordDao.observeAll().first().single()
            assertNull(saved.systolic)
            assertNull(saved.diastolic)
            assertNull(saved.pulse)
            assertNull(saved.weightKg)
            assertEquals(false, saved.hasAnyValue())
        }

    @Test
    fun `observeAll 按测量时间倒序`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 1_000L))
            recordDao.insert(record(measuredAt = 3_000L))
            recordDao.insert(record(measuredAt = 2_000L))

            val times = recordDao.observeAll().first().map { it.measuredAt }
            assertEquals(listOf(3_000L, 2_000L, 1_000L), times)
        }

    @Test
    fun `observeAll 同一时刻按 id 倒序`() =
        runBlocking {
            val first = recordDao.insert(record(measuredAt = 5_000L))
            val second = recordDao.insert(record(measuredAt = 5_000L))

            val ids = recordDao.observeAll().first().map { it.id }
            assertEquals(listOf(second, first), ids)
        }

    @Test
    fun `observeLatest 只返回最新一条`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 1_000L, systolic = 110))
            recordDao.insert(record(measuredAt = 9_000L, systolic = 140))
            recordDao.insert(record(measuredAt = 5_000L, systolic = 120))

            val latest = recordDao.observeLatest().first()
            assertEquals(9_000L, latest?.measuredAt)
            assertEquals(140, latest?.systolic)
        }

    @Test
    fun `空表时 observeLatest 返回 null`() =
        runBlocking {
            assertNull(recordDao.observeLatest().first())
        }

    // ---- 区间查询 ----

    @Test
    fun `observeRange 是闭区间且按时间升序`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 999L))
            recordDao.insert(record(measuredAt = 1_000L))
            recordDao.insert(record(measuredAt = 2_000L))
            recordDao.insert(record(measuredAt = 3_000L))
            recordDao.insert(record(measuredAt = 3_001L))

            val times = recordDao.observeRange(1_000L, 3_000L).first().map { it.measuredAt }
            assertEquals(listOf(1_000L, 2_000L, 3_000L), times)
        }

    @Test
    fun `observeRange 区间为空时返回空列表`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 1_000L))
            assertTrue(recordDao.observeRange(2_000L, 3_000L).first().isEmpty())
        }

    // ---- 更新与删除 ----

    @Test
    fun `update 会改掉除 id 外的所有字段`() =
        runBlocking {
            val id = recordDao.insert(record(measuredAt = 1_000L, systolic = 120, weightKg = 70.0))
            val saved = recordDao.observeAll().first().single()

            recordDao.update(
                saved.copy(
                    measuredAt = 2_000L,
                    systolic = 135,
                    diastolic = 90,
                    pulse = 66,
                    weightKg = 69.2,
                    periodTag = "睡前",
                ),
            )

            val updated = recordDao.observeAll().first().single()
            assertEquals(id, updated.id)
            assertEquals(2_000L, updated.measuredAt)
            assertEquals(135, updated.systolic)
            assertEquals(90, updated.diastolic)
            assertEquals(66, updated.pulse)
            assertEquals(69.2, updated.weightKg!!, 1.0E-9)
            assertEquals("睡前", updated.periodTag)
            assertEquals(1, recordDao.count())
        }

    @Test
    fun `deleteById 只删指定记录`() =
        runBlocking {
            val keep = recordDao.insert(record(measuredAt = 1_000L))
            val drop = recordDao.insert(record(measuredAt = 2_000L))

            recordDao.deleteById(drop)

            val remaining = recordDao.observeAll().first()
            assertEquals(1, remaining.size)
            assertEquals(keep, remaining.single().id)
        }

    @Test
    fun `删除不存在的 id 不报错`() =
        runBlocking {
            recordDao.deleteById(404L)
            assertEquals(0, recordDao.count())
        }

    @Test
    fun `replaceAll 清空旧记录并写入新记录`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 1_000L, systolic = 110))
            recordDao.insert(record(measuredAt = 2_000L, systolic = 115))

            recordDao.replaceAll(
                listOf(
                    record(measuredAt = 5_000L, systolic = 130),
                    record(measuredAt = 6_000L, systolic = 140),
                ),
            )

            val all = recordDao.observeAll().first()
            assertEquals(2, all.size)
            assertEquals(listOf(6_000L, 5_000L), all.map { it.measuredAt })
            assertEquals(listOf(140, 130), all.map { it.systolic })
        }

    @Test
    fun `replaceAll 传空列表会清空全部记录`() =
        runBlocking {
            recordDao.insert(record(measuredAt = 1_000L))
            recordDao.insert(record(measuredAt = 2_000L))

            recordDao.replaceAll(emptyList())

            assertEquals(0, recordDao.count())
        }

    // ---- 批量与计数 ----

    @Test
    fun `insertAll 返回每一行的 id 且保持入参顺序`() =
        runBlocking {
            val ids =
                recordDao.insertAll(
                    listOf(
                        record(measuredAt = 1_000L),
                        record(measuredAt = 2_000L),
                        record(measuredAt = 3_000L),
                    ),
                )

            assertEquals(3, ids.size)
            assertEquals(ids.sorted(), ids)
            assertEquals(3, recordDao.count())
        }

    @Test
    fun `count 反映实际行数`() =
        runBlocking {
            assertEquals(0, recordDao.count())
            recordDao.insert(record(measuredAt = 1_000L))
            recordDao.insert(record(measuredAt = 2_000L))
            assertEquals(2, recordDao.count())
        }

    // ---- 档案（单行表） ----

    @Test
    fun `档案 upsert 两次只有一行且是后写的值`() =
        runBlocking {
            profileDao.upsert(ProfileEntity(name = "张三", heightCm = 175.0))
            profileDao.upsert(ProfileEntity(name = "李四", heightCm = 180.0))

            val profile = profileDao.get()
            assertEquals("李四", profile?.name)
            assertEquals(180.0, profile!!.heightCm, 1.0E-9)
        }

    @Test
    fun `档案主键固定为 1`() =
        runBlocking {
            profileDao.upsert(ProfileEntity(id = 999, name = "张三", heightCm = 175.0))

            // 查询写死了 id = 1，插 999 之后依然读不到
            assertNull(profileDao.get())
            assertEquals(ProfileEntity.SINGLETON_ID, 1)
        }

    @Test
    fun `档案为空时 observe 发 null`() =
        runBlocking {
            assertNull(profileDao.observe().first())
        }
}
