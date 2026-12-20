package com.movn.mcode.v1.more.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.R as AppR

/**
 * Real [SettingsViewModel] backed by the app's repositories and runtime registry, used by the v1
 * voice, GitHub and model-visibility settings screens. Kept separate from the root screen's
 * instance because these are independent navigation destinations; all state lives in the shared
 * application repositories, so changes are visible everywhere immediately.
 */
@Composable
internal fun rememberV1SettingsViewModel(
    app: AndCodeApplication,
    key: String,
): SettingsViewModel {
    val viewModel: SettingsViewModel =
        viewModel(
            key = key,
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        SettingsViewModel(
                            catalog = app.catalogRepository,
                            preferences = app.preferences,
                            credentials = app.providerCredentials,
                            customProviders = app.customProviders,
                            settings = app.settings,
                            registry = app.runtimeRegistry,
                            voskModels = app.voskModels,
                            providerDisconnectRejectedMessage = app.getString(AppR.string.provider_disconnect_rejected),
                            customProviderInvalidMessage = app.getString(AppR.string.provider_custom_invalid),
                            customProviderFetchNeedsBaseUrlMessage = app.getString(AppR.string.provider_custom_fetch_needs_base_url),
                            customProviderFetchEmptyMessage = app.getString(AppR.string.provider_custom_fetch_empty),
                            customProviderFetchFailedMessage = app.getString(AppR.string.provider_custom_fetch_failed),
                            providerApiKeyTimeoutMessage = app.getString(AppR.string.provider_api_key_save_timeout),
                            providerApiKeyRuntimeUnavailableMessage = app.getString(AppR.string.provider_api_key_runtime_unavailable),
                        ) as T
                },
        )
    viewModel.onProviderAuthCompleted = { app.catalogRepository.refreshProvidersOnly() }
    return viewModel
}
