package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.ui.widget.WidgetStyles
import com.example.ui.widget.ZenithWidget
import com.example.ui.widget.loadWData
import com.example.ui.widget.renderWidgetStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Profile: choose which design the home-screen widget uses. Each card is a live preview drawn with your own numbers;
 * tapping one switches the widget on the home screen straight away.
 */
@Composable
fun WidgetStylePicker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(WidgetStyles.get(context)) }
    var previews by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(Unit) {
        previews = withContext(Dispatchers.Default) {
            runCatching {
                val d = loadWData(context)
                WidgetStyles.all.filter { it.first != "classic" }.associate { it.first to renderWidgetStyle(it.first, d, 501, 578).asImageBitmap() }
            }.getOrDefault(emptyMap())
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SLabel("Home-screen widget")
        Text("Pick the design your widget uses. It changes on the home screen as soon as you tap one. Made for the 4 × 4 size.", fontSize = 12.sp, color = PolishTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(WidgetStyles.all, key = { it.first }) { (id, name) ->
                val on = id == current
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.width(150.dp).clip(shape).background(sLow()).border(if (on) 2.dp else 1.dp, if (on) MediumPurple else sHairline(), shape)
                        .clickable {
                            current = id; WidgetStyles.set(context, id)
                            scope.launch(Dispatchers.IO) { runCatching { ZenithWidget.refreshAll(context.applicationContext) } }
                        }.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val img = previews[id]
                    Box(Modifier.fillMaxWidth().aspectRatio(334f / 385f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0F1016)), contentAlignment = Alignment.Center) {
                        if (img != null) Image(bitmap = img, contentDescription = "$name widget preview", modifier = Modifier.fillMaxSize())
                        else Text(if (id == "classic") "The widget as it is today" else "Loading…", fontSize = 11.sp, color = Color(0xFFA9A6BD), modifier = Modifier.padding(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                        if (on) SPill("In use", MediumPurple)
                    }
                }
            }
        }
    }
}
