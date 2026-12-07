package com.nordinary.hush.repository

import android.net.Uri
import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import androidx.room.withTransaction
import com.google.gson.Gson
import com.nordinary.hush.AppDispatchers
import com.nordinary.hush.data.PresetDao
import com.nordinary.hush.data.models.PresetDto
import com.nordinary.hush.engine.SoundLibrary
import com.nordinary.hush.models.Preset
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
class PresetRepositoryTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  private val presetDtos = listOf(
    PresetDto(
      id = "test-preset-1",
      name = "test-name-1",
      soundStatesJson = """{"crickets":1.0,"water_stream":0.32}""",
      sortOrder = 0,
    ),
    PresetDto(
      id = "test-preset-2",
      name = "test-name-2",
      soundStatesJson = """{"rain":0.8,"thunder":0.8}""",
      sortOrder = 1,
    ),
    PresetDto(
      id = "test-preset-3",
      name = "test-name-3",
      soundStatesJson = """{"seashore":0.48,"wind_through_palm_trees":0.52}""",
      sortOrder = 2,
    ),
  )

  private val presets = listOf(
    Preset(
      id = "test-preset-1",
      name = "test-name-1",
      soundStates = sortedMapOf(
        "crickets" to 1F,
        "water_stream" to 0.32F,
      ),
    ),
    Preset(
      id = "test-preset-2",
      name = "test-name-2",
      soundStates = sortedMapOf(
        "rain" to 0.8F,
        "thunder" to 0.8F,
      ),
    ),
    Preset(
      id = "test-preset-3",
      name = "test-name-3",
      soundStates = sortedMapOf(
        "seashore" to 0.48F,
        "wind_through_palm_trees" to 0.52F,
      ),
    ),
  )

  @set:Inject
  internal lateinit var gson: Gson

  private lateinit var presetDaoMock: PresetDao

  @Before
  fun setUp() {
    mockkStatic("androidx.room.RoomDatabaseKt")

    hiltRule.inject()
    presetDaoMock = mockk(relaxed = true)
  }

  @After
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun save() = runTest {
    val preset = presets.random()
    val repository = presetRepository(this)

    try {
      repository.save(preset.copy(id = ""))
      throw Exception("should not reach here")
    } catch (e: Throwable) {
      assertTrue(e is IllegalArgumentException)
    }

    coEvery { presetDaoMock.getById(preset.id) } returns null andThen presetDtos[2]
    coEvery { presetDaoMock.maxSortOrder() } returns 4
    repository.save(preset)
    repository.save(preset)
    coVerifyOrder {
      presetDaoMock.save(PresetDto(preset.id, preset.name, gson.toJson(preset.soundStates), sortOrder = 5))
      presetDaoMock.save(PresetDto(preset.id, preset.name, gson.toJson(preset.soundStates), sortOrder = 2))
    }
  }

  @Test
  fun delete() = runTest {
    val preset = presets.random()
    val repository = presetRepository(this)
    repository.delete(preset.id)
    coVerify(exactly = 1) { presetDaoMock.deleteById(preset.id) }
  }

  @Test
  fun pagingDataFlow() = runTest {
    every { presetDaoMock.pagingSource(any()) } answers {
      val nameFilter = firstArg<String>().removePrefix("%").removeSuffix("%")
      object : PagingSource<Int, PresetDto>() {
        override fun getRefreshKey(state: PagingState<Int, PresetDto>): Int = 0
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, PresetDto> {
          return LoadResult.Page(
            data = presetDtos.filter { it.name.contains(nameFilter, ignoreCase = true) },
            nextKey = null,
            prevKey = null,
          )
        }
      }
    }

    val testDispatcher = StandardTestDispatcher(testScheduler)
    listOf("", "does not exists", "test-name-2").forEach { nameFilter ->
      val differ = AsyncPagingDataDiffer(
        diffCallback = object : DiffUtil.ItemCallback<Preset>() {
          override fun areItemsTheSame(oldItem: Preset, newItem: Preset): Boolean {
            return oldItem.id == newItem.id
          }

          override fun areContentsTheSame(oldItem: Preset, newItem: Preset): Boolean {
            return oldItem == newItem
          }
        },
        updateCallback = object : ListUpdateCallback {
          override fun onChanged(position: Int, count: Int, payload: Any?) {}
          override fun onMoved(fromPosition: Int, toPosition: Int) {}
          override fun onInserted(position: Int, count: Int) {}
          override fun onRemoved(position: Int, count: Int) {}
        },
        mainDispatcher = testDispatcher,
        workerDispatcher = testDispatcher,
      )

      val repository = presetRepository(this)
      val job = launch {
        repository.pagingDataFlow(nameFilter)
          .cachedIn(this)
          .collect { differ.submitData(it) }
      }

      try {
        advanceUntilIdle()
        assertEquals(
          presets.filter { it.name.contains(nameFilter, ignoreCase = true) },
          differ.snapshot().items,
        )
      } finally {
        job.cancelAndJoin()
      }
    }
  }

  @Test
  fun get() = runTest {
    coEvery { presetDaoMock.getById(any()) } answers { presetDtos.find { it.id == firstArg() } }

    val repository = presetRepository(this)
    assertNull(repository.get("does not exists"))

    val expected = presets.random()
    val actual = repository.get(expected.id)
    assertEquals(expected, actual)
  }

  @Test
  fun getBySoundStatesFlow() = runTest {
    every {
      presetDaoMock.getBySoundStatesJsonFlow(any())
    } answers {
      flowOf(presetDtos.find { it.soundStatesJson == firstArg() })
    }

    val repository = presetRepository(this)
    assertNull(repository.getBySoundStatesFlow(sortedMapOf("does not exist" to 0.8F)).firstOrNull())

    val expected = presets.random()
    val actual = repository.getBySoundStatesFlow(expected.soundStates).firstOrNull()
    assertEquals(expected, actual)
  }

  @Test
  fun getRandom() = runTest {
    val playable = PresetDto(
      id = "test-preset-4",
      name = "test-name-4",
      soundStatesJson = """{"crickets":1.0,"noise.pink":0.5}""",
    )
    coEvery { presetDaoMock.list() } returns emptyList() andThen presetDtos andThen presetDtos + playable

    val repository = presetRepository(this)
    assertNull(repository.getRandom())
    assertNull(repository.getRandom())
    assertEquals(
      Preset(id = "test-preset-4", name = "test-name-4", soundStates = sortedMapOf("noise.pink" to 0.5F)),
      repository.getRandom(),
    )
  }

  @Test
  fun getNextPreset() = runTest {
    coEvery { presetDaoMock.getById(any()) } answers { presetDtos.find { it.id == firstArg() } }
    coEvery { presetDaoMock.getNext(any()) } answers { presetDtos.find { it.sortOrder > firstArg<Int>() } }
    coEvery { presetDaoMock.getFirst() } returns presetDtos.first()

    val repository = presetRepository(this)
    assertEquals(presets[2], repository.getNextPreset(presets[1]))
    assertEquals(presets[0], repository.getNextPreset(presets[2]))
    assertNull(repository.getNextPreset(presets[0].copy(id = "unsaved")))
  }

  @Test
  fun getPreviousPreset() = runTest {
    coEvery { presetDaoMock.getById(any()) } answers { presetDtos.find { it.id == firstArg() } }
    coEvery { presetDaoMock.getPrevious(any()) } answers { presetDtos.findLast { it.sortOrder < firstArg<Int>() } }
    coEvery { presetDaoMock.getLast() } returns presetDtos.last()

    val repository = presetRepository(this)
    assertEquals(presets[0], repository.getPreviousPreset(presets[1]))
    assertEquals(presets[2], repository.getPreviousPreset(presets[0]))
    assertNull(repository.getPreviousPreset(presets[0].copy(id = "unsaved")))
  }

  @Test
  fun move() = runTest {
    val repository = presetRepository(this)
    repository.move(listOf("b", "a"))
    coVerifyOrder {
      presetDaoMock.setSortOrder("b", 0)
      presetDaoMock.setSortOrder("a", 1)
    }
  }

  @Test
  fun existsByName() = runTest {
    coEvery { presetDaoMock.countByName("test-preset-1") } returns 0
    coEvery { presetDaoMock.countByName("test-preset-2") } returns 1

    val repository = presetRepository(this)
    assertEquals(false, repository.existsByName("test-preset-1"))
    assertEquals(true, repository.existsByName("test-preset-2"))
  }

  @Test
  fun exportTo_importFrom() = runTest {
    coEvery { presetDaoMock.list() } returns presetDtos
    coEvery { presetDaoMock.getById(any()) } returns null
    coEvery { presetDaoMock.maxSortOrder() } returns null andThen 0 andThen 1
    val repository = presetRepository(this)
    val outputStream = ByteArrayOutputStream()
    repository.exportTo(outputStream)
    repository.importFrom(ByteArrayInputStream(outputStream.toByteArray()))
    presetDtos.forEach { coVerify(exactly = 1) { presetDaoMock.save(it) } }
  }

  @Test
  fun readFromUrl() = runTest {
    val index = presetDtos.indices.random()
    val dto = presetDtos[index]
    val urlV1 = "hush://preset?v=1&" +
      "n=${Uri.encode(dto.name)}&" +
      "s=${Uri.encode(dto.soundStatesJson)}"

    val repository = presetRepository(this)
    val preset1 = repository.readFromUrl(urlV1)
    assertEquals(presets[index].name, preset1?.name)
    assertEquals(presets[index].soundStates, preset1?.soundStates)

    assertNull(repository.readFromUrl("hush://preset?v=1&n=test"))
    assertNull(repository.readFromUrl("hush://preset?v=1&n=test&s=invalid-json"))
    assertNull(repository.readFromUrl("hush://preset?v=invalid&n=test&s=${Uri.encode("{}")}"))
    assertNull(repository.readFromUrl("hush://preset?n=test&ps=invalid-json"))
    assertNull(repository.readFromUrl("hush://preset?n=test"))
  }

  @Test
  fun writeAsUrl() = runTest {
    val index = presetDtos.indices.random()
    val dto = presetDtos[index]
    val urlV1 = "hush://preset?v=1&" +
      "n=${Uri.encode(dto.name)}&" +
      "s=${Uri.encode(dto.soundStatesJson)}"

    val repository = presetRepository(this)
    assertEquals(urlV1, repository.writeAsUrl(presets[index]))
  }

  private fun presetRepository(scope: TestScope): PresetRepository {
    val dispatcher = StandardTestDispatcher(scope.testScheduler)
    return PresetRepository(
      appDb = mockk {
        every { presets() } returns presetDaoMock
        val transactionLambda = slot<suspend () -> Unit>()
        coEvery { withTransaction(capture(transactionLambda)) } coAnswers { transactionLambda.captured.invoke() }
      },
      gson = gson,
      appDispatchers = AppDispatchers(io = dispatcher),
      soundLibrary = SoundLibrary(flowOf(emptyList()), flowOf(emptyList()), scope.backgroundScope),
    )
  }
}
