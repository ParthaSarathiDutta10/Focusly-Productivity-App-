package com.focusly.app.feature.habits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.focusly.app.core.database.HabitCategoryEntity
import com.focusly.app.core.designsystem.*

@Composable internal fun HabitCategoryManager(state:HabitUiState,vm:HabitsViewModel) {
  var show by remember { mutableStateOf(false) };var draft by remember { mutableStateOf("") }
  TextButton({show=true}) { Text("Manage Categories") }
  if(show) AlertDialog(onDismissRequest={show=false},title={Text("Habit Categories")},text={
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
      LazyColumn(Modifier.heightIn(max=260.dp)) { items(state.categories,key={it.id}) { category ->
        var name by remember(category.name) { mutableStateOf(category.name) }
        Row { OutlinedTextField(name,{name=it},Modifier.weight(1f),singleLine=true)
          IconButton({vm.saveCategory(category.copy(name=name))}){Icon(Icons.Outlined.Check,"Rename category")}
          IconButton({vm.deleteCategory(category.id)}){Icon(Icons.Outlined.DeleteOutline,"Delete category; keep habits")}
        }
      } }
      OutlinedTextField(draft,{draft=it},label={Text("New category")},singleLine=true)
      TextButton({if(draft.isNotBlank()){vm.saveCategory(HabitCategoryEntity(name=draft));draft=""}}){Text("Add category")}
      state.local.error?.let { Text(it,color=Rose) }
    }
  },confirmButton={TextButton({show=false}){Text("Done")}},containerColor=Card)
}
