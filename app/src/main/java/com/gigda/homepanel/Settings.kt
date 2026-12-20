package com.gigda.homepanel

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun installedApps(ctx: Context): List<AppTile> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .map { AppTile(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .filter { it.pkg != ctx.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun SettingsScreen(config: Config, onSave: (Config) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var localHost by remember { mutableStateOf(config.localHost) }
    var remoteHost by remember { mutableStateOf(config.remoteHost) }
    var localPort by remember { mutableStateOf(config.localPort.toString()) }
    var remotePort by remember { mutableStateOf(config.remotePort.toString()) }
    var user by remember { mutableStateOf(config.user) }
    var pass by remember { mutableStateOf(config.pass) }
    var preset by remember { mutableStateOf(config.preset) }
    var channels by remember { mutableStateOf(config.channels.toString()) }
    var template by remember { mutableStateOf(config.customTemplate) }
    var sensibo by remember { mutableStateOf(config.sensiboKey) }
    val extras = remember { mutableStateListOf<Extra>().apply { addAll(config.extras) } }
    val tiles = remember { mutableStateListOf<AppTile>().apply { addAll(config.tiles) } }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val apps = remember { installedApps(ctx) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("הגדרות", fontSize = 26.sp)

        Text("מזגנים (Sensibo)", fontSize = 18.sp)
        OutlinedTextField(sensibo, { sensibo = it }, label = { Text("מפתח API של סנסיבו") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())

        Spacer(Modifier.height(8.dp))
        Text("אפליקציות קיצור (אלקטרא, סמיקום ועוד)", fontSize = 18.sp)
        tiles.forEachIndexed { i, t ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(t.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { tiles.removeAt(i) }) { Text("הסר") }
            }
        }
        if (!picking) {
            TextButton(onClick = { picking = true }) { Text("+ הוסף אפליקציה") }
        } else {
            OutlinedTextField(query, { query = it }, label = { Text("חיפוש לפי שם") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            val shown = apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }.take(12)
            shown.forEach { a ->
                Text(
                    a.label, fontSize = 17.sp,
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (tiles.none { it.pkg == a.pkg }) tiles.add(a)
                        picking = false; query = ""
                    }.padding(vertical = 10.dp)
                )
            }
            TextButton(onClick = { picking = false; query = "" }) { Text("סגור") }
        }

        Spacer(Modifier.height(8.dp))
        Text("מצלמות (NVR)", fontSize = 18.sp)
        OutlinedTextField(localHost, { localHost = it }, label = { Text("כתובת ברשת הבית (למשל 192.168.1.50)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(localPort, { localPort = it }, label = { Text("פורט RTSP בבית") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(remoteHost, { remoteHost = it }, label = { Text("כתובת מרחוק (לא חובה)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(remotePort, { remotePort = it }, label = { Text("פורט RTSP מרחוק") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(user, { user = it }, label = { Text("שם משתמש") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(pass, { pass = it }, label = { Text("סיסמה") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(channels, { channels = it }, label = { Text("מספר ערוצים ב-NVR") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

        Text("סוג כתובת RTSP", fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(preset == "HIK", { preset = "HIK" }, label = { Text("Hikvision") })
            FilterChip(preset == "DAHUA", { preset = "DAHUA" }, label = { Text("Dahua") })
            FilterChip(preset == "CUSTOM", { preset = "CUSTOM" }, label = { Text("מותאם") })
        }
        if (preset == "CUSTOM") {
            OutlinedTextField(
                template, { template = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("תבנית: {user} {pass} {host} {port} {ch} {sub} {s}") }
            )
        }

        Spacer(Modifier.height(8.dp))
        Text("מצלמות נוספות (כתובת RTSP מלאה)", fontSize = 16.sp)
        extras.forEachIndexed { i, e ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(e.name, { extras[i] = e.copy(name = it) }, label = { Text("שם") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(e.url, { extras[i] = e.copy(url = it) }, label = { Text("rtsp://...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                TextButton(onClick = { extras.removeAt(i) }) { Text("הסר") }
            }
        }
        TextButton(onClick = { extras.add(Extra("", "")) }) { Text("+ הוסף מצלמה") }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onSave(
                    Config(
                        localHost.trim(), remoteHost.trim(),
                        localPort.toIntOrNull() ?: 554, remotePort.toIntOrNull() ?: 554,
                        user.trim(), pass, preset,
                        (channels.toIntOrNull() ?: 4).coerceIn(0, 64),
                        template.trim(), extras.toList(),
                        sensibo.trim(), tiles.toList()
                    )
                )
            }) { Text("שמור") }
            TextButton(onClick = onCancel) { Text("ביטול") }
        }
    }
}
