package com.nordinary.hush.packs

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.nordinary.hush.AppDispatchers
import com.nordinary.hush.data.AppDatabase
import com.nordinary.hush.engine.source.recorded.PcmClip
import com.nordinary.hush.models.Preset
import com.nordinary.hush.models.toRoomDto
import com.nordinary.hush.net.HttpClient
import com.nordinary.hush.repository.PresetShortcuts
import com.nordinary.hush.repository.PresetSoundRemover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class PackInstallerTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val gson = Gson()
  private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
  private val remover = PresetSoundRemover(db, gson, PresetShortcuts(context, AppDispatchers(io = Dispatchers.IO)))
  private val repository = PackRepository(context, gson)
  private val server = MockWebServer()
  private val stopped = mutableListOf<String>()
  private val packsDir = File(context.filesDir, "packs")

  @Before
  fun setUp() {
    server.start()
  }

  @After
  fun tearDown() {
    server.close()
    db.close()
    packsDir.deleteRecursively()
  }

  @Test
  fun install_addsThePackSounds() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())))
    installer.settle()

    assertEquals(emptyMap<String, PackInstaller.State>(), installer.states.value)
    val ids = repository.entries().first().map { it.info.id }
    assertEquals(listOf("pack.test.tone", "pack.test.drops"), ids)
    assertEquals(emptyList<String>(), stagingLeftovers())
  }

  @Test
  fun install_failsOnChecksumMismatch() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())).copy(sha256 = "00"))
    installer.settle()

    assertTrue(installer.states.value["test"] is PackInstaller.State.Failed)
    assertTrue(repository.installed.first().isEmpty())
    assertEquals(emptyList<String>(), stagingLeftovers())
  }

  @Test
  fun install_failsOnUnexpectedEntries() = runTest {
    val installer = installer()
    val url = serve(PackFixtures.manifest(), extra = mapOf("../evil.opus" to ByteArray(4)))
    installer.install(download(url))
    installer.settle()

    assertTrue(installer.states.value["test"] is PackInstaller.State.Failed)
    assertTrue(repository.installed.first().isEmpty())
  }

  @Test
  fun update_asksBeforeRemovingSoundsFromPresets() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())))
    installer.settle()
    val preset = Preset("p", "Evening", sortedMapOf("pack.test.drops" to 1F, "noise.pink" to 0.5F))
    db.presets().save(preset.toRoomDto(gson, sortOrder = 0))

    installer.install(download(serve(PackFixtures.manifest(version = 2, keys = listOf("tone")), listOf("tone"))))
    installer.settle()
    val state = installer.states.value["test"] as PackInstaller.State.AwaitingConfirmation
    assertEquals(listOf("Evening"), state.affectedPresets)
    assertEquals(1, repository.get("test")?.pack?.version)

    installer.confirm("test")
    installer.settle()
    assertEquals(2, repository.get("test")?.pack?.version)
    assertEquals(listOf("pack.test.drops"), stopped)
    assertEquals(gson.toJson(sortedMapOf("noise.pink" to 0.5F)), db.presets().getById("p")?.soundStatesJson)
  }

  @Test
  fun install_asksBeforeReplacingAPackFromAnotherSource() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())))
    installer.settle()

    val fromRepo = download(serve(PackFixtures.manifest(version = 2)))
      .copy(key = "https://github.com/a/b", packId = null, source = PackSource("https://github.com/a/b", 1))
    installer.install(fromRepo)
    installer.settle()
    val state = installer.states.value[fromRepo.key] as PackInstaller.State.AwaitingConfirmation
    assertTrue(state.replacesOtherSource)

    installer.cancel(fromRepo.key)
    installer.settle()
    assertNull(installer.states.value[fromRepo.key])
    assertEquals(1, repository.get("test")?.pack?.version)
  }

  @Test
  fun remove_deletesThePackAndCleansPresets() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())))
    installer.settle()
    db.presets().save(Preset("p", "Only pack", sortedMapOf("pack.test.tone" to 1F)).toRoomDto(gson, sortOrder = 0))

    installer.remove(requireNotNull(repository.get("test")))
    assertEquals(listOf("pack.test.drops", "pack.test.tone"), stopped.sorted())
    assertNull(db.presets().getById("p"))
    assertTrue(repository.installed.first().isEmpty())
    assertTrue(!File(packsDir, "test").exists())
  }

  @Test
  fun repository_restoresAPackLeftAsideByAnInterruptedUpdate() = runTest {
    val installer = installer()
    installer.install(download(serve(PackFixtures.manifest())))
    installer.settle()
    File(packsDir, "test").renameTo(File(packsDir, ".old-test"))

    val fresh = PackRepository(context, gson)
    assertEquals("test", fresh.installed.first().single().pack.id)
  }

  private suspend fun PackInstaller.settle() {
    states.first { states ->
      states.values.none {
        it is PackInstaller.State.Downloading ||
          it == PackInstaller.State.Verifying
      }
    }
  }

  private fun TestScope.installer() = PackInstaller(
    downloadDir = File(context.cacheDir, "downloads"),
    httpClient = HttpClient("Hush/test", allowLoopbackHttp = true),
    gson = gson,
    packRepository = repository,
    presetSoundRemover = remover,
    clipLoader = { PcmClip(ShortArray(it.frames * 2)) },
    stopSound = { stopped += it },
    scope = backgroundScope,
  )

  private fun serve(
    manifest: String,
    keys: List<String> = listOf("tone", "drops"),
    extra: Map<String, ByteArray> = emptyMap(),
  ): Pair<String, String> {
    val file = PackFixtures.zip(File.createTempFile("pack", ".zip"), manifest, PackFixtures.clipFiles(keys), extra)
    val bytes = file.readBytes()
    server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    return server.url("/pack.zip").toString() to sha
  }

  private fun download(served: Pair<String, String>) = PackDownload(
    key = "test",
    packId = "test",
    url = served.first,
    sha256 = served.second,
    size = -1,
    source = PackSource.INDEX,
  )

  private fun stagingLeftovers(): List<String> {
    return packsDir.list().orEmpty().filter { it.startsWith(".") }
  }
}
