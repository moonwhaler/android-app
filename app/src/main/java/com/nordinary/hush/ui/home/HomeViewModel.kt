package com.nordinary.hush.ui.home

import androidx.lifecycle.ViewModel
import com.nordinary.hush.repository.SettingsRepository
import com.nordinary.hush.repository.SettingsRepository.HomeTab
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {

  fun onTabShown(tab: HomeTab) = settings.setLastTab(tab)
}
