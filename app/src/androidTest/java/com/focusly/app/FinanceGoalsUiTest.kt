package com.focusly.app

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceGoalsUiTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private lateinit var deps: TestDependencies

  @Before fun reset() {
    deps = EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext<Context>(), TestDependencies::class.java)
    val security = ui.activity.security
    runBlocking(Dispatchers.IO) {
      security.setProtection("app", false)
      security.setProtection("finance", false)
      deps.db().clearAllTables()
      deps.local().ensureLists()
      deps.focus().resetAfterRestore()
    }
    ui.runOnUiThread { deps.audio().stopPlayback() }
    ui.waitUntil(5000) { ui.activity.security.state.value.loaded && !ui.activity.security.state.value.app && !ui.activity.security.state.value.finance }
    ui.waitForIdle()
  }

  private fun open(route: String) { ui.runOnUiThread { ui.activity.startActivity(Intent(ui.activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route", route)) } }

  private fun openFinance() {
    ui.onNode(hasScrollAction()).performScrollToNode(hasText("Finance"))
    ui.onNode(hasText("Finance") and hasClickAction()).performClick()
  }

  @Test fun expenseCategoryCanBeCreatedAndAssignedWithExactMoney() {
    openFinance()
    ui.onNodeWithTag("finance-list").performScrollToNode(hasText("Expense"))
    ui.onNodeWithText("Expense").performClick()
    ui.waitUntil(5000) { ui.onAllNodesWithTag("Amount · BDT").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithText("+ New category").performScrollTo().performClick()
    ui.onNodeWithTag("Category name").performTextInput("Campus")
    ui.onNodeWithText("Save category").performScrollTo().performClick()
    ui.waitUntil(5000) {
      runBlocking(Dispatchers.IO) { deps.db().financeDao().getCategories().any { it.name == "Campus" } }
    }
    ui.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Food")))
      .performScrollToNode(hasText("Campus"))
    ui.onNodeWithText("Campus").performScrollTo().performClick()
    ui.onNodeWithTag("Amount · BDT").performScrollTo().performTextInput("12.345")
    ui.onNodeWithTag("Note").performScrollTo().performTextInput("চা, coffee")
    ui.onNodeWithText("Save transaction").performScrollTo().performClick()
    val today = LocalDate.now().toString()
    ui.waitUntil(5000) {
      runBlocking(Dispatchers.IO) { deps.db().financeDao().getTransactions(today, today).any { it.transaction.note == "চা, coffee" && it.transaction.amountMinor == 1235L && it.transaction.type == "EXPENSE" && it.categoryName == "Campus" } }
    }
    ui.onNodeWithTag("finance-list").performScrollToNode(hasText("চা, coffee"))
    ui.onNodeWithText("চা, coffee").assertIsDisplayed()
  }

  @Test fun savingsCategoryCanBeCreatedAndAssignedFromVaultEditor() {
    openFinance()
    ui.onNodeWithTag("finance-list").performScrollToNode(hasText("Target"))
    ui.onNodeWithText("Target").performClick()
    ui.onNodeWithText("+ New category").performScrollTo().performClick()
    ui.onNodeWithTag("Category name").performTextInput("Travel fund")
    ui.onNodeWithText("Save category").performScrollTo().performClick()
    ui.waitUntil(5000) { ui.onAllNodesWithText("Travel fund").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithText("Travel fund").performScrollTo().performClick()
    ui.onNodeWithTag("Vault name").performTextInput("Japan trip")
    ui.onNodeWithTag("Total target · BDT").performScrollTo().performTextInput("200")
    ui.onNodeWithText("Create Savings Vault").performScrollTo().performClick()
    ui.waitUntil(5000) {
      runBlocking(Dispatchers.IO) {
        val dao = deps.db().financeDao()
        val category = dao.getCategories().singleOrNull { it.name == "Travel fund" && it.type == "SAVINGS" }
        category != null && dao.savingsGoals().first().any {
          it.goal.name == "Japan trip" && it.goal.categoryId == category.id
        }
      }
    }
  }

  @Test fun goalCreationAndAbsoluteProgressPersistFromUi() {
    open("goals")
    ui.waitUntil(5000) { ui.onAllNodesWithContentDescription("Create goal").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithContentDescription("Create goal").performClick()
    ui.onNodeWithTag("Goal name").performTextInput("Read ten chapters")
    ui.onNodeWithText("Count").performScrollTo().performClick()
    ui.onNodeWithTag("Target value").performTextClearance()
    ui.onNodeWithTag("Target value").performTextInput("10")
    ui.onNodeWithText("Save goal").performScrollTo().performClick()
    ui.waitUntil(5000) { runBlocking(Dispatchers.IO) { deps.db().goalsDao().goals().first().any { it.name == "Read ten chapters" && it.goalType == "COUNT" && it.targetValue == "10" } } }
    ui.onNodeWithTag("goals-list").performScrollToNode(hasText("Read ten chapters"))
    ui.onNode(hasText("Read ten chapters") and hasClickAction()).performClick()
    ui.onNodeWithText("＋ Record Progress").performScrollTo().performClick()
    ui.onNodeWithTag("Current total").performTextClearance()
    ui.onNodeWithTag("Current total").performTextInput("4")
    ui.onNodeWithTag("Progress note").performTextInput("Four chapters done")
    ui.onNodeWithText("Record progress").performScrollTo().performClick()
    ui.waitUntil(5000) { runBlocking(Dispatchers.IO) { deps.db().goalsDao().goals().first().any { it.name == "Read ten chapters" && it.currentValue == "4" } } }
    ui.onNodeWithTag("goal-detail").performScrollToNode(hasText("Four chapters done"))
    ui.onNodeWithText("Four chapters done").assertIsDisplayed()
  }
}
