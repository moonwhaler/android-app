package com.nordinary.hush.fragment

import android.content.Context
import com.nordinary.hush.R
import com.nordinary.hush.net.HttpStatusException

/**
 * Describes a failed request to an online source: an HTTP error status, or else a failed connection.
 */
fun onlineErrorText(context: Context, error: Throwable): String = when (error) {
  is HttpStatusException -> context.getString(R.string.online_error_http, error.status)
  else -> context.getString(R.string.online_error_offline)
}
