package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.AppSettings
import com.example.ui.theme.AccentPresets
import com.example.ui.theme.LocalMessengerStyle
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    initialSettings: AppSettings,
    initialTab: Int = 0,
    mediaDirPath: String,
    onSave: (AppSettings) -> Unit,
    onExportJson: () -> Unit,
    onClearAllData: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val style = LocalMessengerStyle.current
    val context = LocalContext.current

    var draft by remember(initialSettings) { mutableStateOf(initialSettings) }
    var pollText by remember(initialSettings) { mutableStateOf(initialSettings.pollInterval.toString()) }
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 6)) }
    var confirmClearAll by remember { mutableStateOf(false) }

    var notifPermGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPermGranted = granted
    }

    val tabs = listOf(
        "👤 Профиль",
        "🔒 Конфиденциальность",
        "🌐 Сеть",
        "🎨 Вид",
        "🔔 Уведомления",
        "⚙ Поведение",
        "🔧 Дополнительно"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(style.panel)
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = style.text
                )
            }
            Text(
                text = "Настройки",
                color = style.text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 19.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp)
            )
            Button(
                onClick = {
                    val poll = pollText.toIntOrNull()?.coerceIn(500, 60000) ?: 2000
                    onSave(draft.copy(pollInterval = poll))
                },
                modifier = Modifier.testTag("settings_save_button")
            ) {
                Text("Сохранить")
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = style.panel,
            contentColor = style.accent,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            color = if (selectedTab == idx) style.accent else style.dim,
                            fontSize = 13.5.sp
                        )
                    }
                )
            }
        }
        HorizontalDivider(color = style.line)

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            when (selectedTab) {
                // 0: Профиль
                0 -> {
                    OutlinedTextField(
                        value = draft.firstName,
                        onValueChange = { draft = draft.copy(firstName = it) },
                        label = { Text("Имя") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_firstname_input")
                    )
                    OutlinedTextField(
                        value = draft.lastName,
                        onValueChange = { draft = draft.copy(lastName = it) },
                        label = { Text("Фамилия") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.username,
                        onValueChange = { if (!draft.accountRegistered) draft = draft.copy(username = it.removePrefix("@")) },
                        enabled = !draft.accountRegistered,
                        label = { Text("Имя пользователя (@username)") },
                        prefix = { Text("@") },
                        singleLine = true,
                        supportingText = {
                            Text(
                                if (draft.accountRegistered) "Ник закреплён за аккаунтом на сервере"
                                else "Используется как сетевой логин для чатов, LAN и Bluetooth LE"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_username_input")
                    )
                    OutlinedTextField(
                        value = draft.userBio,
                        onValueChange = { draft = draft.copy(userBio = it) },
                        label = { Text("О себе") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 1: Конфиденциальность
                1 -> {
                    SectionLabel("Кто видит время последнего входа")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "Все", "contacts" to "Контакты", "nobody" to "Никто").forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.privLastSeen == k,
                                onClick = { draft = draft.copy(privLastSeen = k) }
                            )
                        }
                    }

                    SectionLabel("Кто видит профиль и «О себе»")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "Все", "contacts" to "Контакты", "nobody" to "Никто").forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.privProfile == k,
                                onClick = { draft = draft.copy(privProfile = k) }
                            )
                        }
                    }

                    SectionLabel("Кто может добавлять в группы")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "Все", "contacts" to "Только контакты").forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.privGroups == k,
                                onClick = { draft = draft.copy(privGroups = k) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.passcode,
                        onValueChange = { draft = draft.copy(passcode = it) },
                        label = { Text("Код-пароль входа в приложение") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        supportingText = { Text("Оставьте пустым, чтобы отключить блокировку экраном") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_passcode_input")
                    )

                    SwitchSettingRow(
                        label = "Таймер 1 мин по умолчанию в новых секретных чатах",
                        checked = draft.secretDefaultSelfDestruct,
                        onCheckedChange = { draft = draft.copy(secretDefaultSelfDestruct = it) }
                    )

                    SectionLabel("Чёрный список (${draft.blockedUsers.size})")
                    if (draft.blockedUsers.isEmpty()) {
                        Text(
                            text = "Заблокированных пользователей нет. Заблокировать можно из профиля контакта.",
                            color = style.dim,
                            fontSize = 13.sp
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            draft.blockedUsers.forEach { user ->
                                AssistChip(
                                    onClick = {
                                        draft = draft.copy(blockedUsers = draft.blockedUsers - user)
                                    },
                                    label = { Text(user) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Разблокировать",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // 2: Сеть и Bluetooth
                2 -> {
                    OutlinedTextField(
                        value = draft.serverAddr,
                        onValueChange = { draft = draft.copy(serverAddr = it) },
                        label = { Text("Адрес сервера (host:port или URL)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_server_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = { draft = draft.copy(serverAddr = AppSettings.DEFAULT_SERVER) },
                            label = { Text("Основной сервер") }
                        )
                        AssistChip(
                            onClick = { draft = draft.copy(serverAddr = "localhost:8765") },
                            label = { Text("localhost:8765") }
                        )
                        AssistChip(
                            onClick = { draft = draft.copy(serverAddr = "10.0.2.2:8765") },
                            label = { Text("10.0.2.2:8765 (эмулятор)") }
                        )
                    }
                    SwitchSettingRow(
                        label = "Сетевой режим (обмен через сервер)",
                        checked = draft.netMode,
                        onCheckedChange = { draft = draft.copy(netMode = it) }
                    )
                    OutlinedTextField(
                        value = pollText,
                        onValueChange = { pollText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Интервал опроса сервера (мс, 500–60000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(color = style.line)
                    SwitchSettingRow(
                        label = "Bluetooth LE — общение рядом без интернета",
                        checked = draft.bleMode,
                        onCheckedChange = { draft = draft.copy(bleMode = it) }
                    )
                    Text(
                        text = "По Bluetooth LE устройства автоматически находят друг друга рядом. Ограничение на файл по Bluetooth — до 256 КБ, по сети — до 5 МБ. «Избранное» работает всегда локально.",
                        color = style.dim,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                // 3: Вид
                3 -> {
                    SectionLabel("Тема оформления")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChipButton(
                            text = "🌙 Тёмная",
                            selected = draft.userTheme == "dark",
                            onClick = { draft = draft.copy(userTheme = "dark") }
                        )
                        ChoiceChipButton(
                            text = "☀️ Светлая",
                            selected = draft.userTheme == "light",
                            onClick = { draft = draft.copy(userTheme = "light") }
                        )
                    }

                    SectionLabel("Цвет акцента")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentPresets.forEach { (hex, title) ->
                            val c = parseHexColor(hex)
                            val isSelected = draft.accentColor.equals(hex, ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) style.text else style.line,
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .clickable { draft = draft.copy(accentColor = hex) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = title, color = style.text, fontSize = 13.sp)
                            }
                        }
                    }

                    SectionLabel("Размер шрифта")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sm" to "Мелкий", "md" to "Средний", "lg" to "Крупный").forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.fontSize == k,
                                onClick = { draft = draft.copy(fontSize = k) }
                            )
                        }
                    }

                    SectionLabel("Обои чата")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "0" to "По умолчанию",
                            "1" to "Градиент синий"
                        ).forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.wallpaper == k,
                                onClick = { draft = draft.copy(wallpaper = k) }
                            )
                        }
                    }

                    SectionLabel("Скругление пузырей")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sm" to "Малое", "md" to "Среднее", "lg" to "Большое").forEach { (k, label) ->
                            ChoiceChipButton(
                                text = label,
                                selected = draft.bubbleRadius == k,
                                onClick = { draft = draft.copy(bubbleRadius = k) }
                            )
                        }
                    }

                    SwitchSettingRow(
                        label = "Компактный режим (меньше отступов)",
                        checked = draft.compactMode,
                        onCheckedChange = { draft = draft.copy(compactMode = it) }
                    )
                }

                // 4: Уведомления
                4 -> {
                    SwitchSettingRow(
                        label = "Показывать уведомления",
                        checked = draft.notifyOn,
                        onCheckedChange = { draft = draft.copy(notifyOn = it) }
                    )
                    SwitchSettingRow(
                        label = "Показывать текст сообщения в уведомлении",
                        checked = draft.notifyPreview,
                        onCheckedChange = { draft = draft.copy(notifyPreview = it) }
                    )
                    SwitchSettingRow(
                        label = "Звук уведомления",
                        checked = draft.notifySound,
                        onCheckedChange = { draft = draft.copy(notifySound = it) }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPermGranted) {
                        OutlinedButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Разрешить системные уведомления")
                        }
                    }
                }

                // 5: Поведение
                5 -> {
                    SwitchSettingRow(
                        label = "Отправка по Enter (на аппаратной клавиатуре)",
                        checked = draft.sendOnEnter,
                        onCheckedChange = { draft = draft.copy(sendOnEnter = it) }
                    )
                    SwitchSettingRow(
                        label = "Сохранять черновики между чатами",
                        checked = draft.saveDrafts,
                        onCheckedChange = { draft = draft.copy(saveDrafts = it) }
                    )
                }

                // 6: Дополнительно
                6 -> {
                    Text(
                        text = "Папка с медиафайлами:\n$mediaDirPath",
                        color = style.dim,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Экспортировать данные (JSON)")
                    }
                    Button(
                        onClick = { confirmClearAll = true },
                        colors = ButtonDefaults.buttonColors(containerColor = style.danger),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Удалить все данные")
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Удалить всё?") },
            text = { Text("Будут удалены все чаты и сообщения. Настройки останутся.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAllData()
                    }
                ) {
                    Text("Удалить", color = style.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val style = LocalMessengerStyle.current
    Text(
        text = text,
        color = style.dim,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun SwitchSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val style = LocalMessengerStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = style.text,
            fontSize = 14.5.sp,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChoiceChipButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val style = LocalMessengerStyle.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) style.accent else style.field)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else style.text,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
