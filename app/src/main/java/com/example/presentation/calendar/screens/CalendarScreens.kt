package com.example.presentation.calendar.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.domain.calendar.model.CalendarAccount
import com.example.domain.calendar.model.ZenithAttendee
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.example.presentation.calendar.viewmodel.CalendarViewModel
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ConnectedAccountsScreen(
    viewModel: CalendarViewModel,
    onAddAccount: () -> Unit,
    onManageCalendars: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Linked Accounts", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
            IconButton(onClick = onAddAccount) {
                Icon(Icons.Default.Add, contentDescription = "Add Account", tint = MediumPurple)
            }
        }

        if (uiState.connectedAccounts.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No accounts connected yet.", color = PolishTextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.connectedAccounts) { account ->
                    AccountItem(
                        account = account,
                        onManage = { onManageCalendars(account.email) },
                        onRemove = { viewModel.removeAccount(account.email) }
                    )
                }
            }
        }
    }
}

@Composable
fun AccountItem(account: CalendarAccount, onManage: () -> Unit, onRemove: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = account.photoUrl,
                contentDescription = null,
                modifier = Modifier.size(36.dp).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(account.displayName ?: "Google User", fontWeight = FontWeight.Bold, color = PolishTextPrimary, fontSize = 15.sp)
                Text(account.email, fontSize = 11.sp, color = PolishTextSecondary)
            }
            Row {
                IconButton(onClick = onManage, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "Manage", tint = MediumPurple, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = SoftRed, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun CalendarSelectionScreen(
    email: String,
    viewModel: CalendarViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    
    LaunchedEffect(email) {
        viewModel.fetchCalendarsForAccount(email)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Select Calendars", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(email, fontSize = 14.sp, color = PolishTextSecondary, modifier = Modifier.padding(start = 12.dp))
        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MediumPurple)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.remoteCalendars) { calendar ->
                    CalendarToggleItem(
                        calendar = calendar,
                        onToggle = { isSelected -> viewModel.toggleCalendar(calendar, isSelected) }
                    )
                }
            }
        }
    }
}

@Composable
fun CalendarToggleItem(calendar: ZenithCalendar, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape).background(
                        calendar.backgroundColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: MediumPurple
                    )
                )
                Column {
                    Text(calendar.summary, fontWeight = FontWeight.Bold, color = PolishTextPrimary, fontSize = 14.sp, maxLines = 1)
                    if (calendar.primary) {
                        Text("Primary Calendar", fontSize = 9.sp, color = MediumPurple, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Switch(
                checked = calendar.isSelected,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.onPrimary, checkedTrackColor = MediumPurple),
                modifier = Modifier.scale(0.8f)
            )
        }
    }
}

@Composable
fun EventsListScreen(viewModel: CalendarViewModel) = ZenithCalendarScreen(viewModel)

