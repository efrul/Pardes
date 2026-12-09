package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.InlineErrorBanner
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.biographies_license
import seforimapp.seforimapp.generated.resources.biographies_pack_available
import seforimapp.seforimapp.generated.resources.biographies_pack_cancel
import seforimapp.seforimapp.generated.resources.biographies_pack_checking
import seforimapp.seforimapp.generated.resources.biographies_pack_current
import seforimapp.seforimapp.generated.resources.biographies_pack_description
import seforimapp.seforimapp.generated.resources.biographies_pack_download
import seforimapp.seforimapp.generated.resources.biographies_pack_downloading
import seforimapp.seforimapp.generated.resources.biographies_pack_installed
import seforimapp.seforimapp.generated.resources.biographies_pack_missing
import seforimapp.seforimapp.generated.resources.biographies_pack_needed
import seforimapp.seforimapp.generated.resources.biographies_pack_problem
import seforimapp.seforimapp.generated.resources.biographies_pack_release
import seforimapp.seforimapp.generated.resources.biographies_pack_remove
import seforimapp.seforimapp.generated.resources.biographies_pack_title
import seforimapp.seforimapp.generated.resources.biographies_pack_update

/**
 * Settings › ניהול נתונים: abaye's biographies beside the library (BiographiesPack): what the folder has, whether his
 * latest release is newer, its download or its update, its removal, and his credit and licence.
 */
@Composable
fun BiographiesPackCard() {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    val shape = RoundedCornerShape(8.dp)
    val colors = JewelTheme.globalColors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, colors.borders.normal, shape)
                .background(colors.panelBackground)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(Res.string.biographies_pack_title), fontSize = 15.sp)
        Text(text = stringResource(Res.string.biographies_pack_description), fontSize = 12.sp, color = colors.text.info)
        val release = state.release?.let { " · " + stringResource(Res.string.biographies_pack_release, it) }.orEmpty()
        Text(
            text =
                if (state.installed != null) {
                    stringResource(Res.string.biographies_pack_installed, state.cards) + release
                } else {
                    stringResource(Res.string.biographies_pack_missing)
                },
            fontSize = 13.sp,
        )
        Text(text = availableText(state), fontSize = 12.sp, color = colors.text.info)
        PackWork(state)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PackButton(state, downloads)
            if (state.installed != null && !state.downloading) {
                OutlinedButton(onClick = downloads::remove) { Text(stringResource(Res.string.biographies_pack_remove)) }
            }
        }
        Text(
            text = stringResource(Res.string.biographies_credit) + " · " + stringResource(Res.string.biographies_license),
            fontSize = 11.sp,
            color = colors.text.info,
        )
    }
}

/** Where the biographies' tool shows they are missing: what they are, and their download in place. */
@Composable
fun BiographiesPackHint(modifier: Modifier = Modifier) {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.biographies_pack_needed), fontSize = 13.sp, color = JewelTheme.globalColors.text.info)
        PackWork(state)
        PackButton(state, downloads)
        Text(stringResource(Res.string.biographies_credit), fontSize = 11.sp, color = JewelTheme.globalColors.text.info)
    }
}

// The download or the update while the release is newer, its cancel while it goes on
@Composable
private fun PackButton(
    state: BiographiesDownloads.State,
    downloads: BiographiesDownloads,
) {
    when {
        state.downloading -> OutlinedButton(onClick = downloads::cancel) { Text(stringResource(Res.string.biographies_pack_cancel)) }
        state.newer ->
            DefaultButton(onClick = downloads::download) {
                Text(
                    stringResource(
                        if (state.installed ==
                            null
                        ) {
                            Res.string.biographies_pack_download
                        } else {
                            Res.string.biographies_pack_update
                        },
                    ),
                )
            }
    }
}

// That the download goes on, or why the last check or download stopped
@Composable
private fun ColumnScope.PackWork(state: BiographiesDownloads.State) {
    if (state.downloading) {
        Text(stringResource(Res.string.biographies_pack_downloading), fontSize = 12.sp, color = JewelTheme.globalColors.text.info)
    }
    state.problem?.let {
        InlineErrorBanner(text = stringResource(Res.string.biographies_pack_problem, it), modifier = Modifier.fillMaxWidth())
    }
}

// What is out: checking, a newer release, or that the folder has the latest
@Composable
private fun availableText(state: BiographiesDownloads.State): String =
    when {
        state.checking || !state.checked -> stringResource(Res.string.biographies_pack_checking)
        state.latest == null -> ""
        state.newer -> stringResource(Res.string.biographies_pack_available)
        else -> stringResource(Res.string.biographies_pack_current)
    }
