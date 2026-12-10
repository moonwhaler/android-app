package com.nordinary.hush.ui.settings

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import com.nordinary.hush.R
import com.nordinary.hush.activity.MainActivity
import com.nordinary.hush.backup.BackupWriter
import com.nordinary.hush.testing.FakePlayback
import com.nordinary.hush.testing.clearSettings
import com.nordinary.hush.testing.string
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import javax.inject.Inject

@HiltAndroidTest
class BackupPageTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createEmptyComposeRule()

  @BindValue
  @JvmField
  val controller = FakePlayback().controller

  @Inject
  lateinit var writer: BackupWriter

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Before
  fun setUp() {
    clearSettings()
    hiltRule.inject()
    Intents.init()
  }

  @After
  fun tearDown() {
    Intents.release()
  }

  @Test
  fun restore_mergesByDefaultAndAsksBeforeReplacing() {
    val file = File(context.cacheDir, "backup-test.zip")
    runBlocking { file.outputStream().use { writer.write(it, includeOriginals = true) } }
    Intents.intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
      .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))

    launchBackupPage().use {
      composeRule.onNodeWithText(string(R.string.restore_backup)).performClick()
      composeRule.waitUntil(5000) {
        composeRule.onAllNodes(hasText(string(R.string.restore_title))).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNode(isToggleable() and hasText(string(R.string.restore_settings))).assertIsOff()
      composeRule.onNodeWithText(string(R.string.restore_replace)).performClick()
      composeRule.onNodeWithText(string(R.string.restore_replace_confirm)).assertExists()
      composeRule.onNode(isToggleable() and hasText(string(R.string.restore_settings))).assertIsOn()
    }
  }

  @Test
  fun createBackup_showsWhatItHolds() {
    launchBackupPage().use {
      composeRule.onNodeWithText(string(R.string.create_backup)).performClick()
      val contents = string(R.string.backup_settings).replaceFirstChar { it.titlecase() }
      composeRule.waitUntil(5000) { composeRule.onAllNodes(hasText(contents)).fetchSemanticsNodes().isNotEmpty() }
      composeRule.onNodeWithText(string(R.string.save)).assertExists()
    }
  }

  @Test
  fun backFromOpenedPage_leadsToSettings() {
    launchBackupPage().use {
      Espresso.pressBack()
      composeRule.onNodeWithText(string(R.string.backup_and_restore)).assertExists()
      composeRule.onNodeWithText(string(R.string.create_backup)).assertDoesNotExist()
    }
  }

  private fun launchBackupPage(): ActivityScenario<MainActivity> {
    return ActivityScenario.launch<MainActivity>(MainActivity.backupIntent(context)).also {
      composeRule.onNodeWithText(string(R.string.create_backup)).performScrollTo()
    }
  }
}
