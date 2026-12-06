package com.nordinary.hush.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.nordinary.hush.R
import com.nordinary.hush.shadows.ShadowMediaSession
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowMediaSession::class])
class SoundPlaybackMediaSessionTest {

  private lateinit var session: SoundPlaybackMediaSession
  private lateinit var mediaSessionShadow: ShadowMediaSession

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    session = SoundPlaybackMediaSession(
      context = context,
      sessionActivityPi = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE),
    )
    mediaSessionShadow = Shadow.extract(session.session)
  }

  @After
  fun tearDown() {
    session.release()
  }

  @Test
  fun setState() {
    listOf(
      Triple(SoundPlayerManager.State.PLAYING, Player.STATE_READY, true),
      Triple(SoundPlayerManager.State.PAUSING, Player.STATE_READY, true),
      Triple(SoundPlayerManager.State.PAUSED, Player.STATE_READY, false),
      Triple(SoundPlayerManager.State.STOPPING, Player.STATE_READY, true),
      Triple(SoundPlayerManager.State.STOPPED, Player.STATE_ENDED, false),
    ).forEach { (managerState, expectedPlayerPlaybackState, expectedPlayerPlayWhenReady) ->
      session.setState(managerState)
      assertEquals(expectedPlayerPlaybackState, mediaSessionShadow.playerPlaybackState)
      assertEquals(expectedPlayerPlayWhenReady, mediaSessionShadow.playerPlayWhenReady)
    }
  }

  @Test
  fun setVolume() {
    listOf(0.2F, 0.4F, 0.6F, 0.8F, 1F).forEach { volume ->
      session.setVolume(volume)
      assertEquals(volume, mediaSessionShadow.playerVolume)
    }
  }

  @Test
  fun setAudioAttributes() {
    listOf(
      AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_NONE)
        .build(),
      AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION)
        .setUsage(C.USAGE_ALARM)
        .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_SYSTEM)
        .build(),
    ).forEach { attributes ->
      session.setAudioAttributes(attributes)
      assertEquals(attributes, mediaSessionShadow.playerAudioAttribute)
    }
  }

  @Test
  fun setPresetName() {
    mapOf(
      "test-preset-name-1" to "test-preset-name-1",
      "test-preset-name-2" to "test-preset-name-2",
      null to ApplicationProvider.getApplicationContext<Context>()
        .getString(R.string.unsaved_preset),
    ).forEach { (presetName, expectedMetadataTitle) ->
      session.setPresetName(presetName)
      assertEquals(expectedMetadataTitle, mediaSessionShadow.playerCurrentMediaMetadata?.title)
    }
  }

  @Test
  fun setCallback() {
    val callbackMock = mockk<SoundPlaybackMediaSession.Callback>(relaxed = true)
    session.setCallback(callbackMock)

    mediaSessionShadow.sendSetPlayWhenReadyCommand(true)
    verify(exactly = 1) { callbackMock.onPlay() }

    mediaSessionShadow.sendSetPlayWhenReadyCommand(false)
    verify(exactly = 1) { callbackMock.onPause() }

    mediaSessionShadow.sendStopCommand()
    verify(exactly = 1) { callbackMock.onStop() }

    mediaSessionShadow.sendSeekToPreviousMediaItem()
    verify(exactly = 0) { callbackMock.onSkipToPrevious() }

    mediaSessionShadow.sendSeekToNextMediaItem()
    verify(exactly = 0) { callbackMock.onSkipToNext() }

    session.setPresetName("saved-preset")
    mediaSessionShadow.sendSeekToPreviousMediaItem()
    verify(exactly = 1) { callbackMock.onSkipToPrevious() }

    mediaSessionShadow.sendSeekToNextMediaItem()
    verify(exactly = 1) { callbackMock.onSkipToNext() }

    mediaSessionShadow.sendSetVolumeCommand(0.5F)
    verify(exactly = 1) { callbackMock.onSetVolume(0.5F) }
  }

  @Test
  fun release() {
    assertFalse(mediaSessionShadow.isReleased)
    session.release()
    assertTrue(mediaSessionShadow.isReleased)
  }
}
