package com.focusly.app.feature.life

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.focusly.app.core.designsystem.*
import java.time.LocalDate

@Composable fun LifeHeader(title:String,onBack:()->Unit,action:String?=null,onAction:(()->Unit)?=null) {
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
    IconButton(onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}
    Text(title,fontSize=20.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
    if(action!=null&&onAction!=null)TextButton(onAction){Text(action)}
  }
}
@Composable fun DateButton(date:LocalDate,onChange:(LocalDate)->Unit,label:String=date.toString()) {
  val context=LocalContext.current
  TextButton({DatePickerDialog(context,{_,y,m,d->onChange(LocalDate.of(y,m+1,d))},date.year,date.monthValue-1,date.dayOfMonth).show()}){Text(label)}
}
@Composable fun DataBars(values:List<Float>,labels:List<String>,color:Color=Purple) {
  val max=(values.maxOrNull()?:0f).coerceAtLeast(1f)
  Column { Canvas(Modifier.fillMaxWidth().height(115.dp)) {
    if(values.isNotEmpty()) { val step=size.width/values.size
      values.forEachIndexed { i,value -> val height=(value/max)*size.height;drawLine(color,Offset((i+.5f)*step,size.height),Offset((i+.5f)*step,size.height-height),strokeWidth=(step*.6f).coerceAtMost(25.dp.toPx())) }
    }
  }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { labels.forEach { Text(it,fontSize=9.sp,color=TextMuted) } }
  }
}
