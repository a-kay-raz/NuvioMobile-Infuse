package com.nuvio.app.features.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.nuvio.app.core.logging.InAppLogger

internal actual object AppIconPlatform {
    actual val requiresCloseConfirmation: Boolean = true

    private const val launcherPackage = "com.nuvio.app.launcher"
    private val launcherComponents = AppIconOption.entries.map { option ->
        option.platformName to "$launcherPackage.${option.platformName ?: "AppIconDefault"}"
    }

    private var context: Context? = null

    actual fun loadSelectedIconKey(): String? =
        context?.getSharedPreferences("app_icon_settings", Context.MODE_PRIVATE)
            ?.getString("selected_app_icon", null)

    actual fun saveSelectedIconKey(key: String) {
        context?.getSharedPreferences("app_icon_settings", Context.MODE_PRIVATE)
            ?.edit()
            ?.putString("selected_app_icon", key)
            ?.apply()
    }

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        this.context = appContext
        restoreDefaultIfNeeded(appContext)
    }

    actual fun currentIconName(): String? {
        val appContext = context ?: return null
        return currentIconName(appContext)
    }

    fun currentLauncherIconResource(context: Context): Int {
        val option = AppIconOption.fromPlatformName(currentIconName(context))
        val resourceName = when (option) {
            AppIconOption.ORIGINAL -> "ic_launcher"
            AppIconOption.ENHANCED -> "ic_launcher_alt_enhanced"
            AppIconOption.MONOCHROME -> "ic_launcher_alt_monochrome"
            AppIconOption.NEON -> "ic_launcher_alt_neon"
            AppIconOption.GEAR -> "ic_launcher_alt_gear"
            AppIconOption.CHROME -> "ic_launcher_alt_chrome"
            AppIconOption.AURORA -> "ic_launcher_alt_aurora"
            else -> "ic_launcher_${option.key}"
        }
        return context.resources
            .getIdentifier(resourceName, "mipmap", context.packageName)
            .takeIf { it != 0 }
            ?: com.nuvio.app.R.mipmap.ic_launcher
    }

    fun currentLauncherComponent(context: Context): ComponentName {
        val currentName = currentIconName(context)
        val className = launcherComponents.first { it.first == currentName }.second
        return component(context, className)
    }

    private fun currentIconName(context: Context): String? {
        val packageManager = context.packageManager
        val explicitlyEnabled = launcherComponents.firstOrNull { (_, className) ->
            packageManager.getComponentEnabledSetting(component(context, className)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        return explicitlyEnabled?.first
    }

    private fun restoreDefaultIfNeeded(context: Context) {
        val packageManager = context.packageManager
        val hasEnabledComponent = launcherComponents.any { (_, className) ->
            packageManager.getComponentEnabledSetting(component(context, className)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (hasEnabledComponent) return

        val defaultClass = launcherComponents.first { it.first == null }.second
        if (
            packageManager.getComponentEnabledSetting(component(context, defaultClass)) !=
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        ) {
            return
        }
        packageManager.setComponentEnabledSetting(
            component(context, defaultClass),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    actual suspend fun activateIcon(name: String?): Boolean {
        val appContext = context ?: run {
            InAppLogger.error("AppIcon", "activateIcon failed: AppIconPlatform not initialized")
            return false
        }
        val selectedClass = launcherComponents.firstOrNull { it.first == name }?.second ?: run {
            InAppLogger.error("AppIcon", "activateIcon failed: no launcher component for name=$name")
            return false
        }
        val packageManager = appContext.packageManager
        val states = launcherComponents.map { (_, className) ->
            className to if (className == selectedClass) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val batchResult = runCatching {
                packageManager.setComponentEnabledSettings(
                    states.map { (className, state) ->
                        PackageManager.ComponentEnabledSetting(
                            component(appContext, className),
                            state,
                            PackageManager.DONT_KILL_APP,
                        )
                    },
                )
            }
            if (batchResult.isSuccess) return true
            val batchError = batchResult.exceptionOrNull()
                ?.let(InAppLogger::throwableSummary) ?: "unknown error"
            InAppLogger.error("AppIcon", "activateIcon batch failed for $name: $batchError; retrying one by one")
        }

        return runCatching {
            states.forEach { (className, state) ->
                packageManager.setComponentEnabledSetting(
                    component(appContext, className),
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }.onFailure {
            InAppLogger.error("AppIcon", "activateIcon one-by-one failed for $name: ${InAppLogger.throwableSummary(it)}")
        }.isSuccess
    }

    private fun component(context: Context, className: String): ComponentName =
        ComponentName(context.packageName, className)
}
