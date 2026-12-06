package com.nordinary.hush

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.nordinary.hush.ext.padForSystemBars
import dagger.hilt.android.AndroidEntryPoint

/**
 * An activity for running tests so that Hilt can inject dependencies.
 */
@AndroidEntryPoint
class HiltTestActivity : AppCompatActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    findViewById<View>(android.R.id.content).padForSystemBars()
  }
}
