package com.kkokkkok.android

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kkokkkok.android.history.*
import com.kkokkkok.android.ui.history.HistoryRecordsScreen
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryRecordDeleteTest {
    @get:Rule val compose = createComposeRule()

    private fun record(id: String, title: String) =
        HistoryRecord(id, HistoryKind.PHOTO, "오늘", title, "합성 설명", 0, 10, risk = HistoryRisk.LOW, inspectionId = id)

    @Test fun longPressAsksBeforeDeletingOnlyThatRecord() {
        var stored = listOf(record("a", "합성 기록 A"), record("b", "합성 기록 B"))
        val deleted = mutableListOf<String>()
        val model = HistoryViewModel(object : HistoryRepository {
            override suspend fun getRecords(kind: HistoryKind) = stored
            override suspend fun deleteRecord(record: HistoryRecord) {
                deleted += record.id
                stored = stored.filterNot { it.id == record.id }
            }
        })
        compose.setContent { HistoryRecordsScreen(model, {}, {}, {}, {}) }

        compose.onNodeWithContentDescription("합성 기록 A 기록").performTouchInput { longClick() }
        compose.onNodeWithText("기록을 삭제할까요?").assertIsDisplayed()
        compose.onNodeWithText("취소").performClick()
        compose.onNodeWithText("기록을 삭제할까요?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<String>(), deleted) }

        compose.onNodeWithContentDescription("합성 기록 A 기록").performTouchInput { longClick() }
        compose.onNodeWithTag("confirm-dialog-confirm").performClick()
        compose.onNodeWithContentDescription("합성 기록 A 기록").assertDoesNotExist()
        compose.onNodeWithContentDescription("합성 기록 B 기록").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("a"), deleted) }
    }

    @Test fun failedDeleteKeepsTheRecordAndShowsWhy() {
        val model = HistoryViewModel(object : HistoryRepository {
            override suspend fun getRecords(kind: HistoryKind) = listOf(record("a", "합성 기록 A"))
            override suspend fun deleteRecord(record: HistoryRecord) = throw IOException("분석·편집이 끝난 뒤 다시 삭제해 주세요.")
        })
        compose.setContent { HistoryRecordsScreen(model, {}, {}, {}, {}) }

        compose.onNodeWithContentDescription("합성 기록 A 기록").performTouchInput { longClick() }
        compose.onNodeWithTag("confirm-dialog-confirm").performClick()
        compose.onNodeWithText("분석·편집이 끝난 뒤 다시 삭제해 주세요.").assertIsDisplayed()
        compose.onNodeWithText("취소").performClick()
        compose.onNodeWithContentDescription("합성 기록 A 기록").assertIsDisplayed()
    }
}
