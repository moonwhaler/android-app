package com.nordinary.hush

import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * An activity for running tests so that Hilt can inject dependencies.
 */
@AndroidEntryPoint
class HiltTestActivity : ComponentActivity()
