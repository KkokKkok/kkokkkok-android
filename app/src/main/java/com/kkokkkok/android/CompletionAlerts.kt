package com.kkokkkok.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.kkokkkok.android.analysis.AnalysisState
import com.kkokkkok.android.protection.ProtectionEditViewModel
import com.kkokkkok.android.ui.photo.PhotoSelectionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Tells the user that an inspection, a batch, an edit or its re-inspection finished while the app was in the
 * background. An inspection takes minutes, so people switch apps while waiting. The work itself keeps running in
 * the view models; this only watches their states. Nothing is shown while the app is on screen.
 */
internal object CompletionAlerts {
    private const val CHANNEL = "completion"
    private const val INSPECTION = 1
    private const val EDIT = 2

    /** Set by [MainActivity] on start and stop. */
    @Volatile var appVisible = false

    /** Watches until [scope] ends; collects without a lifecycle so it keeps watching in the background. */
    fun watch(context: Context, scope: CoroutineScope, selection: PhotoSelectionViewModel, protection: ProtectionEditViewModel) {
        val app = context.applicationContext
        scope.launch {
            var wasRunning = false
            selection.analysisState.collect { state ->
                // A batch also reports its first photo here; the batch watcher below covers batches.
                val single = selection.selectedPhotos.value.size <= 1
                if (single && wasRunning && state is AnalysisState.Completed) {
                    notify(app, INSPECTION, "위치 노출 검사가 끝났어요", "결과를 확인해 보세요.")
                } else if (single && wasRunning && state is AnalysisState.Failed) {
                    notify(app, INSPECTION, "위치 노출 검사를 마치지 못했어요", "앱에서 다시 시도해 주세요.")
                }
                wasRunning = state is AnalysisState.Running
            }
        }
        scope.launch {
            var wasRunning = false
            selection.batchAnalysisStates.collect { states ->
                val running = states.any { it is AnalysisState.Running }
                if (wasRunning && !running && states.size > 1) {
                    val done = states.count { it is AnalysisState.Completed }
                    notify(app, INSPECTION, "사진 ${states.size}장 검사가 끝났어요",
                        if (done == states.size) "결과를 확인해 보세요." else "${done}장 완료, ${states.size - done}장은 마치지 못했어요.")
                }
                wasRunning = running
            }
        }
        scope.launch {
            var wasCreating = false
            var wasVerifying = false
            protection.state.map { Triple(it.isCreating, it.preview?.verificationStatus, it.error) }.distinctUntilChanged()
                .collect { (creating, verification, failed) ->
                    when {
                        wasCreating && !creating && verification != null ->
                            notify(app, EDIT, "보호 편집이 끝났어요", "수정한 사진을 다시 검사하고 있어요.")
                        wasCreating && !creating && failed ->
                            notify(app, EDIT, "보호 편집을 마치지 못했어요", "앱에서 다시 시도해 주세요.")
                        wasVerifying && verification == "completed" ->
                            notify(app, EDIT, "재검사가 끝났어요", "수정 전후 단서 수를 확인해 보세요.")
                        wasVerifying && verification == "failed" ->
                            notify(app, EDIT, "재검사를 마치지 못했어요", "수정한 사진은 저장할 수 있어요.")
                    }
                    wasCreating = creating
                    wasVerifying = verification in WAITING
                }
        }
    }

    private val WAITING = setOf("queued", "processing", "submitting")

    private fun notify(context: Context, id: Int, title: String, text: String) {
        if (appVisible) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "검사·편집 완료", NotificationManager.IMPORTANCE_DEFAULT))
        // The launcher intent brings the running task back as it was instead of starting over.
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.figma_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        manager.notify(id, notification)
    }
}
