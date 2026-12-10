package com.nordinary.hush.ui.editor

import android.content.Context
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.HiltTestActivity
import com.nordinary.hush.R
import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.testing.string
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.nav.EditorRoute
import com.nordinary.hush.useraudio.userSoundSource
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@HiltAndroidTest
class EditorScreenTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createAndroidComposeRule<HiltTestActivity>()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val input = File(context.cacheDir, "editor-test.wav")

  @After
  fun tearDown() {
    input.delete()
    userSoundSource(context, SESSION_ID).delete()
  }

  @Test
  fun startHandleMovesTheLoop() {
    openEditor()
    composeRule.onNodeWithText("0:00.0 to 0:10.0", substring = true).assertExists()
    composeRule
      .onNode(hasContentDescription(string(R.string.user_sound_loop_start)) and hasSetProgress)
      .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(3F)) }
    composeRule.onNodeWithText("0:03.0 to 0:10.0", substring = true).assertExists()
  }

  @Test
  fun slidersAreLabelled() {
    openEditor()
    val sliders = composeRule.onAllNodes(hasSetProgress).fetchSemanticsNodes()
    assertEquals(3, sliders.size)
    sliders.forEach { assertTrue(it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().isNotEmpty()) }
  }

  @Test
  fun anEditedSoundOpensAtItsLoop() {
    openEditor { uri ->
      EditorRoute(
        SESSION_ID,
        UserSoundDto.Kind.RECORDING,
        uri,
        soundId = "user.sine",
        soundName = "Sine",
        loopStartSeconds = 2.0,
        loopSeconds = 5.0,
        crossfadeSeconds = 1.0,
      )
    }

    composeRule.onNodeWithText("0:02.0 to 0:07.0", substring = true).assertExists()
  }

  @Test
  fun draggingTheEndShortensTheLoop() {
    openEditor()
    composeRule.onNodeWithContentDescription(string(R.string.user_sound_loop_end))
      .performTouchInput { swipeLeft(startX = centerX, endX = centerX - 200F) }
    composeRule.onNodeWithText("0:00.0 to 0:10.0", substring = true).assertDoesNotExist()
    composeRule.onNodeWithText("0:00.0 to 0:0", substring = true).assertExists()
  }

  @Test
  fun aNewSoundStartsAfterItsLeadingSilence() {
    openEditor(seconds = 90, silentSeconds = 3)
    composeRule.onNodeWithText("0:03.0 to 1:28.0", substring = true).assertExists()
  }

  @Test
  fun pinchingZoomsIntoTheWaveform() {
    openEditor(seconds = 90)
    val end = composeRule.onNodeWithContentDescription(string(R.string.user_sound_loop_end))
    val before = end.getBoundsInRoot().left
    composeRule.onNodeWithContentDescription(string(R.string.user_sound_waveform)).performTouchInput {
      pinch(center - Offset(40F, 0F), center + Offset(40F, 0F), center - Offset(300F, 0F), center + Offset(300F, 0F))
    }

    composeRule.waitForIdle()
    assertNotEquals(before, end.getBoundsInRoot().left)
  }

  @Test
  fun smoothingAnEvenSoundKeepsItsLoop() {
    openEditor()
    composeRule.onNodeWithText(string(R.string.user_sound_smooth_loop)).performScrollTo().performClick()
    composeRule.onNodeWithText(string(R.string.user_sound_smooth_loop_none)).assertExists()
    composeRule.onNodeWithText("0:00.0 to 0:10.0", substring = true).assertExists()
  }

  private fun openEditor(
    seconds: Int = 12,
    silentSeconds: Int = 0,
    route: (sourceUri: String) -> EditorRoute = { EditorRoute(SESSION_ID, UserSoundDto.Kind.IMPORT, it, "Sine") },
  ) {
    writeSine(input, seconds, silentSeconds)
    val route = route(Uri.fromFile(input).toString())
    composeRule.setContent {
      MaterialTheme {
        CompositionLocalProvider(LocalSnackbarHostState provides remember { SnackbarHostState() }) {
          NavHost(rememberNavController(), startDestination = route) {
            composable<EditorRoute> { EditorScreen(onBack = {}, onSaved = {}) }
          }
        }
      }
    }

    composeRule.waitUntil(10_000) {
      composeRule.onAllNodesWithText(string(R.string.user_sound_loop)).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /**
   * Writes [seconds] of a mono 16-bit 220 Hz sine at 48 kHz as a WAV file, silent for its first [silentSeconds].
   */
  private fun writeSine(file: File, seconds: Int, silentSeconds: Int) {
    val frames = seconds * SAMPLE_RATE
    val silent = silentSeconds * SAMPLE_RATE
    val samples = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
    repeat(frames) {
      val level = if (it < silent) 0.0 else sin(2 * PI * 220 * it / SAMPLE_RATE) * 8000
      samples.putShort(level.toInt().toShort())
    }

    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
      .put("RIFF".toByteArray()).putInt(36 + frames * 2).put("WAVE".toByteArray())
      .put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
      .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
      .put("data".toByteArray()).putInt(frames * 2)

    file.outputStream().use {
      it.write(header.array())
      it.write(samples.array())
    }
  }

  private val hasSetProgress = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

  private companion object {
    const val SESSION_ID = "editor-test"
    const val SAMPLE_RATE = 48_000
  }
}
