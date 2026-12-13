package com.example.screenshot

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import com.example.screenshot.model.BlurRedactLayer
import com.example.screenshot.model.DetectedTextBlock
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotDraftStorage
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotProjectDraft
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.viewmodel.ScreenshotEditorViewModel
import com.example.service.IncomingIntentParser
import com.example.service.ParsedExternalIntent
import com.example.widget.PaperlyWidgetActionType
import com.example.widget.PaperlyWidgetActions
import com.example.widget.ParsedWidgetIntent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class ScreenshotRoutingAndViewModelTest {

    private val app: Application
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun incoming_intent_parser_routes_edit_in_paperly_and_app_shortcut() {
        val sampleUri = Uri.parse("content://media/external/images/media/42")

        // 1. Share sheet alias "Edit in Paperly"
        val shareEdit = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, sampleUri)
            setClassName(app.packageName, "com.example.EditInPaperlyAlias")
        }
        val parsedShare = IncomingIntentParser.parse(shareEdit) as ParsedExternalIntent.OpenUris
        assertTrue(parsedShare.isEditInPaperly)
        assertFalse(parsedShare.isScanWithPaperly)
        assertEquals(listOf(sampleUri), parsedShare.uris)

        // 2. ACTION_EDIT for image/*
        val actionEdit = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(sampleUri, "image/jpeg")
        }
        val parsedEdit = IncomingIntentParser.parse(actionEdit) as ParsedExternalIntent.OpenUris
        assertTrue(parsedEdit.isEditInPaperly)

        // 3. App shortcut "Edit screenshot"
        val shortcut = Intent(IncomingIntentParser.ACTION_SHORTCUT_EDIT_SCREENSHOT)
        val parsedShortcut = IncomingIntentParser.parse(shortcut)
        assertEquals(ParsedExternalIntent.OpenScreenshotEditorShortcut, parsedShortcut)
    }

    @Test
    fun widget_actions_parse_screenshot_editor_launch() {
        val widgetIntent = Intent(PaperlyWidgetActions.ACTION_WIDGET_LAUNCH).apply {
            putExtra(PaperlyWidgetActions.EXTRA_WIDGET_ACTION, PaperlyWidgetActionType.SCREENSHOT_EDITOR.name)
        }
        val parsed = PaperlyWidgetActions.parse(widgetIntent)
        assertEquals(ParsedWidgetIntent.ScreenshotEditor, parsed)
    }

    @Test
    fun play_policy_no_prohibited_read_media_images_or_video_permissions_declared() {
        val pkgInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val declared = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("READ_MEDIA_IMAGES must NOT be declared", "android.permission.READ_MEDIA_IMAGES" in declared)
        assertFalse("READ_MEDIA_VIDEO must NOT be declared", "android.permission.READ_MEDIA_VIDEO" in declared)
    }

    @Test
    fun draft_storage_round_trip_and_clear_work_offline() {
        runBlocking {
        ScreenshotDraftStorage.clearDraft(app)
        assertFalse(ScreenshotDraftStorage.hasSavedDraftSync(app))

        val backingFile = File(app.cacheDir, "draft_backing_shot.png").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val draft = ScreenshotProjectDraft(
            activePageIndex = 0,
            pages = listOf(
                ScreenshotPageState(
                    id = "p1",
                    sourceDisplayName = "ReceiptShot.png",
                    sourceFilePath = backingFile.absolutePath,
                    layers = listOf(
                        BlurRedactLayer(mode = ScreenshotRedactMode.PIXELATE, leftPx = 10f, topPx = 10f, rightPx = 50f, bottomPx = 30f)
                    )
                )
            )
        )
        ScreenshotDraftStorage.saveDraft(app, draft)
        assertTrue(ScreenshotDraftStorage.hasSavedDraftSync(app))

        val reloaded = ScreenshotDraftStorage.loadDraft(app)
        assertEquals("ReceiptShot.png", reloaded?.pages?.firstOrNull()?.sourceDisplayName)
        assertEquals(1, reloaded?.pages?.firstOrNull()?.layers?.size)

        ScreenshotDraftStorage.clearDraft(app)
        assertFalse(ScreenshotDraftStorage.hasSavedDraftSync(app))
        backingFile.delete()
        }
    }

    @Test
    fun viewmodel_replace_text_undo_redo_and_sensitive_autohide() {
        runBlocking {
        val tmp = File(app.cacheDir, "vm_test_shot.png")
        val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val vm = ScreenshotEditorViewModel(app)
        vm.loadFromUris(listOf(Uri.fromFile(tmp)), autoRunOcr = false)
        repeat(30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (vm.uiState.value.pages.isNotEmpty() && !vm.uiState.value.isBusy) return@repeat
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val blocks = listOf(
            DetectedTextBlock(
                id = "b_email",
                originalText = "Contact: secret@example.com",
                left = 20f,
                top = 40f,
                right = 260f,
                bottom = 80f
            )
        )
        // Seed detected blocks via OCR helper state & replace text
        assertTrue(vm.ocrEngine.detectSensitiveMatches(blocks).isNotEmpty())
        val firstState = vm.uiState.value
        assertEquals(1, firstState.pages.size)

        // Add new text and test Undo -> Redo
        vm.addNewText("Overlay badge", xPx = 30f, yPx = 120f)
        assertEquals(1, vm.uiState.value.activePage?.layers?.size)
        assertTrue(vm.uiState.value.canUndo)

        vm.undo()
        assertEquals(0, vm.uiState.value.activePage?.layers?.size)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals(1, vm.uiState.value.activePage?.layers?.size)

        // Confirm Auto-Hide adds BlurRedactLayer non-destructively in layer list
        val matches = vm.ocrEngine.detectSensitiveMatches(blocks)
        vm.confirmAutoHideSensitive(matches, ScreenshotRedactMode.SOLID_BLACK)
        assertTrue(vm.uiState.value.activePage?.layers?.any { it is BlurRedactLayer } == true)
        assertFalse(vm.uiState.value.activePage?.layers?.filterIsInstance<ReplacedTextLayer>()?.isNotEmpty() == true)

        vm.clearSessionAndDraft()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        tmp.delete()
        }
    }
}
