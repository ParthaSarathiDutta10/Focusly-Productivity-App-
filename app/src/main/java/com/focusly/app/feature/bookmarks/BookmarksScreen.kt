package com.focusly.app.feature.bookmarks

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import com.focusly.app.data.repository.LifeRepository
import com.focusly.app.feature.life.LifeHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class BookmarkFilter(val query:String="",val category:Long?=null,val kind:String="ALL",val limit:Int=100)
@HiltViewModel class BookmarksViewModel @Inject constructor(private val life:LifeRepository):ViewModel() {
  val filter=MutableStateFlow(BookmarkFilter())
  val records=filter.debounce(150).flatMapLatest { life.dao.bookmarks(it.query,it.category,it.kind,it.limit) }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
  val folders=life.bookmarkCategories.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
  val error=MutableStateFlow<String?>(null)
  fun save(bookmark:BookmarkEntity,tags:List<String>,onSaved:()->Unit={}) { viewModelScope.launch { runCatching {life.saveBookmark(bookmark,tags);onSaved()}.onFailure {error.value=it.message} } }
  fun delete(id:Long) { viewModelScope.launch {life.dao.deleteBookmark(id)} }
  fun folder(value:BookmarkCategoryEntity) { viewModelScope.launch {runCatching {require(value.name.isNotBlank());life.dao.saveBookmarkCategory(value.copy(name=value.name.trim()))}.onFailure {error.value=it.message?:"This folder name is already used"} } }
  fun deleteFolder(id:Long) {viewModelScope.launch {life.dao.deleteBookmarkCategory(id);filter.update {it.copy(category=null)}}}
}
@Composable fun BookmarksScreen(onBack:()->Unit,vm:BookmarksViewModel=hiltViewModel()) {
  val records by vm.records.collectAsState();val folders by vm.folders.collectAsState();val filters by vm.filter.collectAsState();val error by vm.error.collectAsState()
  val context=LocalContext.current;val clipboard=LocalClipboardManager.current
  var editing by remember { mutableStateOf(false) };var selected by remember {mutableStateOf<BookmarkWithDetails?>(null)}
  var folderManager by remember { mutableStateOf(false) };var newFolder by remember {mutableStateOf("")}
  var clipboardUrl by remember {mutableStateOf("")}
  BackHandler(editing){editing=false}
  if(editing) {
    var url by remember {mutableStateOf(selected?.bookmark?.url?:clipboardUrl)};var title by remember {mutableStateOf(selected?.bookmark?.title?:"")}
    var description by remember {mutableStateOf(selected?.bookmark?.description?:"")};var tags by remember {mutableStateOf(selected?.tags?.joinToString(", "){it.name}?:"")}
    var folder by remember {mutableStateOf(selected?.bookmark?.categoryId)}
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
      item {LifeHeader(if(selected==null)"Save New Link" else "Edit Bookmark",{editing=false},"Save",{vm.save((selected?.bookmark?:BookmarkEntity(url="",title="")).copy(url=url,title=title,description=description,categoryId=folder),tags.split(',')){editing=false;clipboardUrl=""}})}
      item {OutlinedTextField(url,{url=it},Modifier.fillMaxWidth(),label={Text("Website address")},singleLine=true)}
      item {OutlinedTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text("Title")})}
      item {OutlinedTextField(description,{description=it},Modifier.fillMaxWidth(),label={Text("Notes")},minLines=3)}
      item {OutlinedTextField(tags,{tags=it},Modifier.fillMaxWidth(),label={Text("Tags, separated by commas")})}
      item { Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {Pill("No Folder",selected=folder==null,onClick={folder=null});folders.forEach {Pill(it.name,selected=folder==it.id,onClick={folder=it.id})}} }
      if(selected!=null)item {TextButton({vm.delete(selected!!.bookmark.id);editing=false}){Text("Delete Bookmark",color=Rose)}}
      error?.let {item {Text(it,color=Rose)}}
    }
    return
  }
  LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
    item {LifeHeader("Bookmarks & Knowledge Hub",onBack,"+ Save",{selected=null;clipboardUrl="";editing=true})}
    item {Text("Saved Links & Reading Queue",color=TextMuted,fontSize=12.sp)}
    item {OutlinedTextField(filters.query,{q->vm.filter.update {it.copy(query=q,limit=100)}},Modifier.fillMaxWidth(),placeholder={Text("Search links, tags, domains…")},leadingIcon={Icon(Icons.Outlined.Search,null)},singleLine=true)}
    item {Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {listOf("ALL" to "All","UNREAD" to "Unread","FAVORITES" to "Favorites","ARCHIVED" to "Archived").forEach {(kind,label)->Pill(label,selected=filters.kind==kind,onClick={vm.filter.update {it.copy(kind=kind,limit=100)}})}}}
    item {AppCard(Modifier.fillMaxWidth()) { SectionLabel("Reading Queue");Text("${records.count{!it.bookmark.isRead}} unread in this view",fontWeight=FontWeight.SemiBold)
      Text("Save useful links, record notes and mark what you've read.",color=TextMuted,fontSize=12.sp)
      TextButton({clipboardUrl=clipboard.getText()?.text.orEmpty();selected=null;editing=true}){Text("Paste link from clipboard")}
    }}
    item {Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {Pill("All Folders",selected=filters.category==null,onClick={vm.filter.update {it.copy(category=null)}});folders.forEach {folder->Pill(folder.name,selected=filters.category==folder.id,onClick={vm.filter.update {it.copy(category=folder.id)}})};Pill("Manage",onClick={folderManager=true})}}
    if(records.isEmpty())item {EmptyState("Your knowledge shelf is ready","Save a link to start your reading queue.","Save New Link",{selected=null;editing=true})}
    items(records,key={it.bookmark.id}) { record->val link=record.bookmark
      AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment=Alignment.CenterVertically) {Icon(Icons.Outlined.Link,null,tint=Purple);Text(Uri.parse(link.url).host?:link.url,Modifier.weight(1f).padding(start=8.dp),fontSize=11.sp,color=TextMuted,maxLines=1);if(link.isFavorite)Icon(Icons.Outlined.Favorite,null,tint=Peach)}
        Text(link.title,fontWeight=FontWeight.SemiBold,fontSize=18.sp)
        if(link.description.isNotBlank())Text(link.description,color=TextMuted,fontSize=12.sp,maxLines=3)
        if(record.tags.isNotEmpty())Text(record.tags.joinToString(" "){"#${it.name}"},color=Purple,fontSize=11.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
          IconButton({runCatching {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(link.url)))}.onFailure {vm.error.value="No browser is available"}}){Icon(Icons.Outlined.OpenInNew,"Open bookmark")}
          IconButton({selected=record;editing=true}){Icon(Icons.Outlined.Edit,"Edit bookmark")}
          IconButton({vm.save(link.copy(isRead=!link.isRead),record.tags.map{it.name})}){Icon(if(link.isRead)Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,if(link.isRead)"Mark unread" else "Mark read",tint=if(link.isRead)Blue else TextMuted)}
          IconButton({vm.save(link.copy(isFavorite=!link.isFavorite),record.tags.map{it.name})}){Icon(Icons.Outlined.FavoriteBorder,"Toggle favorite",tint=if(link.isFavorite)Peach else TextMuted)}
          IconButton({vm.save(link.copy(isArchived=!link.isArchived),record.tags.map{it.name})}){Icon(Icons.Outlined.Archive,if(link.isArchived)"Restore bookmark" else "Archive bookmark")}
        }
      }
    }
    if(records.size>=filters.limit)item {TextButton({vm.filter.update {it.copy(limit=it.limit+100)}}){Text("Load More")}}
    error?.let {item {Text(it,color=Rose)}}
  }
  if(folderManager)AlertDialog(onDismissRequest={folderManager=false},title={Text("Bookmark Folders")},text={Column {
    LazyColumn(Modifier.heightIn(max=300.dp)) {items(folders,key={it.id}) {folder->var name by remember(folder.name){mutableStateOf(folder.name)};Row {OutlinedTextField(name,{name=it},Modifier.weight(1f),singleLine=true);IconButton({vm.folder(folder.copy(name=name))}){Icon(Icons.Outlined.Check,"Rename folder")};IconButton({vm.deleteFolder(folder.id)}){Icon(Icons.Outlined.DeleteOutline,"Delete folder")}}}}
    OutlinedTextField(newFolder,{newFolder=it},label={Text("New folder")});TextButton({if(newFolder.isNotBlank()){vm.folder(BookmarkCategoryEntity(name=newFolder));newFolder=""}}){Text("Add")}
  }},confirmButton={TextButton({folderManager=false}){Text("Done")}},containerColor=Card)
}
