package com.sauravultra.ultramx.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.sauravultra.ultramx.BuildConfig
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.OtaReleaseInfo
import com.sauravultra.ultramx.databinding.BottomSheetOtaBinding
import com.sauravultra.ultramx.ota.OtaCheckResult
import com.sauravultra.ultramx.ota.OtaUpdateManager
import com.sauravultra.ultramx.theme.ThemeEngine
import kotlinx.coroutines.launch
import java.io.File

class OtaBottomSheet(
    private val hostActivity: androidx.appcompat.app.AppCompatActivity,
    private val preloadedRelease: OtaReleaseInfo? = null
) : BottomSheetDialog(hostActivity) {

    private lateinit var binding: BottomSheetOtaBinding
    private var availableRelease: OtaReleaseInfo? = preloadedRelease
    private var downloadedApk: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = BottomSheetOtaBinding.inflate(LayoutInflater.from(context))
        setContentView(binding.root)

        val palette = ThemeEngine.resolvePalette(context, UltraMxApp.instance.prefs)
        ThemeEngine.applyCardSurface(binding.otaSheetRoot, palette, cornerDp = 24f, elevated = true, clickableRipple = false)
        binding.tvOtaTitle.setTextColor(palette.textPrimary)
        binding.tvOtaMeta.setTextColor(palette.textSecondary)
        binding.tvOtaChangelog.setTextColor(palette.textPrimary)
        binding.tvOtaProgressLabel.setTextColor(palette.textSecondary)
        binding.ivOtaIcon.setColorFilter(palette.primary)
        binding.btnOtaAction.setBackgroundColor(palette.primary)
        binding.btnOtaAction.setTextColor(android.graphics.Color.WHITE)

        binding.btnOtaClose.setOnClickListener { dismiss() }
        binding.btnOtaAction.setOnClickListener {
            val apk = downloadedApk
            val rel = availableRelease
            if (apk != null && apk.exists()) {
                triggerInstall(apk)
            } else if (rel != null) {
                startDownload(rel)
            }
        }

        if (preloadedRelease != null) {
            showUpdateAvailable(preloadedRelease)
        } else {
            runCheck()
        }
    }

    private fun runCheck() {
        binding.progressOta.visibility = View.VISIBLE
        binding.progressOta.isIndeterminate = true
        binding.btnOtaAction.isEnabled = false
        hostActivity.lifecycleScope.launch {
            when (val res = OtaUpdateManager.checkForUpdates()) {
                is OtaCheckResult.UpdateAvailable -> showUpdateAvailable(res.release)
                is OtaCheckResult.UpToDate -> {
                    binding.progressOta.visibility = View.GONE
                    binding.tvOtaTitle.text = "You're up to date (v${res.currentVersionName})"
                    binding.tvOtaMeta.text = "GitHub Releases • Latest build installed"
                    binding.tvOtaChangelog.text = res.remote?.changelog?.ifBlank {
                        "No newer release available."
                    } ?: "No newer release available."
                    binding.btnOtaAction.visibility = View.GONE
                }
                is OtaCheckResult.Error -> {
                    binding.progressOta.visibility = View.GONE
                    binding.tvOtaTitle.text = "Update Check Failed"
                    binding.tvOtaMeta.text = "Installed: v${BuildConfig.VERSION_NAME}"
                    binding.tvOtaChangelog.text = res.message
                    binding.btnOtaAction.text = "Retry"
                    binding.btnOtaAction.isEnabled = true
                    binding.btnOtaAction.setOnClickListener { runCheck() }
                }
            }
        }
    }

    private fun showUpdateAvailable(release: OtaReleaseInfo) {
        availableRelease = release
        binding.progressOta.visibility = View.GONE
        binding.tvOtaTitle.text = "Update Ready: v${release.versionName}"
        binding.tvOtaMeta.text = "${release.apkName} • ${release.publishedAt.take(10)}"
        binding.tvOtaChangelog.text = release.changelog.ifBlank { "Bug fixes and improvements." }
        binding.btnOtaAction.visibility = View.VISIBLE
        binding.btnOtaAction.text = "Download APK"
        binding.btnOtaAction.isEnabled = true
    }

    private fun startDownload(release: OtaReleaseInfo) {
        binding.btnOtaAction.isEnabled = false
        binding.btnOtaAction.text = "Downloading…"
        binding.progressOta.visibility = View.VISIBLE
        binding.progressOta.isIndeterminate = false
        binding.progressOta.progress = 0
        binding.tvOtaProgressLabel.visibility = View.VISIBLE

        hostActivity.lifecycleScope.launch {
            val result = OtaUpdateManager.downloadApk(context, release) { downloaded, total ->
                val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                binding.progressOta.progress = pct
                val dlText = MediaScanner.formatSize(downloaded)
                val totalText = if (total > 0) MediaScanner.formatSize(total) else "?"
                binding.tvOtaProgressLabel.text = "$dlText / $totalText ($pct%)"
            }
            result.onSuccess { file ->
                downloadedApk = file
                binding.progressOta.progress = 100
                binding.tvOtaProgressLabel.text = "Downloaded ${file.name}"
                binding.btnOtaAction.text = "Install APK"
                binding.btnOtaAction.isEnabled = true
                triggerInstall(file)
            }.onFailure { err ->
                binding.progressOta.visibility = View.GONE
                binding.btnOtaAction.text = "Retry Download"
                binding.btnOtaAction.isEnabled = true
                Toast.makeText(context, err.localizedMessage ?: "Download failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun triggerInstall(apkFile: File) {
        if (!OtaUpdateManager.canRequestPackageInstalls(context)) {
            Toast.makeText(context, "Allow installing unknown apps for UltraMx Player, then tap Install again.", Toast.LENGTH_LONG).show()
            context.startActivity(OtaUpdateManager.buildInstallPermissionIntent(context))
            return
        }
        OtaUpdateManager.installApk(context, apkFile)
    }
}