@Composable
fun EventItem(
    event: ZenithEvent,
    onClick: () -> Unit,
    onJoinMeeting: (String) -> Unit
) {
    val sdfTime = SimpleDateFormat("hh:mm a", Locale.getDefault())
    
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(MediumPurple))
            Column(modifier = Modifier.padding(12.dp).weight(1f)) {
                Text(event.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PolishTextPrimary, maxLines = 1)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(12.dp), tint = PolishTextSecondary)
                    Text(
                        text = if (event.isAllDay) "All Day" else "${sdfTime.format(Date(event.startTime))} - ${sdfTime.format(Date(event.endTime))}",
                        fontSize = 11.sp, color = PolishTextSecondary
                    )
                }
                if (event.location != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(12.dp), tint = PolishTextSecondary)
                        Text(event.location, fontSize = 11.sp, color = PolishTextSecondary, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(event.accountEmail, fontSize = 10.sp, color = MediumPurple.copy(alpha = 0.6f), fontWeight = FontWeight.SemiBold)
            }
            
            if (event.conferenceLink != null) {
                Box(modifier = Modifier.fillMaxHeight().padding(end = 12.dp), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = { onJoinMeeting(event.conferenceLink) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple.copy(alpha = 0.1f), contentColor = MediumPurple),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("JOIN", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
fun EventDetailDialog(
    event: ZenithEvent,
    onDismiss: () -> Unit,
    onJoinMeeting: (String) -> Unit
) {
    val sdfDate = SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault())
    val sdfTime = SimpleDateFormat("HH:mm", Locale.getDefault())
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .fillMaxHeight(0.6f),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // Top Bar with Close button and Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { /* Edit Action */ }) { Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(20.dp)) }
                    IconButton(onClick = { /* Delete Action */ }) { Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(20.dp)) }
                    IconButton(onClick = { /* More Action */ }) { Icon(Icons.Default.MoreVert, contentDescription = "More", modifier = Modifier.size(20.dp)) }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(MediumPurple.copy(alpha = 0.1f), CircleShape).size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp), tint = MediumPurple)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    // Event Header
                    item {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(modifier = Modifier.size(12.dp).padding(top = 8.dp).clip(CircleShape).background(MediumPurple))
                            Column {
                                Text(event.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                Text(
                                    text = "${sdfDate.format(Date(event.startTime))}  •  ${sdfTime.format(Date(event.startTime))} - ${sdfTime.format(Date(event.endTime))}",
                                    fontSize = 12.sp, color = PolishTextSecondary
                                )
                            }
                        }
                    }
                    
                    // Meeting Link
                    if (event.conferenceLink != null) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onJoinMeeting(event.conferenceLink) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoCall, 
                                    contentDescription = null, 
                                    tint = GoldenOrange, 
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Join with Google Meet", fontSize = 14.sp, color = MediumPurple, fontWeight = FontWeight.Medium)
                                    Text(event.conferenceLink.replace("https://", ""), fontSize = 12.sp, color = PolishTextSecondary, maxLines = 1)
                                }
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Link", tint = PolishTextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    
                    // Attendees
                    if (event.attendees.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Icon(Icons.Default.People, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(24.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column {
                                        Text("${event.attendees.size} guests", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                        val acceptedCount = event.attendees.count { it.responseStatus == "accepted" }
                                        val awaitingCount = event.attendees.size - acceptedCount
                                        Text("$acceptedCount yes, $awaitingCount awaiting", fontSize = 12.sp, color = PolishTextSecondary)
                                    }
                                    
                                    event.attendees.forEach { attendee ->
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(contentAlignment = Alignment.BottomEnd) {
                                                Surface(modifier = Modifier.size(36.dp), shape = CircleShape, color = MediumPurple.copy(alpha = 0.1f)) {
                                                    if (attendee.photoUrl != null) {
                                                        AsyncImage(
                                                            model = attendee.photoUrl,
                                                            contentDescription = null,
                                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(attendee.displayName?.take(1) ?: attendee.email.take(1).uppercase(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                                                        }
                                                    }
                                                }
                                                if (attendee.responseStatus == "accepted") {
                                                    Icon(
                                                        Icons.Default.CheckCircle, 
                                                        contentDescription = null, 
                                                        tint = EmeraldGreen, 
                                                        modifier = Modifier.size(14.dp).background(Color.White, CircleShape).border(1.dp, Color.White, CircleShape)
                                                    )
                                                }
                                            }
                                            Column {
                                                Text(attendee.displayName ?: attendee.email, fontSize = 14.sp, color = PolishTextPrimary, fontWeight = FontWeight.Medium)
                                                if (attendee.isOrganizer) {
                                                    Text("Organiser", fontSize = 12.sp, color = PolishTextSecondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    
                    // Reminders
                    if (event.reminders.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Icon(Icons.Default.Notifications, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(24.dp))
                                Text(event.reminders.first(), fontSize = 14.sp, color = PolishTextPrimary)
                            }
                        }
                    }
                    
                    // Calendar Name
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(24.dp))
                            Text(event.accountEmail, fontSize = 14.sp, color = PolishTextPrimary)
                        }
                    }
                }
            }
        }
    }
}
