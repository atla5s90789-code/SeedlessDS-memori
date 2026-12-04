package com.seedlessds.app.emu

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seedlessds.app.R
import com.seedlessds.core.SeedlessCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHOWN = 100

private data class Target(val offset: Int, val widths: List<MemorySearch.Width>, val value: Long, val frozen: Boolean)

private fun address(offset: Int) = String.format("%08X", MemorySearch.RAM_BASE + offset)

private fun parseValue(text: String): Long? = text.trim().toLongOrNull()?.takeIf { it in 0..0xFFFFFFFFL }

@Composable
fun MemorySearchScreen(onBack: () -> Unit) {
    val search = MemoryTools.search
    val scope = rememberCoroutineScope()
    val colors = seedless
    var input by remember { mutableStateOf("") }
    var sizeChoice by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var target by remember { mutableStateOf<Target?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    // Result count and first matches; computed in the background with each scan.
    var state by remember { mutableStateOf<Pair<Int, List<MemorySearch.Hit>>?>(null) }
    BackHandler { onBack() }

    // Scans cover 4 MB, so keep them off the UI thread.
    fun run(scan: () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val (ok, next) = withContext(Dispatchers.Default) { scan() to snapshotState() }
            failed = !ok
            state = next
            refresh++
            busy = false
        }
    }

    // Reload the results of an earlier search when the screen is reopened.
    LaunchedEffect(Unit) { run { true } }
    val frozen = remember(refresh) { MemoryTools.frozenValues() }
    val value = parseValue(input)

    SeedlessScreenScaffold(
        title = stringResource(R.string.memory_search),
        subtitle = state?.let { stringResource(R.string.memory_results, it.first) }
            ?: stringResource(R.string.memory_not_started),
        onBack = onBack,
        hints = emptyList(),
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { text -> input = text.filter(Char::isDigit).take(10) },
                        label = { Text(stringResource(R.string.memory_value)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    if (!search.active) {
                        SeedlessSegmented(
                            options = listOf(stringResource(R.string.memory_auto), "8-bit", "16-bit", "32-bit"),
                            selected = sizeChoice,
                            onSelect = { sizeChoice = it },
                        )
                        val widths = if (sizeChoice == 0) MemorySearch.Width.values().toList()
                            else listOf(MemorySearch.Width.values()[sizeChoice - 1])
                        Button(
                            onClick = { run { search.start(widths, value) } },
                            enabled = !busy && value != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.memory_search_value)) }
                        OutlinedButton(
                            onClick = { run { search.start(widths, null) } },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.memory_search_unknown)) }
                    } else {
                        Button(
                            onClick = { run { search.refine(MemorySearch.Filter.EQUAL, value) } },
                            enabled = !busy && value != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.memory_equal)) }
                        listOf(
                            listOf(MemorySearch.Filter.CHANGED to R.string.memory_changed,
                                MemorySearch.Filter.UNCHANGED to R.string.memory_unchanged),
                            listOf(MemorySearch.Filter.INCREASED to R.string.memory_increased,
                                MemorySearch.Filter.DECREASED to R.string.memory_decreased),
                        ).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (filter, label) ->
                                    OutlinedButton(
                                        onClick = { run { search.refine(filter) } },
                                        enabled = !busy,
                                        modifier = Modifier.weight(1f),
                                    ) { Text(stringResource(label)) }
                                }
                            }
                        }
                        TextButton(onClick = { search.reset(); failed = false; state = null; refresh++ }, enabled = !busy) {
                            Text(stringResource(R.string.memory_new_search))
                        }
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (failed) Text(stringResource(R.string.memory_unavailable), color = colors.red)
                    notice?.let { Text(stringResource(it), color = colors.green) }
                    Text(stringResource(R.string.memory_help), color = colors.text3, fontSize = 11.sp)
                }
            }
            if (frozen.isNotEmpty()) {
                item { SeedlessSectionLabel(stringResource(R.string.memory_frozen), Modifier.fillMaxWidth()) }
                items(frozen) { entry ->
                    MemoryRow(address(entry.offset), entry.value.toString()) {
                        target = Target(entry.offset, listOf(entry.width), entry.value, true)
                    }
                }
            }
            state?.let { (total, hits) ->
                item {
                    SeedlessSectionLabel(
                        if (total > SHOWN) stringResource(R.string.memory_showing, SHOWN)
                        else stringResource(R.string.memory_results, total),
                        Modifier.fillMaxWidth(),
                    )
                }
                items(hits) { hit ->
                    MemoryRow(address(hit.offset), "${hit.previous} → ${hit.value}") {
                        target = Target(hit.offset, hit.widths, hit.value, frozen.any { it.offset == hit.offset })
                    }
                }
            }
        }
    }

    target?.let { current ->
        EditDialog(
            current,
            onDismiss = { target = null },
            onSaveCheat = { name, newValue, width ->
                val codes = CheatCode.write(current.offset, width, newValue)
                notice = if (SeedlessCore.cheatFindCustom(codes, codes.size) >= 0) {
                    R.string.memory_cheat_exists
                } else when (SeedlessCore.cheatAddCustom(name, codes, codes.size, true)) {
                    0 -> {
                        // The cheat now keeps the value; a lock would fight it when switched off.
                        MemoryTools.unfreeze(current.offset)
                        R.string.memory_cheat_saved
                    }
                    else -> R.string.memory_cheat_failed
                }
                target = null
                run { true }
            },
        ) { newValue, width, keep ->
            notice = null
            MemoryTools.unfreeze(current.offset)
            failed = !MemoryTools.write(current.offset, width, newValue)
            if (keep && !failed) MemoryTools.freeze(current.offset, width, newValue)
            target = null
            run { true }
        }
    }
}

private fun snapshotState(): Pair<Int, List<MemorySearch.Hit>>? {
    val search = MemoryTools.search
    return if (search.active) search.count() to search.results(SHOWN) else null
}

@Composable
private fun MemoryRow(address: String, value: String, onClick: () -> Unit) {
    val colors = seedless
    SeedlessRow(modifier = Modifier.padding(vertical = 2.dp), onClick = onClick) {
        Text(address, color = colors.text3, fontFamily = SeedlessMono, modifier = Modifier.weight(1f))
        Text(value, color = colors.text, fontFamily = SeedlessMono)
    }
}

@Composable
private fun EditDialog(
    target: Target,
    onDismiss: () -> Unit,
    onSaveCheat: (String, Long, MemorySearch.Width) -> Unit,
    onApply: (Long, MemorySearch.Width, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("Cheat ${address(target.offset)}") }
    var text by remember { mutableStateOf(target.value.toString()) }
    var keep by remember { mutableStateOf(target.frozen) }
    val value = parseValue(text)
    val width = value?.let { v -> target.widths.firstOrNull { v <= it.max } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(address(target.offset)) },
        text = {
            // Scrollable so every control stays reachable in landscape.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter(Char::isDigit).take(10) },
                    label = { Text(stringResource(R.string.memory_new_value)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = width == null,
                )
                Text(stringResource(R.string.memory_max, target.widths.last().max.toString()), fontSize = 11.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keep, onCheckedChange = { keep = it })
                    Text(stringResource(R.string.memory_freeze))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { input -> name = input.take(60) },
                    label = { Text(stringResource(R.string.memory_cheat_name)) },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = { onSaveCheat(CheatCode.cleanName(name), value!!, width!!) },
                    enabled = width != null && CheatCode.cleanName(name).isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(stringResource(R.string.memory_save_cheat)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(value!!, width!!, keep) }, enabled = width != null) {
                Text(stringResource(R.string.memory_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.memory_cancel)) } },
    )
}
