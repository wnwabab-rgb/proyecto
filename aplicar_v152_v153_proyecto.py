#!/usr/bin/env python3
"""Paquete unificado v152 + v153 para proyecto:
- v152: Configuracion completa estilo Radio (fondo negro, lineas 1.mpx, 4 secciones limpias, sin recuadros/stageGlass, sin Fijar en Rapido, sin QR externo en Idioma, EPG solo Nombre+URL, sin Info/Limpiar nombres en Listas, sin scaleMpv, Inicio 4 modos, sin Bloquear cambios de menu, breadcrumbs corregidos, atajos filtrados).
- v153: VOD Agregados recientemente estrictos de 14 dias con salto automatico a Todas; barra lateral de generos 400.mpx con contador y encabezado GENEROS separado; limite de 5 canales recientes; boton Canales; reproductor VOD fluido sin recomposiciones por tick; Omitir y tarjetas de fin sin recuadros; guia transparente estilo Radio con miniatura 288x162 hardware y debounce 90ms.
- Safety: asegura import coil3.request.allowHardware en LiveStage.kt.
"""
import pathlib

ROOT = pathlib.Path(".").resolve()
assert (ROOT / "app/build.gradle.kts").is_file(), "Ejecuta este script desde la raiz de proyecto."

def replace_once(text: str, old: str, new: str, label: str) -> str:
    cnt = text.count(old)
    assert cnt == 1, f"[{label}] Se esperaba 1 coincidencia, se encontraron {cnt}"
    return text.replace(old, new, 1)

# ======================== SAFETY LiveStage.kt ========================
ls_path = ROOT / "app/src/main/java/app/done/dynamic/features/live/LiveStage.kt"
ls_txt = ls_path.read_text(encoding="utf-8")
if ".allowHardware(" in ls_txt and "import coil3.request.allowHardware" not in ls_txt:
    ls_txt = replace_once(
        ls_txt,
        "import coil3.compose.AsyncImage\n",
        "import coil3.compose.AsyncImage\nimport coil3.request.allowHardware\n",
        "LiveStage.allowHardwareImport",
    )
    ls_path.write_text(ls_txt, encoding="utf-8")

# ======================== BLOQUE v152 (proyecto) ========================

# ------------------------------------------------------------------------------
# 1. MorePages.kt: portada de Configuracion en 4 secciones estilo Radio sin recuadros
# ------------------------------------------------------------------------------
mp_path = ROOT / "app/src/main/java/app/done/dynamic/features/more/MorePages.kt"
mp = mp_path.read_text(encoding="utf-8")

old_mp_cards = """    SettingsGroupCard(DOneIcon.LIVE_TV, R.string.settings_live_tv, R.string.settings_card_live, 4),"""
new_mp_cards = """    SettingsGroupCard(DOneIcon.LIVE_TV, R.string.settings_live_tv, R.string.settings_card_live, 0),"""
mp = replace_once(mp, old_mp_cards, new_mp_cards, "MorePages.liveCountZero")

old_mp_page = """    val visibleEntries = remember {
        val activeIndices = setOf(2, 6, 8, 9, 11)
        SettingsCards.mapIndexedNotNull { idx, card ->
            if (idx in activeIndices) idx to card else null
        }
    }
    Column(Modifier.fillMaxSize().focusGroup()) {
        PageHead(stringResource(R.string.common_nav_settings)) {
            Spacer(Modifier.weight(1f))
            StageTool(
                text = stringResource(R.string.common_search),
                icon = DOneIcon.SEARCH,
                boxed = true,
                onClick = { lastOpenedCard = null; onSearch() },
            )
        }
        LazyColumn(
            modifier = Modifier.padding(top = 18.mpx).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.mpx),
            contentPadding = PaddingValues(bottom = 40.mpx),
        ) {
            itemsIndexed(visibleEntries, key = { _, pair -> pair.first }) { pos, (index, card) ->
                val isEntry = (back == null && pos == 0) || index == back
                StageSurface(
                    onClick = { lastOpenedCard = index; onOpenGroup(index) },
                    radius = 16.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier.background(Color(0xFF111318), RoundedCornerShape(16.mpx)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.mpx)
                        .then(if (isEntry) Modifier.focusRequester(entry) else Modifier),
                ) { focused ->
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 22.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.mpx),
                    ) {
                        DOneIcon(card.icon, if (focused) StageColors.FxText else stageAccent.accent, Modifier.size(26.mpx))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(card.nameRes),
                                style = stageText(21, 800),
                                color = if (focused) StageColors.FxText else StageColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(card.summaryRes),
                                style = stageText(15, 400),
                                color = if (focused) StageColors.FxText.copy(alpha = 0.78f) else StageColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            (if (index == 1) profiles else card.count ?: pinned).toString(),
                            style = stageText(17, 700),
                            color = if (focused) StageColors.FxText.copy(alpha = 0.8f) else StageColors.Dim,
                        )
                        DOneIcon(DOneIcon.CHEVRON, if (focused) StageColors.FxText else StageColors.Dim, Modifier.size(18.mpx))
                    }
                }
            }
        }
    }"""

new_mp_page = """    val visibleEntries = remember {
        val activeIndices = setOf(2, 6, 8, 11)
        SettingsCards.mapIndexedNotNull { idx, card ->
            if (idx in activeIndices) idx to card else null
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).focusGroup()) {
        PageHead(stringResource(R.string.common_nav_settings)) {
            Spacer(Modifier.weight(1f))
            StageTool(
                text = stringResource(R.string.common_search),
                icon = DOneIcon.SEARCH,
                boxed = false,
                onClick = { lastOpenedCard = null; onSearch() },
            )
        }
        LazyColumn(
            modifier = Modifier.padding(top = 18.mpx).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(0.mpx),
            contentPadding = PaddingValues(bottom = 40.mpx),
        ) {
            itemsIndexed(visibleEntries, key = { _, pair -> pair.first }) { pos, (index, card) ->
                val isEntry = (back == null && pos == 0) || index == back
                StageSurface(
                    onClick = { lastOpenedCard = index; onOpenGroup(index) },
                    radius = 12.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.mpx)
                        .then(if (isEntry) Modifier.focusRequester(entry) else Modifier),
                ) { focused ->
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 22.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.mpx),
                    ) {
                        DOneIcon(card.icon, if (focused) StageColors.FxText else stageAccent.accent, Modifier.size(26.mpx))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(card.nameRes),
                                style = stageText(21, 800),
                                color = if (focused) StageColors.FxText else StageColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(card.summaryRes),
                                style = stageText(15, 400),
                                color = if (focused) StageColors.FxText.copy(alpha = 0.78f) else StageColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            (if (index == 1) profiles else card.count ?: pinned).toString(),
                            style = stageText(17, 700),
                            color = if (focused) StageColors.FxText.copy(alpha = 0.8f) else StageColors.Dim,
                        )
                        DOneIcon(DOneIcon.CHEVRON, if (focused) StageColors.FxText else StageColors.Dim, Modifier.size(18.mpx))
                    }
                    if (!focused) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 14.mpx)
                                .height(1.mpx)
                                .background(Color.White.copy(alpha = 0.10f)),
                        )
                    }
                }
            }
        }
    }"""

mp = replace_once(mp, old_mp_page, new_mp_page, "MorePages.SettingsPageRadioStyle")
mp_path.write_text(mp, encoding="utf-8")

# ------------------------------------------------------------------------------
# 2. SettingsStage.kt: negro puro, lineas 1.mpx en filas/campos/acciones y panel derecho sin stageGlass
# ------------------------------------------------------------------------------
st_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/SettingsStage.kt"
st = st_path.read_text(encoding="utf-8")

old_st_box = """        BoxWithConstraints(modifier.fillMaxSize()) {"""
new_st_box = """        BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {"""
st = replace_once(st, old_st_box, new_st_box, "SettingsStage.pureBlackBg")

old_st_col_panel = """            val help = panel.help
            val editor = panel.editor
            val showRightPanel = editor != null || panelTop != null
            val contentW = if (showRightPanel) w * 1060 else w * 1792
            val rowsTop = if (toolbar != null) 182.mpx else 98.mpx
            if (toolbar != null) {
                Row(
                    Modifier.padding(start = w * 50, top = 98.mpx).width(contentW).height(76.mpx).padding(horizontal = 6.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                    content = toolbar,
                )
            }
            if (list != null) list(Modifier.padding(start = w * 50, top = rowsTop).width(contentW).fillMaxHeight())
            else CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                Column(
                    Modifier
                        .padding(start = w * 50, top = rowsTop)
                        .width(contentW)
                        .fillMaxHeight()
                        .focusRequester(rowsFocus)
                        .focusGroup()
                        .verticalScroll(scroll)
                        .padding(bottom = 40.mpx),
                    verticalArrangement = Arrangement.spacedBy(6.mpx),
                    content = rows,
                )
            }
            if (showRightPanel) {
                Column(
                    Modifier
                        .padding(start = w * 1160, top = 98.mpx)
                        .width(w * 696)
                        .heightIn(max = maxHeight - 130.mpx)
                        .stageGlass(20.mpx)
                        .padding(24.mpx),
                ) {
                    if (editor != null) SettingPanelEditor(editor, help, onClosed = { panel.opener?.let { r -> runCatching { r.requestFocus() } } })
                    else if (panelTop != null) panelTop()
                }
            }"""

new_st_col_panel = """            val help = panel.help
            val editor = panel.editor
            val showRightPanel = editor != null || panelTop != null || help?.extra != null
            val contentW = if (showRightPanel) w * 1060 else w * 1792
            val rowsTop = if (toolbar != null) 182.mpx else 98.mpx
            if (toolbar != null) {
                Row(
                    Modifier.padding(start = w * 50, top = 98.mpx).width(contentW).height(76.mpx).padding(horizontal = 6.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                    content = toolbar,
                )
            }
            if (list != null) list(Modifier.padding(start = w * 50, top = rowsTop).width(contentW).fillMaxHeight())
            else CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                Column(
                    Modifier
                        .padding(start = w * 50, top = rowsTop)
                        .width(contentW)
                        .fillMaxHeight()
                        .focusRequester(rowsFocus)
                        .focusGroup()
                        .verticalScroll(scroll)
                        .padding(bottom = 40.mpx),
                    verticalArrangement = Arrangement.spacedBy(0.mpx),
                    content = rows,
                )
            }
            if (showRightPanel) {
                Row(
                    Modifier
                        .padding(start = w * 1144, top = 98.mpx)
                        .width(w * 712)
                        .height(maxHeight - 130.mpx),
                ) {
                    Box(
                        Modifier
                            .width(1.mpx)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color.Black)
                            .padding(start = 28.mpx, end = 16.mpx, top = 8.mpx, bottom = 24.mpx),
                    ) {
                        if (editor != null) {
                            SettingPanelEditor(editor, help, onClosed = { panel.opener?.let { r -> runCatching { r.requestFocus() } } })
                        } else {
                            if (panelTop != null) panelTop()
                            if (help?.extra != null) SettingPanelBody(help)
                        }
                    }
                }
            }"""
st = replace_once(st, old_st_col_panel, new_st_col_panel, "SettingsStage.columnAndRightPanel")

old_st_row_end = """            // A disabled row's "−" / "+" must not change it either.
            if (value != null) SettingValueView(value, onStep.takeIf { enabled })
        }
    }
}"""
new_st_row_end = """            // A disabled row's "−" / "+" must not change it either.
            if (value != null) SettingValueView(value, onStep.takeIf { enabled })
        }
        if (!focused) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}"""
st = replace_once(st, old_st_row_end, new_st_row_end, "SettingsStage.StageSettingRowDivider")

old_st_search = """fun StageSearchResultRow(icon: DOneIcon, path: String, title: String, value: String?, onClick: () -> Unit) {
    StageSurface(
        onClick = onClick,
        radius = StageRadii.Row,
        focusStyle = StageFocus.FX,
        modifier = Modifier.fillMaxWidth().height(84.mpx),
    ) { _ ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.mpx),
            horizontalArrangement = Arrangement.spacedBy(18.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DOneIcon(icon, StageColors.Muted, Modifier.size(24.mpx))
            Column(Modifier.weight(1f)) {
                Text(path, style = stageText(15.5f, 500), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 3.mpx))
                Text(title, style = stageText(21, 700), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.mpx), verticalAlignment = Alignment.CenterVertically) {
                if (!value.isNullOrBlank()) Text(value, style = stageText(18, 600), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                DOneIcon(DOneIcon.CHEVRON, StageColors.Muted, Modifier.size(20.mpx))
            }
        }
    }
}"""

new_st_search = """fun StageSearchResultRow(icon: DOneIcon, path: String, title: String, value: String?, onClick: () -> Unit) {
    StageSurface(
        onClick = onClick,
        radius = StageRadii.Row,
        focusStyle = StageFocus.FX,
        modifier = Modifier.fillMaxWidth().height(84.mpx),
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.mpx),
            horizontalArrangement = Arrangement.spacedBy(18.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DOneIcon(icon, StageColors.Muted, Modifier.size(24.mpx))
            Column(Modifier.weight(1f)) {
                Text(path, style = stageText(15.5f, 500), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 3.mpx))
                Text(title, style = stageText(21, 700), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.mpx), verticalAlignment = Alignment.CenterVertically) {
                if (!value.isNullOrBlank()) Text(value, style = stageText(18, 600), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                DOneIcon(DOneIcon.CHEVRON, StageColors.Muted, Modifier.size(20.mpx))
            }
        }
        if (!focused) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}"""
st = replace_once(st, old_st_search, new_st_search, "SettingsStage.StageSearchResultRowDivider")

old_st_field_end = """            if (lit && !editing) Text(stringResource(R.string.common_edit), style = stageText(18, 700), color = a.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}"""
new_st_field_end = """            if (lit && !editing) Text(stringResource(R.string.common_edit), style = stageText(18, 700), color = a.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!lit) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}"""
st = replace_once(st, old_st_field_end, new_st_field_end, "SettingsStage.StageFieldRowDivider")

old_st_actions = """fun StageActionColumn(actions: List<StageAction>, back: FocusRequester?, first: FocusRequester? = null) {
    val a = stageAccent
    Column(Modifier.padding(top = 20.mpx), verticalArrangement = Arrangement.spacedBy(8.mpx)) {
        actions.forEachIndexed { i, act ->
            var longAt by remember { mutableLongStateOf(0L) }
            StageSurface(
                onClick = { if (android.os.SystemClock.uptimeMillis() - longAt > 800) act.onClick() },
                radius = StageRadii.Pill,
                idle = Modifier.background(StageColors.ControlFill, RoundedCornerShape(StageRadii.Pill)),
                onLongClick = act.onLongClick?.let { l -> { longAt = android.os.SystemClock.uptimeMillis(); l() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.mpx)
                    .then(if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier)
                    .focusProperties { if (back != null) left = back }
                    .onPreviewKeyEvent { e ->
                        if (back != null && e.key == Key.Back) {
                            if (e.type == KeyEventType.KeyUp) runCatching { back.requestFocus() }
                            true
                        } else false
                    },
            ) { focused ->
                Row(
                    Modifier.padding(horizontal = 18.mpx),
                    horizontalArrangement = Arrangement.spacedBy(10.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val c = when {
                        focused -> a.onAccent
                        act.danger -> StageColors.Danger
                        else -> StageColors.Text
                    }
                    DOneIcon(act.icon, if (focused) a.onAccent else if (act.danger) StageColors.Danger else a.accent, Modifier.size(20.mpx))
                    Text(act.label, style = stageText(18, 700), color = c, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}"""

new_st_actions = """fun StageActionColumn(actions: List<StageAction>, back: FocusRequester?, first: FocusRequester? = null) {
    val a = stageAccent
    Column(Modifier.padding(top = 20.mpx), verticalArrangement = Arrangement.spacedBy(0.mpx)) {
        actions.forEachIndexed { i, act ->
            var longAt by remember { mutableLongStateOf(0L) }
            StageSurface(
                onClick = { if (android.os.SystemClock.uptimeMillis() - longAt > 800) act.onClick() },
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                onLongClick = act.onLongClick?.let { l -> { longAt = android.os.SystemClock.uptimeMillis(); l() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.mpx)
                    .then(if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier)
                    .focusProperties { if (back != null) left = back }
                    .onPreviewKeyEvent { e ->
                        if (back != null && e.key == Key.Back) {
                            if (e.type == KeyEventType.KeyUp) runCatching { back.requestFocus() }
                            true
                        } else false
                    },
            ) { focused ->
                Row(
                    Modifier.padding(horizontal = 18.mpx),
                    horizontalArrangement = Arrangement.spacedBy(12.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val c = when {
                        focused -> StageColors.FxText
                        act.danger -> StageColors.Danger
                        else -> StageColors.Text
                    }
                    DOneIcon(act.icon, if (focused) StageColors.FxText else if (act.danger) StageColors.Danger else a.accent, Modifier.size(20.mpx))
                    Text(act.label, style = stageText(18, 700), color = c, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!focused) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.mpx)
                            .height(1.mpx)
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                }
            }
        }
    }
}"""
st = replace_once(st, old_st_actions, new_st_actions, "SettingsStage.StageActionColumnRadioStyle")
st_path.write_text(st, encoding="utf-8")

# ------------------------------------------------------------------------------
# 3. SettingsScreen.kt: Numeros de canal en Reproductor, quitar Vista de episodios,
#    quitar Fijar en Rapido (onLongClick + SettingsRowMenu), limpiar busqueda
# ------------------------------------------------------------------------------
ss_path = ROOT / "app/src/main/java/app/done/dynamic/features/shell/components/SettingsScreen.kt"
ss = ss_path.read_text(encoding="utf-8")

old_ss_search = """        val allowedVideoKeys = setOf(
            "vp_channel_numbers", "vp_live_preview", "vp_preview_audio", "vp_preview_on_ok",
            "vp_audio_sync", "vp_audio_lang", "vp_sub_lang", "vp_sub_style",
        )
        val activeSearchEntries = listOfNotNull(
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_playlists), stringResource(R.string.settings_search_keywords_playlists), DOneIcon.PLAYLIST, TileTone.PRIMARY) { open(SettingsTab.SOURCES) },
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_epg_sources), stringResource(R.string.settings_search_keywords_epg), DOneIcon.EPG, TileTone.PRIMARY) { open(SettingsTab.EPG) },
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_customize), stringResource(R.string.settings_search_keywords_customize), DOneIcon.SORT, TileTone.PRIMARY) { open(SettingsTab.CUSTOMIZE) },
            SettingsSearchEntry(stringResource(R.string.settings_app_group), stringResource(R.string.settings_language), stringResource(R.string.settings_search_keywords_language), DOneIcon.LANGUAGE, TileTone.PRIMARY,
                chip = languageChip, chipTone = TileTone.PRIMARY) { open(SettingsTab.LANGUAGE) },
            SettingsSearchEntry(stringResource(R.string.settings_group_app), stringResource(R.string.settings_app_startup), stringResource(R.string.settings_search_keywords_startup), DOneIcon.POWER, TileTone.SECONDARY,
                chip = startupLabel(startupMode)) { saveScroll(); dialogReturn = searchFieldFocus; showStartup = true },
            SettingsSearchEntry(stringResource(R.string.settings_group_app), "Control remoto y teclas", stringResource(R.string.settings_search_keywords_ch), DOneIcon.CH_NAV, TileTone.PRIMARY,
                chip = if (chNavEnabled) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (chNavEnabled) TileTone.PRIMARY else TileTone.SECONDARY) { open(SettingsTab.CH_NAV) },
            *app.done.dynamic.features.settings.lock.settingsLockSearchEntries(settingsLock, settingsLockVm) { saveScroll(); dialogReturn = searchFieldFocus }.toTypedArray(),
            SettingsSearchEntry(app.done.dynamic.features.settings.videoRowPath("vp_live_preview"), stringResource(R.string.settings_quick_live_preview), stringResource(R.string.settings_search_keywords_live_preview), DOneIcon.LIVE_TV, TileTone.TERTIARY,
                chip = if (livePreview) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (livePreview) TileTone.PRIMARY else TileTone.SECONDARY, showChevron = false) { toggleLivePreview(searchFieldFocus) },
            SettingsSearchEntry(app.done.dynamic.features.settings.videoRowPath("vp_preview_audio"), stringResource(R.string.settings_preview_audio), stringResource(R.string.settings_search_keywords_sound), DOneIcon.AUDIO, TileTone.SECONDARY,
                chip = if (previewAudio) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (previewAudio) TileTone.PRIMARY else TileTone.SECONDARY, showChevron = false) { settingsVm.setLivePreviewAudio(!previewAudio) },
            SettingsSearchEntry(app.done.dynamic.features.settings.videoRowPath("vp_channel_numbers"), stringResource(R.string.settings_quick_channel_numbers), stringResource(R.string.settings_search_keywords_channel_numbers), DOneIcon.LIVE_TV, TileTone.PRIMARY,
                chip = if (channelNumbers) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (channelNumbers) TileTone.PRIMARY else TileTone.SECONDARY, showChevron = false) { settingsVm.setDirectTune(!channelNumbers) },
            SettingsSearchEntry(app.done.dynamic.features.settings.videoRowPath("vp_sub_style"), stringResource(R.string.settings_subtitle_appearance), stringResource(R.string.settings_search_keywords_subtitle_appearance), DOneIcon.SUBTITLE, TileTone.TERTIARY) { open(SettingsTab.SUBTITLE_STYLE) },
        ) + app.done.dynamic.features.settings.VIDEO_QUICK_ROWS
            .filter { it.key in allowedVideoKeys && it.key !in setOf("vp_live_preview", "vp_preview_audio", "vp_channel_numbers", "vp_sub_style") }"""

new_ss_search = """        val allowedVideoKeys = setOf(
            "vp_channel_numbers",
            "vp_audio_sync", "vp_audio_lang", "vp_sub_lang", "vp_sub_style",
        )
        val activeSearchEntries = listOfNotNull(
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_playlists), stringResource(R.string.settings_search_keywords_playlists), DOneIcon.PLAYLIST, TileTone.PRIMARY) { open(SettingsTab.SOURCES) },
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_epg_sources), stringResource(R.string.settings_search_keywords_epg), DOneIcon.EPG, TileTone.PRIMARY) { open(SettingsTab.EPG) },
            SettingsSearchEntry(stringResource(R.string.settings_group_sources), stringResource(R.string.settings_customize), stringResource(R.string.settings_search_keywords_customize), DOneIcon.SORT, TileTone.PRIMARY) { open(SettingsTab.CUSTOMIZE) },
            SettingsSearchEntry(stringResource(R.string.settings_app_group), stringResource(R.string.settings_language), stringResource(R.string.settings_search_keywords_language), DOneIcon.LANGUAGE, TileTone.PRIMARY,
                chip = languageChip, chipTone = TileTone.PRIMARY) { open(SettingsTab.LANGUAGE) },
            SettingsSearchEntry(stringResource(R.string.settings_group_app), stringResource(R.string.settings_app_startup), stringResource(R.string.settings_search_keywords_startup), DOneIcon.POWER, TileTone.SECONDARY,
                chip = startupLabel(startupMode)) { saveScroll(); dialogReturn = searchFieldFocus; showStartup = true },
            SettingsSearchEntry(stringResource(R.string.settings_group_app), "Control remoto y teclas", stringResource(R.string.settings_search_keywords_ch), DOneIcon.CH_NAV, TileTone.PRIMARY,
                chip = if (chNavEnabled) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (chNavEnabled) TileTone.PRIMARY else TileTone.SECONDARY) { open(SettingsTab.CH_NAV) },
            *app.done.dynamic.features.settings.lock.settingsLockSearchEntries(settingsLock, settingsLockVm) { saveScroll(); dialogReturn = searchFieldFocus }.toTypedArray(),
            SettingsSearchEntry(stringResource(R.string.settings_vp_cat_player), stringResource(R.string.settings_channel_numbers), stringResource(R.string.settings_search_keywords_channel_numbers), DOneIcon.LIVE_TV, TileTone.PRIMARY,
                chip = if (channelNumbers) stringResource(R.string.common_on) else stringResource(R.string.common_off), chipTone = if (channelNumbers) TileTone.PRIMARY else TileTone.SECONDARY, showChevron = false) { settingsVm.setDirectTune(!channelNumbers) },
            SettingsSearchEntry(app.done.dynamic.features.settings.videoRowPath("vp_sub_style"), stringResource(R.string.settings_subtitle_appearance), stringResource(R.string.settings_search_keywords_subtitle_appearance), DOneIcon.SUBTITLE, TileTone.TERTIARY) { open(SettingsTab.SUBTITLE_STYLE) },
        ) + app.done.dynamic.features.settings.VIDEO_QUICK_ROWS
            .filter { it.key in allowedVideoKeys && it.key !in setOf("vp_channel_numbers", "vp_sub_style") }"""
ss = replace_once(ss, old_ss_search, new_ss_search, "SettingsScreen.searchCleanup")

old_ss_player_call = """                group == SettingsGroup.PLAYER -> {
                    CustomPlaybackPreferencesRows()
                }"""
new_ss_player_call = """                group == SettingsGroup.PLAYER -> {
                    CustomPlaybackPreferencesRows(settingsVm)
                }"""
ss = replace_once(ss, old_ss_player_call, new_ss_player_call, "SettingsScreen.passVmToPlayerRows")

old_ss_root_call = """                        RootRowStage(
                            row,
                            // Inside Quick every row is pinned by definition — the dot would say nothing.
                            pinned = false,
                            inQuick = false,
                            extra = extras[row.key],
                            onLongClick = { menuRow = row },
                            focus = if (row.key == menuReturnKey) menuReturnFocus else null,
                        )"""
new_ss_root_call = """                        RootRowStage(
                            row,
                            pinned = false,
                            inQuick = false,
                            extra = extras[row.key],
                            onLongClick = null,
                            focus = if (row.key == menuReturnKey) menuReturnFocus else null,
                        )"""
ss = replace_once(ss, old_ss_root_call, new_ss_root_call, "SettingsScreen.removeLongClickQuickMenu")

old_ss_menu_host = """    menuRow?.let { row ->
        val at = quickPinned.indexOf(row.key)
        // Order is a property of the Quick list, so it is only offered where that list is on screen.
        // In a row's home group the only thing the menu can usefully say is whether it is pinned.
        SettingsRowMenu(
            title = row.title,
            pinned = at >= 0,
            canMoveUp = inQuick && at > 0,
            canMoveDown = inQuick && at >= 0 && at < quickPinned.size - 1,
            onPinToggle = {
                // Unpinning from inside Quick takes the row out from under the cursor, so hand focus
                // to the row that slides into its place — the one below, or the one above when it was
                // last. Without this the sheet has nothing focused and the highlight drops to the spine.
                if (at >= 0 && inQuick) {
                    unpinReturnKey = quickPinned.getOrNull(at + 1) ?: quickPinned.getOrNull(at - 1)
                }
                settingsVm.setQuickPinnedKeys(
                    if (at >= 0) quickPinned - row.key else quickPinned + row.key,
                )
            },
            onMoveUp = {
                settingsVm.setQuickPinnedKeys(
                    quickPinned.toMutableList().apply { add(at - 1, removeAt(at)) },
                )
            },
            onMoveDown = {
                settingsVm.setQuickPinnedKeys(
                    quickPinned.toMutableList().apply { add(at + 1, removeAt(at)) },
                )
            },
            onDismiss = {
                menuReturnKey = unpinReturnKey ?: row.key
                unpinReturnKey = null
                menuRow = null
            },
        )
    }"""
ss = replace_once(ss, old_ss_menu_host, "    // v152: menu muerto 'Fijar en Rapido' eliminado.", "SettingsScreen.removeMenuHost")

old_ss_root_stage = """private fun RootRowStage(
    item: RootRow,
    pinned: Boolean,
    onLongClick: () -> Unit,
    /** Takes precedence over the row's own requester: used to give focus back after its menu closes. */
    focus: FocusRequester? = null,
    /** On Quick: the panel still explains the focused row; its hold-OK hint says Unpin. */
    inQuick: Boolean = false,
    extra: RowExtra? = null,
) {
    val on = stringResource(R.string.common_on)
    val off = stringResource(R.string.common_off)
    val pin = stringResource(R.string.settings_row_menu_pin)
    val unpin = stringResource(R.string.settings_key_unpin)
    val value = extra?.value ?: item.value ?: when {
        item.showChevron || item.key == "catchup_sources" -> SettingValue.Opens(item.chip)
        item.key == "epg_offset" -> SettingValue.Choice(item.chip.orEmpty())
        item.chip == on || item.chip == off -> SettingValue.Switch(item.chip == on)
        item.chip != null -> SettingValue.Choice(item.chip)
        else -> null
    }
    val words = app.done.dynamic.features.settings.settingWords(item.key, item.title, item.desc).let {
        if (inQuick && item.key.startsWith("vp_")) app.done.dynamic.features.settings.SettingWords(it.title, item.desc) else it
    }
    StageSettingRow(
        icon = item.icon,
        title = words.title,
        desc = words.line,
        value = value,
        onClick = extra?.onClick ?: item.onClick,
        onLongClick = onLongClick,
        onStep = extra?.onStep ?: item.onStep,
        pinned = pinned,
        help = settingHelp(item.key, words.title, item.desc, value, extra?.choices ?: item.choices, chosen = extra?.chosen ?: -1, recommended = extra?.recommended ?: item.recommended).let { h ->
            val hints = (extra?.hints ?: h.hints).map { if (inQuick && it.second == pin) it.first to unpin else it }
            h.copy(text = extra?.help ?: h.text, hints = hints, extra = extra?.extra)
        },
        modifier = (focus ?: item.focus)?.let { Modifier.focusRequester(it) } ?: Modifier,
    )
}"""

new_ss_root_stage = """private fun RootRowStage(
    item: RootRow,
    pinned: Boolean,
    onLongClick: (() -> Unit)? = null,
    /** Takes precedence over the row's own requester: used to give focus back after its menu closes. */
    focus: FocusRequester? = null,
    /** On Quick: the panel still explains the focused row; its hold-OK hint says Unpin. */
    inQuick: Boolean = false,
    extra: RowExtra? = null,
) {
    val on = stringResource(R.string.common_on)
    val off = stringResource(R.string.common_off)
    val value = extra?.value ?: item.value ?: when {
        item.showChevron || item.key == "catchup_sources" -> SettingValue.Opens(item.chip)
        item.key == "epg_offset" -> SettingValue.Choice(item.chip.orEmpty())
        item.chip == on || item.chip == off -> SettingValue.Switch(item.chip == on)
        item.chip != null -> SettingValue.Choice(item.chip)
        else -> null
    }
    val words = app.done.dynamic.features.settings.settingWords(item.key, item.title, item.desc)
    StageSettingRow(
        icon = item.icon,
        title = words.title,
        desc = words.line,
        value = value,
        onClick = extra?.onClick ?: item.onClick,
        onLongClick = onLongClick,
        onStep = extra?.onStep ?: item.onStep,
        pinned = false,
        help = settingHelp(item.key, words.title, item.desc, value, extra?.choices ?: item.choices, chosen = extra?.chosen ?: -1, recommended = extra?.recommended ?: item.recommended, pinnable = false).let { h ->
            h.copy(text = extra?.help ?: h.text, hints = extra?.hints ?: h.hints, extra = extra?.extra)
        },
        modifier = (focus ?: item.focus)?.let { Modifier.focusRequester(it) } ?: Modifier,
    )
}"""
ss = replace_once(ss, old_ss_root_stage, new_ss_root_stage, "SettingsScreen.RootRowStageNoPin")

old_ss_row_menu_fn = """/**
 * Hold OK on a sheet row: pin it to Quick, take it back out, or move it within Quick. Actions that
 * cannot apply are left out rather than greyed — a focusable row that refuses to do anything is worse
 * on a remote than one that is simply not there.
 */
@Composable
internal fun SettingsRowMenu(
    title: String,
    pinned: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onPinToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    // The Stage menu (playbook 11), as every other hold-OK menu.
    app.done.dynamic.ui.components.DOnePopup(onDismissRequest = onDismiss, stageLayout = true) {
        Box(
            Modifier.fillMaxSize().background(app.done.dynamic.ui.theme.StageColors.Scrim).longPressMenuGuard(),
            contentAlignment = Alignment.Center,
        ) {
            app.done.dynamic.ui.stage.StageMenu(Modifier.width(520.mpx).trapAllFocusExit().focusGroup()) {
                app.done.dynamic.ui.stage.StageMenuHeader(title = title, subtitle = null)
                app.done.dynamic.ui.stage.StageMenuItem(
                    stringResource(if (pinned) R.string.settings_row_menu_unpin else R.string.settings_row_menu_pin),
                    onClick = { onPinToggle(); onDismiss() },
                    icon = DOneIcon.SPARKLE,
                    modifier = Modifier.focusRequester(first),
                )
                if (canMoveUp) {
                    app.done.dynamic.ui.stage.StageMenuItem(
                        stringResource(R.string.settings_row_menu_move_up),
                        onClick = { onMoveUp(); onDismiss() },
                        icon = DOneIcon.CHEVRON_UP,
                    )
                }
                if (canMoveDown) {
                    app.done.dynamic.ui.stage.StageMenuItem(
                        stringResource(R.string.settings_row_menu_move_down),
                        onClick = { onMoveDown(); onDismiss() },
                        icon = DOneIcon.CHEVRON_DOWN,
                    )
                }
            }
        }
    }
}"""
ss = replace_once(ss, old_ss_row_menu_fn, "// v152: popup de fijado en Rapido eliminado.", "SettingsScreen.deleteSettingsRowMenu")

old_ss_custom_pb = """@Composable
private fun CustomPlaybackPreferencesRows() {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember(context) { app.done.dynamic.player.PlaybackUiPrefs.init(context) }
    val audioDecoder by app.done.dynamic.player.PlaybackUiPrefs.audioDecoderMode.collectAsStateWithLifecycle()
    val barPos by app.done.dynamic.player.PlaybackUiPrefs.liveBarPosition.collectAsStateWithLifecycle()
    val liveZoom by app.done.dynamic.player.PlaybackUiPrefs.liveZoomMode.collectAsStateWithLifecycle()
    val vodZoom by app.done.dynamic.player.PlaybackUiPrefs.vodZoomMode.collectAsStateWithLifecycle()
    val seriesZoom by app.done.dynamic.player.PlaybackUiPrefs.seriesZoomMode.collectAsStateWithLifecycle()
    val endCardOn by app.done.dynamic.player.PlaybackUiPrefs.endCardEnabled.collectAsStateWithLifecycle()
    val endCardSecs by app.done.dynamic.player.PlaybackUiPrefs.endCardSeconds.collectAsStateWithLifecycle()
    val epLayout by app.done.dynamic.player.PlaybackUiPrefs.episodeLayoutMode.collectAsStateWithLifecycle()

    StageSettingsHeading("Reproductor", 8, first = true)"""

new_ss_custom_pb = """@Composable
private fun CustomPlaybackPreferencesRows(settingsVm: SettingsViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember(context) { app.done.dynamic.player.PlaybackUiPrefs.init(context) }
    val audioDecoder by app.done.dynamic.player.PlaybackUiPrefs.audioDecoderMode.collectAsStateWithLifecycle()
    val barPos by app.done.dynamic.player.PlaybackUiPrefs.liveBarPosition.collectAsStateWithLifecycle()
    val liveZoom by app.done.dynamic.player.PlaybackUiPrefs.liveZoomMode.collectAsStateWithLifecycle()
    val vodZoom by app.done.dynamic.player.PlaybackUiPrefs.vodZoomMode.collectAsStateWithLifecycle()
    val seriesZoom by app.done.dynamic.player.PlaybackUiPrefs.seriesZoomMode.collectAsStateWithLifecycle()
    val endCardOn by app.done.dynamic.player.PlaybackUiPrefs.endCardEnabled.collectAsStateWithLifecycle()
    val endCardSecs by app.done.dynamic.player.PlaybackUiPrefs.endCardSeconds.collectAsStateWithLifecycle()
    val directTune by settingsVm.directTune.collectAsStateWithLifecycle()

    StageSettingsHeading("Reproductor", 8, first = true)"""
ss = replace_once(ss, old_ss_custom_pb, new_ss_custom_pb, "SettingsScreen.CustomPlaybackHeader")

old_ss_ep_row = """    StageSettingRow(
        icon = DOneIcon.LIST_GRID,
        title = "Vista de episodios en Series",
        desc = "Elige cómo se muestran los capítulos en todas las series: Lista, Grilla o Carrusel.",
        value = SettingValue.Segmented(
            listOf("Lista", "Grilla", "Carrusel"),
            epLayout.ordinal,
        ),
        onClick = {
            val next = epLayout.next()
            app.done.dynamic.player.PlaybackUiPrefs.setEpisodeLayoutMode(context, next)
            app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "EPISODE_LAYOUT=${next.key}")
        },
        onStep = { d ->
            val vals = app.done.dynamic.player.EpisodeLayoutMode.entries
            val next = vals[(epLayout.ordinal + d).mod(vals.size)]
            app.done.dynamic.player.PlaybackUiPrefs.setEpisodeLayoutMode(context, next)
            app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "EPISODE_LAYOUT=${next.key}")
        },
    )
}"""

new_ss_ep_row = """    StageSettingRow(
        icon = DOneIcon.LIVE_TV,
        title = stringResource(R.string.settings_channel_numbers),
        desc = stringResource(R.string.settings_channel_numbers_description),
        value = SettingValue.Switch(directTune),
        onClick = { settingsVm.setDirectTune(!directTune) },
    )
}"""
ss = replace_once(ss, old_ss_ep_row, new_ss_ep_row, "SettingsScreen.replaceEpisodeRowWithChannelNumbers")

old_ss_safe_ep = """    val showFocusedPosterTitle by app.done.dynamic.player.PlaybackUiPrefs.showFocusedPosterTitle.collectAsStateWithLifecycle()
    val epLayout by app.done.dynamic.player.PlaybackUiPrefs.episodeLayoutMode.collectAsStateWithLifecycle()

    StageSettingsHeading("Pósters y encuadre", 4, first = false)"""
new_ss_safe_ep = """    val showFocusedPosterTitle by app.done.dynamic.player.PlaybackUiPrefs.showFocusedPosterTitle.collectAsStateWithLifecycle()

    StageSettingsHeading("Pósters y encuadre", 3, first = false)"""
ss = replace_once(ss, old_ss_safe_ep, new_ss_safe_ep, "SettingsScreen.safeAreaHeader")

old_ss_safe_ep_row = """    StageSettingRow(
        icon = DOneIcon.LIST_GRID,
        title = "Vista de episodios en Series",
        desc = "Elige cómo se muestran los capítulos en todas las series: Lista, Grilla o Carrusel.",
        value = SettingValue.Segmented(
            listOf("Lista", "Grilla", "Carrusel"),
            epLayout.ordinal,
        ),
        onClick = {
            val next = epLayout.next()
            app.done.dynamic.player.PlaybackUiPrefs.setEpisodeLayoutMode(context, next)
            app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "EPISODE_LAYOUT=${next.key}")
        },
        onStep = { d ->
            val vals = app.done.dynamic.player.EpisodeLayoutMode.entries
            val next = vals[(epLayout.ordinal + d).mod(vals.size)]
            app.done.dynamic.player.PlaybackUiPrefs.setEpisodeLayoutMode(context, next)
            app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "EPISODE_LAYOUT=${next.key}")
        },
    )
"""
ss = replace_once(ss, old_ss_safe_ep_row, "", "SettingsScreen.safeAreaRemoveEpisodeRow")
ss_path.write_text(ss, encoding="utf-8")

# ------------------------------------------------------------------------------
# 4. VideoPlayerSettingsScreen.kt: quitar Vista previa muerta, quitar SettingsRowMenu
#    / onLongClick, limpiar scaleMpv y SubEdit.SIZE_MPV en SubtitleStylePage
# ------------------------------------------------------------------------------
vp_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/VideoPlayerSettingsScreen.kt"
vp = vp_path.read_text(encoding="utf-8")

old_vp_count = """        2 + (if (livePreview) 2 else 0),"""
new_vp_count = """        0,"""
vp = replace_once(vp, old_vp_count, new_vp_count, "VP.liveCountZero")

old_vp_live = """                    SECTION_LIVE -> {
        KeyedSettingRow(
            quickKey = "vp_channel_numbers",
            icon = DOneIcon.LIVE_TV,
            title = stringResource(R.string.settings_channel_numbers),
            desc = stringResource(R.string.settings_channel_numbers_description),
            value = SettingValue.Switch(directTune),
            onClick = { vm.setDirectTune(!directTune) },
        )
        KeyedSettingRow(
            quickKey = "vp_live_preview",
            icon = DOneIcon.LIVE_TV,
            title = stringResource(R.string.settings_quick_live_preview),
            desc = stringResource(R.string.settings_live_preview_description),
            value = SettingValue.Switch(livePreview),
            modifier = Modifier.focusRequester(dialogRowFocus.getValue(Dialog.LIVE_PREVIEW_PANEL)),
            onClick = toggleLivePreview,
        )
        if (livePreview) {
            KeyedSettingRow(
                quickKey = "vp_preview_audio",
                icon = DOneIcon.AUDIO,
                title = stringResource(R.string.settings_preview_audio),
                desc = stringResource(R.string.settings_preview_audio_description),
                value = SettingValue.Switch(previewAudio),
                onClick = { vm.setLivePreviewAudio(!previewAudio) },
            )
            KeyedSettingRow(
                quickKey = "vp_preview_on_ok",
                icon = DOneIcon.LIVE_TV,
                title = stringResource(R.string.settings_preview_on_ok),
                desc = stringResource(R.string.settings_preview_on_ok_description),
                value = SettingValue.Opens(previewOnOkChip(guidePreviewOnOk, livePreviewOnOk)),
                modifier = Modifier.focusRequester(dialogRowFocus.getValue(Dialog.PREVIEW_ON_OK)),
                onClick = { savedScroll = scrollState.value; dialog = Dialog.PREVIEW_ON_OK },
            )
        }
                    }"""

new_vp_live = """                    SECTION_LIVE -> {
        // v152: Vista previa en vivo muerta eliminada; Numeros de canal se movio a Reproductor.
                    }"""
vp = replace_once(vp, old_vp_live, new_vp_live, "VP.clearDeadLiveSection")

old_vp_menu = """    menuKey?.let { key ->
        val ref = VIDEO_QUICK_ROWS.first { it.key == key }
        val at = quickPinned.indexOf(key)
        // Order belongs to the Quick list, which is not on screen here — so this menu only says
        // whether the row is pinned.
        app.done.dynamic.features.shell.components.SettingsRowMenu(
            title = stringResource(ref.titleRes),
            pinned = at >= 0,
            canMoveUp = false,
            canMoveDown = false,
            onPinToggle = {
                vm.setQuickPinnedKeys(if (at >= 0) quickPinned - key else quickPinned + key)
            },
            onMoveUp = {},
            onMoveDown = {},
            onDismiss = { menuReturnKey = key; menuKey = null },
        )
    }"""
vp = replace_once(vp, old_vp_menu, "    // v152: menu muerto 'Fijar en Rapido' eliminado.", "VP.removeSettingsRowMenu")

old_vp_keyed = """    StageSettingRow(
        icon = icon,
        title = words.title,
        desc = words.line,
        value = value,
        onClick = onClick,
        onLongClick = pin?.let { p -> { p.onHold(quickKey!!) } },
        onStep = onStep,
        help = settingHelp(key, words.title, desc, value, choices, chosen, recommended, pinnable = pin != null),
        pinned = pin != null && quickKey in pin.pinned,
        modifier = modifier.then(if (pin != null && pin.focusKey == quickKey) Modifier.focusRequester(pin.focusRequester) else Modifier),
    )"""
new_vp_keyed = """    StageSettingRow(
        icon = icon,
        title = words.title,
        desc = words.line,
        value = value,
        onClick = onClick,
        onLongClick = null,
        onStep = onStep,
        help = settingHelp(key, words.title, desc, value, choices, chosen, recommended, pinnable = false),
        pinned = false,
        modifier = modifier.then(if (pin != null && pin.focusKey == quickKey) Modifier.focusRequester(pin.focusRequester) else Modifier),
    )"""
vp = replace_once(vp, old_vp_keyed, new_vp_keyed, "VP.disableLongClickPin")

old_vp_sub_mpv1 = """    val scaleExo by vm.subtitleScaleExo.collectAsStateWithLifecycle()
    val scaleMpv by vm.subtitleScaleMpv.collectAsStateWithLifecycle()"""
new_vp_sub_mpv1 = """    val scaleExo by vm.subtitleScaleExo.collectAsStateWithLifecycle()"""
vp = replace_once(vp, old_vp_sub_mpv1, new_vp_sub_mpv1, "VP.removeScaleMpvState")

old_vp_sub_mpv2 = """                    vm.setSubtitleScaleExo(SubtitleStyle.SCALE_DEFAULT)
                    vm.setSubtitleScaleMpv(SubtitleStyle.SCALE_DEFAULT)"""
new_vp_sub_mpv2 = """                    vm.setSubtitleScaleExo(SubtitleStyle.SCALE_DEFAULT)"""
vp = replace_once(vp, old_vp_sub_mpv2, new_vp_sub_mpv2, "VP.removeScaleMpvReset")

old_vp_sub_mpv3 = """            SubEdit.SIZE_EXO, SubEdit.SIZE_MPV -> {
                PickerDialog(
                    title = stringResource(R.string.settings_subtitle_size),
                    options = sizes,
                    selected = nearestSubSize(scaleExo).first.toString(),
                    onSelect = { v ->
                        val f = v.toFloat()
                        vm.setSubtitleScaleExo(f)
                        vm.setSubtitleScaleMpv(f)
                        close()
                    },
                    onDismiss = close,
                )
            }"""
new_vp_sub_mpv3 = """            SubEdit.SIZE_EXO -> {
                PickerDialog(
                    title = stringResource(R.string.settings_subtitle_size),
                    options = sizes,
                    selected = nearestSubSize(scaleExo).first.toString(),
                    onSelect = { v ->
                        vm.setSubtitleScaleExo(v.toFloat())
                        close()
                    },
                    onDismiss = close,
                )
            }"""
vp = replace_once(vp, old_vp_sub_mpv3, new_vp_sub_mpv3, "VP.removeScaleMpvPicker")

old_vp_sub_enum = """private enum class SubEdit { SIZE_EXO, SIZE_MPV, FONT, COLOR, POSITION, BACKGROUND }"""
new_vp_sub_enum = """private enum class SubEdit { SIZE_EXO, FONT, COLOR, POSITION, BACKGROUND }"""
vp = replace_once(vp, old_vp_sub_enum, new_vp_sub_enum, "VP.removeSubEditMpv")

vp_path.write_text(vp, encoding="utf-8")

# ------------------------------------------------------------------------------
# 5. ManageSourcesScreen.kt: sin recuadros en CenterStatus/botones + podar Info y Limpiar nombres
# ------------------------------------------------------------------------------
ms_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/ManageSourcesScreen.kt"
ms = ms_path.read_text(encoding="utf-8")

old_ms_failed = """                is SettingsViewModel.ImportState.Failed -> CenterStatus {
                    val btnShape = RoundedCornerShape(999.mpx)
                    Text(stringResource(R.string.settings_sources_import_failed), style = stageText(34, 800), color = Color.White)
                    Spacer(Modifier.height(12.mpx))
                    Text(s.failure.displayText(), style = stageText(18, 400), color = StageColors.Muted)
                    Spacer(Modifier.height(30.mpx))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.mpx)) {
                        StageSurface(
                            onClick = { showAdd = false; vm.resetImport() },
                            radius = 999.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.16f), btnShape),
                            contentAlignment = Alignment.Center,
                        ) { focused ->
                            Text(
                                stringResource(R.string.common_back),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else StageColors.Muted,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                        StageSurface(
                            onClick = { vm.resetImport() },
                            radius = 999.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.24f), btnShape),
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.focusRequester(errorFocus),
                        ) { focused ->
                            Text(
                                stringResource(R.string.settings_sources_try_again),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else stageAccent.accent,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                    }
                }"""

new_ms_failed = """                is SettingsViewModel.ImportState.Failed -> CenterStatus {
                    Text(stringResource(R.string.settings_sources_import_failed), style = stageText(34, 800), color = Color.White)
                    Spacer(Modifier.height(12.mpx))
                    Text(s.failure.displayText(), style = stageText(18, 400), color = StageColors.Muted)
                    Spacer(Modifier.height(30.mpx))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.mpx)) {
                        StageSurface(
                            onClick = { showAdd = false; vm.resetImport() },
                            radius = 12.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            contentAlignment = Alignment.Center,
                        ) { focused ->
                            Text(
                                stringResource(R.string.common_back),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else StageColors.Muted,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                        StageSurface(
                            onClick = { vm.resetImport() },
                            radius = 12.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.focusRequester(errorFocus),
                        ) { focused ->
                            Text(
                                stringResource(R.string.settings_sources_try_again),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else stageAccent.accent,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                    }
                }"""
ms = replace_once(ms, old_ms_failed, new_ms_failed, "ManageSources.failedNoBorder")

old_ms_add_tool = """                    app.done.dynamic.ui.stage.StageTool(
                        stringResource(R.string.settings_sources_add), onClick = { showAdd = true },
                        icon = app.done.dynamic.ui.components.DOneIcon.ADD, boxed = true,
                        modifier = Modifier.focusRequester(addFocus),
                    )"""
new_ms_add_tool = """                    app.done.dynamic.ui.stage.StageTool(
                        stringResource(R.string.settings_sources_add), onClick = { showAdd = true },
                        icon = app.done.dynamic.ui.components.DOneIcon.ADD, boxed = false,
                        modifier = Modifier.focusRequester(addFocus),
                    )"""
ms = replace_once(ms, old_ms_add_tool, new_ms_add_tool, "ManageSources.addToolUnboxed")

old_ms_actions = """        StageAction(DOneIcon.PENCIL, stringResource(R.string.settings_sources_edit), onEdit),
        // "Info", not "Test": the expensive measurement lives behind Re-test inside the popup.
        StageAction(DOneIcon.INFO, stringResource(R.string.settings_sources_info), onTest),
        StageAction(DOneIcon.SPARKLE, stringResource(R.string.settings_sources_clean_names), onCleanNames),
        StageAction(DOneIcon.TRASH, stringResource(R.string.settings_sources_delete), onDelete, danger = true),"""
new_ms_actions = """        StageAction(DOneIcon.PENCIL, stringResource(R.string.settings_sources_edit), onEdit),
        StageAction(DOneIcon.TRASH, stringResource(R.string.settings_sources_delete), onDelete, danger = true),"""
ms = replace_once(ms, old_ms_actions, new_ms_actions, "ManageSources.pruneInfoAndCleanNames")

old_ms_center = """private fun CenterStatus(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val cardShape = RoundedCornerShape(22.mpx)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 920.mpx)
                .background(Color.Black, cardShape)
                .border(1.mpx, Color.White.copy(alpha = 0.14f), cardShape)
                .padding(horizontal = 52.mpx, vertical = 42.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}"""
new_ms_center = """private fun CenterStatus(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 920.mpx)
                .padding(horizontal = 52.mpx, vertical = 42.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}"""
ms = replace_once(ms, old_ms_center, new_ms_center, "ManageSources.centerStatusNoBox")
ms_path.write_text(ms, encoding="utf-8")

# ------------------------------------------------------------------------------
# 6. EpgSourceForm.kt & EpgSourcesScreen.kt: solo Nombre + URL del EPG, sin logos EPG
# ------------------------------------------------------------------------------
epg_form_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/EpgSourceForm.kt"
epg_form_path.write_text("""package app.done.dynamic.features.settings

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.core.epg.EpgSource
import app.done.dynamic.core.settings.EpgRefresh
import app.done.dynamic.ui.components.DOneIcon

@Composable
internal fun EpgSourceForm(
    initial: EpgSource?,
    initialAutoRefresh: EpgRefresh,
    initialUseLogos: Boolean,
    loadPlaylistOptions: suspend () -> List<EpgSourcesViewModel.PlaylistEpg>,
    onSave: (name: String, url: String, userAgent: String?, autoRefresh: EpgRefresh, useLogos: Boolean) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { firstFocus.requestFocus() } }
    val scrollState = rememberScrollState()
    val submitFocus = remember { FocusRequester() }

    val parent = stringResource(R.string.settings_epg_sources_title)
    val fieldHelp = stringResource(R.string.settings_form_field_help)
    val submitLabel = stringResource(if (initial == null) R.string.settings_epg_sources_add_sync else R.string.settings_epg_sources_save_sync)
    val submitButton: @Composable () -> Unit = {
        if (url.isNotBlank()) {
            StageActionColumn(
                listOf(StageAction(DOneIcon.DOWNLOADS, submitLabel, { onSave(name, url, null, EpgRefresh.OFF, false) })),
                back = null,
                first = submitFocus,
            )
        }
    }
    val toSubmit = Modifier.focusProperties { right = submitFocus }
    val submitHint = if (url.isNotBlank()) "▶" to submitLabel else null

    StageFullPage(
        parents = listOf(parent),
        title = stringResource(if (initial == null) R.string.content_epg_add else R.string.settings_epg_sources_edit),
        count = "",
        onBack = onCancel,
        modifier = modifier,
        scroll = scrollState,
        rowsFocus = firstFocus,
        settingsRoot = false,
    ) {
        val nameLabel = stringResource(R.string.settings_epg_sources_name)
        StageFieldRow(
            DOneIcon.PENCIL, nameLabel, name, { name = it },
            help = SettingHelp(nameLabel, stringResource(R.string.settings_help_epg_name) + " " + fieldHelp, extra = submitButton),
            placeholder = stringResource(R.string.settings_epg_sources_name_hint), backLabel = parent, submitHint = submitHint, modifier = toSubmit,
        )
        val urlLabel = stringResource(R.string.settings_epg_sources_url)
        StageFieldRow(
            DOneIcon.PENCIL, urlLabel, url, { url = it },
            help = SettingHelp(urlLabel, fieldHelp, extra = submitButton),
            placeholder = stringResource(R.string.settings_epg_sources_url_hint), keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
            backLabel = parent, submitHint = submitHint, modifier = toSubmit,
        )
    }
}
""", encoding="utf-8")

epg_scr_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/EpgSourcesScreen.kt"
epg_scr = epg_scr_path.read_text(encoding="utf-8")

old_epg_save = """            initialUseLogos = editing?.let { it.id in useLogosIds } ?: false,
            loadPlaylistOptions = { vm.playlistEpgOptions() },
            onSave = { name, url, ua, autoRefresh, useLogos ->
                val e = editing
                if (e == null) vm.add(name, url, ua, autoRefresh, useLogos)
                else { vm.update(e, name, url, ua); vm.setAutoRefresh(e, autoRefresh); vm.setUseLogos(e, useLogos) }
                adding = false; editing = null
            },"""
new_epg_save = """            initialUseLogos = false,
            loadPlaylistOptions = { emptyList() },
            onSave = { name, url, ua, autoRefresh, _ ->
                val e = editing
                if (e == null) vm.add(name, url, ua, autoRefresh, false)
                else { vm.update(e, name, url, ua); vm.setAutoRefresh(e, autoRefresh); vm.setUseLogos(e, false) }
                adding = false; editing = null
            },"""
epg_scr = replace_once(epg_scr, old_epg_save, new_epg_save, "EpgSourcesScreen.forceNoLogos")

old_epg_add_tool = """            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.content_epg_add), onClick = { adding = true },
                icon = DOneIcon.ADD, boxed = true, modifier = Modifier.focusRequester(addFocus),
            )"""
new_epg_add_tool = """            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.content_epg_add), onClick = { adding = true },
                icon = DOneIcon.ADD, boxed = false, modifier = Modifier.focusRequester(addFocus),
            )"""
epg_scr = replace_once(epg_scr, old_epg_add_tool, new_epg_add_tool, "EpgSourcesScreen.addToolUnboxed")
epg_scr_path.write_text(epg_scr, encoding="utf-8")

# ------------------------------------------------------------------------------
# 7. CustomizeScreen.kt & CustomizeItemsScreen.kt: breadcrumb Listas y fuentes,
#    pestanas subrayadas esmeralda estilo Radio, herramientas sin recuadro, sin spacedBy
# ------------------------------------------------------------------------------
cust_path = ROOT / "app/src/main/java/app/done/dynamic/features/customize/CustomizeScreen.kt"
cust = cust_path.read_text(encoding="utf-8")

old_cust_toolbar = """    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_content_metadata)),
        title = stringResource(R.string.settings_customize_title),
        count = "",
        onBack = onBack,
        modifier = modifier,
        handleBack = false,
        toolbar = {
            app.done.dynamic.ui.stage.StageSegmented(
                options = listOf(stringResource(R.string.settings_live_tv), stringResource(R.string.settings_movies), stringResource(R.string.settings_series)),
                selected = when (section) { MediaType.LIVE -> 0; MediaType.MOVIE -> 1; else -> 2 },
                onSelect = { vm.selectSection(listOf(MediaType.LIVE, MediaType.MOVIE, MediaType.SERIES)[it]) },
                modifier = Modifier.focusRequester(firstFocus),
            )
            Spacer(Modifier.weight(1f))
            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.settings_customize_sort_button, stringResource(if (currentSort == SettingsRepository.SortMode.PLAYLIST) R.string.content_provider else R.string.settings_sort_alpha)),
                onClick = { dialogReturn = sortFocus; showSortPicker = true },
                icon = DOneIcon.SORT, boxed = true, modifier = Modifier.focusRequester(sortFocus),
            )
            app.done.dynamic.ui.stage.StageTool(
                stringResource(
                    R.string.settings_customize_filter_button,
                    stringResource(
                        when (visibilityFilter) {
                            CustomizeVisibilityFilter.ALL -> R.string.settings_customize_filter_all
                            CustomizeVisibilityFilter.VISIBLE -> R.string.settings_customize_filter_visible
                            CustomizeVisibilityFilter.HIDDEN -> R.string.settings_customize_filter_hidden
                        },
                    ),
                ),
                onClick = { dialogReturn = filterFocus; showFilterPicker = true },
                icon = DOneIcon.EYE_OFF, boxed = true, modifier = Modifier.focusRequester(filterFocus),
            )
            // ＋ New category: an empty combined category; items are moved into it from the
            // browse context menus or a category's items.
            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.settings_customize_new_category),
                onClick = { dialogReturn = newCatPillFocus; creatingCategory = true },
                boxed = true, modifier = Modifier.focusRequester(newCatPillFocus),
            )
            app.done.dynamic.ui.stage.StageTool(
                null, onClick = { dialogReturn = moreFocus; showMoreMenu = true },
                icon = DOneIcon.MORE, boxed = true, modifier = Modifier.focusRequester(moreFocus),
            )
        },"""

new_cust_toolbar = """    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_sources)),
        title = stringResource(R.string.settings_customize_title),
        count = "",
        onBack = onBack,
        modifier = modifier,
        handleBack = false,
        toolbar = {
            val sectionTabs = listOf(
                MediaType.LIVE to stringResource(R.string.settings_live_tv),
                MediaType.MOVIE to stringResource(R.string.settings_movies),
                MediaType.SERIES to stringResource(R.string.settings_series),
            )
            androidx.compose.foundation.layout.Row(
                horizontalArrangement = Arrangement.spacedBy(24.mpx),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                sectionTabs.forEachIndexed { idx, (type, tabLabel) ->
                    CustomizeUnderlineTab(
                        label = tabLabel,
                        active = section == type,
                        onClick = { vm.selectSection(type) },
                        modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.settings_customize_sort_button, stringResource(if (currentSort == SettingsRepository.SortMode.PLAYLIST) R.string.content_provider else R.string.settings_sort_alpha)),
                onClick = { dialogReturn = sortFocus; showSortPicker = true },
                icon = DOneIcon.SORT, boxed = false, modifier = Modifier.focusRequester(sortFocus),
            )
            app.done.dynamic.ui.stage.StageTool(
                stringResource(
                    R.string.settings_customize_filter_button,
                    stringResource(
                        when (visibilityFilter) {
                            CustomizeVisibilityFilter.ALL -> R.string.settings_customize_filter_all
                            CustomizeVisibilityFilter.VISIBLE -> R.string.settings_customize_filter_visible
                            CustomizeVisibilityFilter.HIDDEN -> R.string.settings_customize_filter_hidden
                        },
                    ),
                ),
                onClick = { dialogReturn = filterFocus; showFilterPicker = true },
                icon = DOneIcon.EYE_OFF, boxed = false, modifier = Modifier.focusRequester(filterFocus),
            )
            // ＋ New category: an empty combined category; items are moved into it from the
            // browse context menus or a category's items.
            app.done.dynamic.ui.stage.StageTool(
                stringResource(R.string.settings_customize_new_category),
                onClick = { dialogReturn = newCatPillFocus; creatingCategory = true },
                boxed = false, modifier = Modifier.focusRequester(newCatPillFocus),
            )
            app.done.dynamic.ui.stage.StageTool(
                null, onClick = { dialogReturn = moreFocus; showMoreMenu = true },
                icon = DOneIcon.MORE, boxed = false, modifier = Modifier.focusRequester(moreFocus),
            )
        },"""
cust = replace_once(cust, old_cust_toolbar, new_cust_toolbar, "CustomizeScreen.breadcrumbAndTabs")

old_cust_spacing = """                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.mpx),"""
new_cust_spacing = """                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(0.mpx),"""
cust = replace_once(cust, old_cust_spacing, new_cust_spacing, "CustomizeScreen.removeRowSpacing")

cust += """

/** Borderless Radio-style underlined tab for Customize sections (Live TV / Movies / Series). */
@Composable
private fun CustomizeUnderlineTab(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val accent = app.done.dynamic.ui.theme.stageAccent.accent
    val lineColor = when {
        focused -> accent
        active -> accent.copy(alpha = 0.55f)
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    Column(
        modifier = modifier
            .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 6.mpx),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = app.done.dynamic.ui.theme.stageText(19, if (active || focused) 700 else 500),
            color = when {
                focused -> androidx.compose.ui.graphics.Color.White
                active -> accent
                else -> app.done.dynamic.ui.theme.StageColors.Muted
            },
            maxLines = 1,
        )
        Spacer(Modifier.height(6.mpx))
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(2.5.mpx)
                .background(lineColor, androidx.compose.foundation.shape.RoundedCornerShape(999.mpx)),
        )
    }
}
"""
cust_extra_imports = """import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
"""
cust = replace_once(cust, "import androidx.compose.foundation.layout.Arrangement\n", "import androidx.compose.foundation.layout.Arrangement\n" + cust_extra_imports, "CustomizeScreen.imports")
cust_path.write_text(cust, encoding="utf-8")

cis_path = ROOT / "app/src/main/java/app/done/dynamic/features/customize/CustomizeItemsScreen.kt"
cis = cis_path.read_text(encoding="utf-8")
cis = replace_once(cis, "icon = DOneIcon.PENCIL, boxed = true, modifier = Modifier.focusRequester(renameItemsFocus),", "icon = DOneIcon.PENCIL, boxed = false, modifier = Modifier.focusRequester(renameItemsFocus),", "CustomizeItems.tool1")
cis = replace_once(cis, "icon = DOneIcon.SPARKLE, boxed = true, modifier = Modifier.focusRequester(autoCleanupFocus),", "icon = DOneIcon.SPARKLE, boxed = false, modifier = Modifier.focusRequester(autoCleanupFocus),", "CustomizeItems.tool2")
cis = replace_once(cis, "icon = DOneIcon.EYE_OFF, boxed = true,", "icon = DOneIcon.EYE_OFF, boxed = false,", "CustomizeItems.tool3")
cis = replace_once(cis, "verticalArrangement = Arrangement.spacedBy(6.mpx),", "verticalArrangement = Arrangement.spacedBy(0.mpx),", "CustomizeItems.spacing")
cis_path.write_text(cis, encoding="utf-8")

# ------------------------------------------------------------------------------
# 8. LanguageSettingsScreen.kt: eliminar por completo TranslateBlock y el QR externo
# ------------------------------------------------------------------------------
lang_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/LanguageSettingsScreen.kt"
lang = lang_path.read_text(encoding="utf-8")

old_lang_use = """    val translate: @Composable () -> Unit = { TranslateBlock() }
    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_app)),
        title = stringResource(R.string.settings_language),
        count = pluralStringResource(R.plurals.more_about_languages, rows.size, rows.size),
        onBack = onBack,
        modifier = modifier,
        rowsFocus = rowsFocus,
    ) {
        val systemLabel = stringResource(R.string.settings_language_system_default)
        LanguageStageRow(
            icon = DOneIcon.CHECK,
            title = systemLabel,
            line = stringResource(R.string.settings_language_system_default_description),
            coverage = null,
            selected = currentTag.isEmpty(),
            help = SettingHelp(systemLabel, stringResource(R.string.settings_language_system_help, systemName), hints = hints, extra = translate),
            onClick = { viewModel.setLocale(SupportedLocales.SYSTEM_DEFAULT_TAG) },
            modifier = if (currentTag.isEmpty()) Modifier.focusRequester(selectedFocus) else Modifier,
        )
        rows.forEach { locale ->
            val selected = locale.languageTag == currentTag
            LanguageStageRow(
                icon = DOneIcon.LANGUAGE,
                title = locale.endonym,
                line = locale.englishName,
                coverage = coverageBadgePercent(locale),
                selected = selected,
                help = SettingHelp(locale.endonym, stringResource(R.string.settings_language_pick_help, locale.endonym), hints = hints, extra = translate),
                onClick = { viewModel.setLocale(locale.languageTag) },
                modifier = if (selected) Modifier.focusRequester(selectedFocus) else Modifier,
            )
        }
    }"""

new_lang_use = """    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_app)),
        title = stringResource(R.string.settings_language),
        count = pluralStringResource(R.plurals.more_about_languages, rows.size, rows.size),
        onBack = onBack,
        modifier = modifier,
        rowsFocus = rowsFocus,
    ) {
        val systemLabel = stringResource(R.string.settings_language_system_default)
        LanguageStageRow(
            icon = DOneIcon.CHECK,
            title = systemLabel,
            line = stringResource(R.string.settings_language_system_default_description),
            coverage = null,
            selected = currentTag.isEmpty(),
            help = SettingHelp(systemLabel, stringResource(R.string.settings_language_system_help, systemName), hints = hints),
            onClick = { viewModel.setLocale(SupportedLocales.SYSTEM_DEFAULT_TAG) },
            modifier = if (currentTag.isEmpty()) Modifier.focusRequester(selectedFocus) else Modifier,
        )
        rows.forEach { locale ->
            val selected = locale.languageTag == currentTag
            LanguageStageRow(
                icon = DOneIcon.LANGUAGE,
                title = locale.endonym,
                line = locale.englishName,
                coverage = coverageBadgePercent(locale),
                selected = selected,
                help = SettingHelp(locale.endonym, stringResource(R.string.settings_language_pick_help, locale.endonym), hints = hints),
                onClick = { viewModel.setLocale(locale.languageTag) },
                modifier = if (selected) Modifier.focusRequester(selectedFocus) else Modifier,
            )
        }
    }"""
lang = replace_once(lang, old_lang_use, new_lang_use, "LanguageSettings.removeTranslateExtra")

old_lang_block = """/** The panel's HELP TRANSLATE block: QR and link to the project, then the request note. */
@Composable
private fun TranslateBlock() {
    val url = SupportedLocales.CONTRIBUTION_PROJECT_URL
    val qr = remember(url) { CompanionLink.renderQr(url) }
    Box(Modifier.padding(top = 22.mpx, bottom = 16.mpx).fillMaxWidth().height(1.mpx).background(StageColors.Ink.copy(alpha = 0.1f)))
    SettingPanelHeading(stringResource(R.string.settings_language_help_translate))
    Row(horizontalArrangement = Arrangement.spacedBy(20.mpx), verticalAlignment = Alignment.CenterVertically) {
        if (qr != null) {
            Box(
                Modifier.size(150.mpx).clip(RoundedCornerShape(16.mpx)).background(Color.White).padding(8.mpx),
            ) {
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = stringResource(R.string.settings_language_contribution_qr_description),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_language_contribution_description), style = stageText(16, 500), color = StageColors.Muted)
            Text(url.removePrefix("https://"), style = stageText(18, 700), color = StageColors.Text, modifier = Modifier.padding(top = 4.mpx))
        }
    }
    Text(
        stringResource(R.string.settings_language_request_workflow),
        style = stageText(15, 500), color = StageColors.Muted,
        modifier = Modifier.padding(top = 14.mpx),
    )
}"""
lang = replace_once(lang, old_lang_block, "// v152: bloque QR externo de traduccion eliminado.", "LanguageSettings.deleteTranslateBlock")
lang = lang.replace("import app.done.dynamic.core.companion.CompanionLink\n", "")
lang = lang.replace("import androidx.compose.ui.graphics.asImageBitmap\n", "")
lang = lang.replace("import androidx.compose.foundation.Image\n", "")
lang_path.write_text(lang, encoding="utf-8")

# ------------------------------------------------------------------------------
# 9. StartupSettingsDialogs.kt: reducir Inicio de app a 4 modos claros
# ------------------------------------------------------------------------------
st_dlg_path = ROOT / "app/src/main/java/app/done/dynamic/features/shell/components/StartupSettingsDialogs.kt"
st_dlg = st_dlg_path.read_text(encoding="utf-8")

old_st_dlg = """internal fun StartupDialogHost(settingsVm: SettingsViewModel, startupMode: app.done.dynamic.core.settings.StartupMode, onClose: () -> Unit, onPickChannel: () -> Unit) {
    app.done.dynamic.features.settings.PickerDialog(
        title = stringResource(R.string.settings_app_startup_dialog),
        options = app.done.dynamic.core.settings.StartupMode.entries.map { it.name to startupLabel(it) },
        selected = startupMode.name,"""

new_st_dlg = """internal fun StartupDialogHost(settingsVm: SettingsViewModel, startupMode: app.done.dynamic.core.settings.StartupMode, onClose: () -> Unit, onPickChannel: () -> Unit) {
    val allowedModes = listOf(
        app.done.dynamic.core.settings.StartupMode.HOME,
        app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL,
        app.done.dynamic.core.settings.StartupMode.FAVORITES,
        app.done.dynamic.core.settings.StartupMode.SPECIFIC_CHANNEL,
    )
    val effectiveSelected = when (startupMode) {
        app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL_GUIDE,
        app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL_LIVE,
        -> app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL
        else -> startupMode
    }
    app.done.dynamic.features.settings.PickerDialog(
        title = stringResource(R.string.settings_app_startup_dialog),
        options = allowedModes.map { it.name to startupLabel(it) },
        selected = effectiveSelected.name,"""
st_dlg = replace_once(st_dlg, old_st_dlg, new_st_dlg, "StartupSettingsDialogs.fourModes")
st_dlg_path.write_text(st_dlg, encoding="utf-8")

# ------------------------------------------------------------------------------
# 10. SettingsLockRows.kt: eliminar fila "Bloquear cambios de menu"
# ------------------------------------------------------------------------------
lock_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/lock/SettingsLockRows.kt"
lock = lock_path.read_text(encoding="utf-8")

old_lock_root = """        RootRow(
            "settings_lock_menus", TileTone.SECONDARY, DOneIcon.LOCK,
            title = stringResource(R.string.settings_lock_menus), desc = stringResource(R.string.settings_lock_menus_description),
            chip = stringResource(if (lock.lockMenus) R.string.common_on else R.string.common_off),
            chipTone = if (lock.lockMenus) TileTone.PRIMARY else TileTone.SECONDARY,
            onClick = { vm.setLockMenus(!lock.lockMenus) },
        ).takeIf { lock.on },"""
lock = replace_once(lock, old_lock_root, "", "SettingsLockRows.removeLockMenusRow")

old_lock_search = """        SettingsSearchEntry(
            group, stringResource(R.string.settings_lock_menus), keywords, DOneIcon.LOCK, TileTone.SECONDARY,
            chip = stringResource(if (lock.lockMenus) R.string.common_on else R.string.common_off),
            chipTone = if (lock.lockMenus) TileTone.PRIMARY else TileTone.SECONDARY,
            showChevron = false,
        ) { vm.setLockMenus(!lock.lockMenus) }.takeIf { lock.on },"""
lock = replace_once(lock, old_lock_search, "", "SettingsLockRows.removeLockMenusSearch")
lock_path.write_text(lock, encoding="utf-8")

# ------------------------------------------------------------------------------
# 11. ChNavSettingsScreen.kt: corregir breadcrumb (Diseno -> Aplicacion),
#     evitar salto de ancho en fila 1 y filtrar acciones muertas del selector
# ------------------------------------------------------------------------------
chnav_path = ROOT / "app/src/main/java/app/done/dynamic/features/settings/ChNavSettingsScreen.kt"
chnav = chnav_path.read_text(encoding="utf-8")

old_chnav_crumb = """    val layout = stringResource(R.string.settings_group_layout)
    val pageHints = listOf(stringResource(R.string.common_ok) to stringResource(R.string.settings_key_change), back to layout)
    val about = stringResource(R.string.settings_remote_shortcuts_description)
    StageFullPage(
        parents = listOf(layout),"""

new_chnav_crumb = """    val appGroup = stringResource(R.string.settings_group_app)
    val pageHints = listOf(stringResource(R.string.common_ok) to stringResource(R.string.settings_key_change), back to appGroup)
    val about = stringResource(R.string.settings_remote_shortcuts_description)
    StageFullPage(
        parents = listOf(appGroup),"""
chnav = replace_once(chnav, old_chnav_crumb, new_chnav_crumb, "ChNavSettingsScreen.breadcrumbApp")

old_chnav_row1_help = """            help = settingHelp(null, onTitle, stringResource(R.string.settings_remote_shortcuts_enabled_description), onValue, pinnable = false).copy(
                extra = {
                    Text(howItWorks, style = stageText(15, 500), color = StageColors.Muted, modifier = Modifier.padding(top = 14.mpx))
                },
            ),"""
new_chnav_row1_help = """            help = settingHelp(null, onTitle, stringResource(R.string.settings_remote_shortcuts_enabled_description), onValue, pinnable = false),"""
chnav = replace_once(chnav, old_chnav_row1_help, new_chnav_row1_help, "ChNavSettingsScreen.row1NoExtraPanel")

old_chnav_actions = """        ChNavDialog.ACTION -> pendingBinding?.let { binding ->
            val actionOptions = RemoteShortcutAction.entries.map { it.name to remoteActionLabel(it) }
            PickerDialog(
                title = stringResource(R.string.settings_remote_shortcuts_choose_action),
                options = if (editingExisting) listOf(String() to stringResource(R.string.common_delete)) + actionOptions else actionOptions,
                selected = binding.action.name,
                searchable = true,
                leadingIcons = buildMap {
                    if (editingExisting) put(String(), DOneIcon.CLOSE)
                    RemoteShortcutAction.entries.forEach { put(it.name, remoteActionIcon(it)) }
                },"""

new_chnav_actions = """        ChNavDialog.ACTION -> pendingBinding?.let { binding ->
            val activeActions = RemoteShortcutAction.entries.filterNot {
                it == RemoteShortcutAction.OPEN_DOWNLOADS ||
                    it == RemoteShortcutAction.OPEN_PROFILE_SWITCHER ||
                    it == RemoteShortcutAction.FOCUS_NOW_PLAYING ||
                    it == RemoteShortcutAction.EXPAND_NOW_PLAYING ||
                    it == RemoteShortcutAction.ENTER_MINI_PLAYER ||
                    it == RemoteShortcutAction.RECORD_OR_DOWNLOAD
            }
            val actionOptions = activeActions.map { it.name to remoteActionLabel(it) }
            PickerDialog(
                title = stringResource(R.string.settings_remote_shortcuts_choose_action),
                options = if (editingExisting) listOf(String() to stringResource(R.string.common_delete)) + actionOptions else actionOptions,
                selected = binding.action.name,
                searchable = true,
                leadingIcons = buildMap {
                    if (editingExisting) put(String(), DOneIcon.CLOSE)
                    activeActions.forEach { put(it.name, remoteActionIcon(it)) }
                },"""
chnav = replace_once(chnav, old_chnav_actions, new_chnav_actions, "ChNavSettingsScreen.filterLiveActions")
chnav_path.write_text(chnav, encoding="utf-8")

# ------------------------------------------------------------------------------
# Verificaciones finales
# ------------------------------------------------------------------------------
assert "setOf(2, 6, 8, 11)" in mp_path.read_text(encoding="utf-8")
assert "Color(0xFF111318)" not in mp_path.read_text(encoding="utf-8")
assert ".stageGlass(20.mpx)" not in st_path.read_text(encoding="utf-8")
assert "SettingsRowMenu" not in ss_path.read_text(encoding="utf-8")
assert "SettingsRowMenu" not in vp_path.read_text(encoding="utf-8")
assert "SIZE_MPV" not in vp_path.read_text(encoding="utf-8")
assert "scaleMpv" not in vp_path.read_text(encoding="utf-8")
assert "TranslateBlock" not in lang_path.read_text(encoding="utf-8")
assert "renderQr" not in lang_path.read_text(encoding="utf-8")
assert "settings_sources_info" not in ms_path.read_text(encoding="utf-8")
assert "settings_sources_clean_names" not in ms_path.read_text(encoding="utf-8")
assert "settings_epg_sources_user_agent" not in epg_form_path.read_text(encoding="utf-8")
assert "settings_epg_sources_use_logos" not in epg_form_path.read_text(encoding="utf-8")
assert "settings_group_content_metadata" not in cust_path.read_text(encoding="utf-8")
assert "StageSegmented" not in cust_path.read_text(encoding="utf-8")
assert "settings_group_layout" not in chnav_path.read_text(encoding="utf-8")
assert "settings_lock_menus" not in lock_path.read_text(encoding="utf-8")
print("OK v152 proyecto: Configuracion estilo Radio (sin recuadros, 4 secciones) + poda completa aplicada.")

# ======================== BLOQUE v153 (proyecto) ========================

# ------------------------------------------------------------------------------
# 1. MovieViewModel.kt: 14 dias estrictos, ocultar si 0, auto-fallback a LiveKey.All
# ------------------------------------------------------------------------------
mvm_path = ROOT / "app/src/main/java/app/done/dynamic/features/movies/MovieViewModel.kt"
mvm = mvm_path.read_text(encoding="utf-8")

old_mvm_sel_recent = """    fun selectRecentlyAdded() {
        select(RECENT_14_DAYS_LIVE_KEY, remember = true)
    }"""
new_mvm_sel_recent = """    fun selectRecentlyAdded() {
        if (recent14dCount.value == 0) select(LiveKey.All, remember = true)
        else select(RECENT_14_DAYS_LIVE_KEY, remember = true)
    }"""
mvm = replace_once(mvm, old_mvm_sel_recent, new_mvm_sel_recent, "MovieViewModel.selectRecentlyAdded")

old_mvm_rail = """    val railItems: StateFlow<List<LiveRailItem>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(defaultRail)
            else combine(
                categoryDao.observe(c.sourceIds, MediaType.MOVIE),
                customize.observeVisible(c.profileId, MediaType.MOVIE),
                sortMode,
                profileDao.observeById(c.profileId),
            ) { cats, cust, sort, profile ->
                // The categories follow the sort chip too (A–Z by shown name, custom categories
                // included); a category the user moved keeps its place in either sort. Custom categories
                // ride the SAME customization keys, so renames/hides/reorders apply to them too.
                val folders = cats.railCategories(
                    cust,
                    kids = profile?.isKids == true,
                    alphabetical = true,
                )
                val multiSourceNames = c.sourceNames.takeIf { it.size > 1 }.orEmpty()
                val categoriesById = cats.associateBy { it.id }
                defaultRail + folders.map { e ->"""

new_mvm_rail = """    /** Strict 14-day recent count (null while loading, 0 when empty so we hide Recent & jump to All). */
    private val recent14dCount: StateFlow<Int?> = combine(ctx, hiddenCategoryIds, isKidsProfile, _listRefresh) { c, hidden, kids, _ ->
        Triple(c, hidden, kids)
    }.flatMapLatest { (c, hidden, kids) ->
        flow {
            val ids = c.sourceIds
            if (c.profileId < 0 || ids.isEmpty()) {
                emit(0)
                return@flow
            }
            val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val catNames = categoryNamesById.value
                val res = runCatching {
                    movieDao.pagingAllDateAdded(ids).load(
                        androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = if (kids) 300 else 120, placeholdersEnabled = false),
                    )
                }.getOrNull()
                val raw = (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
                val data = if (!kids) raw else raw.filter { m ->
                    if (m.categoryId != null && m.categoryId in hidden) return@filter false
                    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
                    app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                        ageRating = otv?.ageRating,
                        adult = otv?.adult == true,
                        genres = otv?.genre.orEmpty(),
                        categoryName = m.categoryId?.let { catNames[it] },
                    )
                }
                val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
                data.count { m ->
                    val ts = m.addedAt ?: return@count false
                    if (ts <= 0L) return@count false
                    val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                    sec >= cutoffSec
                }
            }
            emit(n)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val railItems: StateFlow<List<LiveRailItem>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(defaultRail)
            else combine(
                categoryDao.observe(c.sourceIds, MediaType.MOVIE),
                customize.observeVisible(c.profileId, MediaType.MOVIE),
                sortMode,
                profileDao.observeById(c.profileId),
                recent14dCount,
            ) { cats, cust, sort, profile, recentCount ->
                // The categories follow the sort chip too (A–Z by shown name, custom categories
                // included); a category the user moved keeps its place in either sort. Custom categories
                // ride the SAME customization keys, so renames/hides/reorders apply to them too.
                val folders = cats.railCategories(
                    cust,
                    kids = profile?.isKids == true,
                    alphabetical = true,
                )
                val multiSourceNames = c.sourceNames.takeIf { it.size > 1 }.orEmpty()
                val categoriesById = cats.associateBy { it.id }
                val baseRail = if (recentCount == 0) {
                    defaultRail.filterNot { it.key == RECENT_14_DAYS_LIVE_KEY }
                } else {
                    defaultRail
                }
                baseRail + folders.map { e ->"""
mvm = replace_once(mvm, old_mvm_rail, new_mvm_rail, "MovieViewModel.railItemsStrict14d")

old_mvm_recent_fallback = """                    if (within14d.isNotEmpty()) within14d else data.take(30)"""
new_mvm_recent_fallback = """                    if (within14d.isEmpty() && _selected.value == RECENT_14_DAYS_LIVE_KEY) {
                        _selected.value = LiveKey.All
                    }
                    within14d"""
mvm = replace_once(mvm, old_mvm_recent_fallback, new_mvm_recent_fallback, "MovieViewModel.noFallback30")

old_mvm_count_fallback = """                    if (within14d > 0) within14d else data.size.coerceAtMost(30)"""
new_mvm_count_fallback = """                    within14d"""
mvm = replace_once(mvm, old_mvm_count_fallback, new_mvm_count_fallback, "MovieViewModel.countStrict14d")

old_mvm_init = """    init {
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0 }
                .distinctUntilChanged { a, b -> a.profileId == b.profileId && a.sourceIds == b.sourceIds }
                .collect {
                    var hadSavedCategory = false
                    categoryMemory.restore(
                        stored = {
                            val saved = if (settings.rememberCategoryMovies.first()) settings.lastMoviesCategory.first() else null
                            hadSavedCategory = !saved.isNullOrBlank()
                            saved
                        },
                        // A folder of the new profile's playlists may take a moment to reach the rail.
                        rail = {
                            val wanted = parseLiveKey(settings.lastMoviesCategory.first())
                            kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) {
                                railItems.first { list -> wanted == null || list.any { it.key == wanted } }
                            } ?: railItems.value
                        },
                        show = { key ->
                            if (lockedKey != null) previousKey = key else _selected.value = key
                        },
                    )
                }
        }
    }"""

new_mvm_init = """    init {
        // v153: if no movies were added in the last 14 days, automatically switch to Todas las peliculas.
        viewModelScope.launch {
            combine(_selected, recent14dCount) { sel, n -> sel to n }.collect { (sel, n) ->
                if (n == 0) {
                    if (sel == RECENT_14_DAYS_LIVE_KEY) _selected.value = LiveKey.All
                    if (previousKey == RECENT_14_DAYS_LIVE_KEY) previousKey = LiveKey.All
                }
            }
        }
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0 }
                .distinctUntilChanged { a, b -> a.profileId == b.profileId && a.sourceIds == b.sourceIds }
                .collect {
                    var hadSavedCategory = false
                    categoryMemory.restore(
                        stored = {
                            val saved = if (settings.rememberCategoryMovies.first()) settings.lastMoviesCategory.first() else null
                            hadSavedCategory = !saved.isNullOrBlank()
                            val recentCount = kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                                recent14dCount.filterNotNull().first()
                            }
                            if (recentCount == 0 && (saved.isNullOrBlank() || parseLiveKey(saved) == RECENT_14_DAYS_LIVE_KEY)) {
                                LiveKey.All.serialize()
                            } else {
                                saved
                            }
                        },
                        // A folder of the new profile's playlists may take a moment to reach the rail.
                        rail = {
                            val wanted = parseLiveKey(settings.lastMoviesCategory.first())
                            val waitTarget = if (wanted == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else wanted
                            kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) {
                                railItems.first { list -> waitTarget == null || list.any { it.key == waitTarget } }
                            } ?: railItems.value
                        },
                        show = { key ->
                            val resolved = if (key == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else key
                            if (lockedKey != null) previousKey = resolved else _selected.value = resolved
                        },
                    )
                }
        }
    }"""
mvm = replace_once(mvm, old_mvm_init, new_mvm_init, "MovieViewModel.autoFallbackToAll")
mvm_path.write_text(mvm, encoding="utf-8")

# ------------------------------------------------------------------------------
# 2. SeriesViewModel.kt: 14 dias estrictos, ocultar si 0, auto-fallback a LiveKey.All
# ------------------------------------------------------------------------------
svm_path = ROOT / "app/src/main/java/app/done/dynamic/features/series/SeriesViewModel.kt"
svm = svm_path.read_text(encoding="utf-8")

old_svm_sel_recent = """    fun selectRecentlyAdded() {
        select(RECENT_14_DAYS_LIVE_KEY)
    }"""
new_svm_sel_recent = """    fun selectRecentlyAdded() {
        if (recent14dCount.value == 0) select(LiveKey.All)
        else select(RECENT_14_DAYS_LIVE_KEY)
    }"""
svm = replace_once(svm, old_svm_sel_recent, new_svm_sel_recent, "SeriesViewModel.selectRecentlyAdded")

old_svm_rail = """    val railItems: StateFlow<List<LiveRailItem>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(defaultRail)
            else combine(
                categoryDao.observe(c.sourceIds, MediaType.SERIES),
                customize.observeVisible(c.profileId, MediaType.SERIES),
                sortMode,
                profileDao.observeById(c.profileId),
            ) { cats, cust, sort, profile ->
                // The categories follow the sort chip too (A–Z by shown name, custom categories
                // included); a category the user moved keeps its place in either sort. Custom categories
                // ride the SAME customization keys, so renames/hides/reorders apply to them too.
                val folders = cats.railCategories(
                    cust,
                    kids = profile?.isKids == true,
                    alphabetical = true,
                )
                val multiSourceNames = c.sourceNames.takeIf { it.size > 1 }.orEmpty()
                val categoriesById = cats.associateBy { it.id }
                defaultRail + folders.map { e ->"""

new_svm_rail = """    /** Strict 14-day recent count (null while loading, 0 when empty so we hide Recent & jump to All). */
    private val recent14dCount: StateFlow<Int?> = combine(ctx, hiddenCategoryIds, isKidsProfile, _listRefresh) { c, hidden, kids, _ ->
        Triple(c, hidden, kids)
    }.flatMapLatest { (c, hidden, kids) ->
        flow {
            val ids = c.sourceIds
            if (c.profileId < 0 || ids.isEmpty()) {
                emit(0)
                return@flow
            }
            val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val catNames = categoryNamesById.value
                val res = runCatching {
                    seriesDao.pagingAllDateAdded(ids).load(
                        androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = if (kids) 300 else 120, placeholdersEnabled = false),
                    )
                }.getOrNull()
                val raw = (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
                val data = if (!kids) raw else raw.filter { s ->
                    if (s.categoryId != null && s.categoryId in hidden) return@filter false
                    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                    app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                        ageRating = otv?.ageRating,
                        adult = otv?.adult == true,
                        genres = otv?.genre.orEmpty(),
                        categoryName = s.categoryId?.let { catNames[it] },
                    )
                }
                val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
                data.count { s ->
                    val ts = s.addedAt ?: return@count false
                    if (ts <= 0L) return@count false
                    val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                    sec >= cutoffSec
                }
            }
            emit(n)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val railItems: StateFlow<List<LiveRailItem>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(defaultRail)
            else combine(
                categoryDao.observe(c.sourceIds, MediaType.SERIES),
                customize.observeVisible(c.profileId, MediaType.SERIES),
                sortMode,
                profileDao.observeById(c.profileId),
                recent14dCount,
            ) { cats, cust, sort, profile, recentCount ->
                // The categories follow the sort chip too (A–Z by shown name, custom categories
                // included); a category the user moved keeps its place in either sort. Custom categories
                // ride the SAME customization keys, so renames/hides/reorders apply to them too.
                val folders = cats.railCategories(
                    cust,
                    kids = profile?.isKids == true,
                    alphabetical = true,
                )
                val multiSourceNames = c.sourceNames.takeIf { it.size > 1 }.orEmpty()
                val categoriesById = cats.associateBy { it.id }
                val baseRail = if (recentCount == 0) {
                    defaultRail.filterNot { it.key == RECENT_14_DAYS_LIVE_KEY }
                } else {
                    defaultRail
                }
                baseRail + folders.map { e ->"""
svm = replace_once(svm, old_svm_rail, new_svm_rail, "SeriesViewModel.railItemsStrict14d")

old_svm_recent_fallback = """                    if (within14d.isNotEmpty()) within14d else data.take(30)"""
new_svm_recent_fallback = """                    if (within14d.isEmpty() && _selected.value == RECENT_14_DAYS_LIVE_KEY) {
                        _selected.value = LiveKey.All
                    }
                    within14d"""
svm = replace_once(svm, old_svm_recent_fallback, new_svm_recent_fallback, "SeriesViewModel.noFallback30")

old_svm_count_fallback = """                    if (within14d > 0) within14d else data.size.coerceAtMost(30)"""
new_svm_count_fallback = """                    within14d"""
svm = replace_once(svm, old_svm_count_fallback, new_svm_count_fallback, "SeriesViewModel.countStrict14d")

old_svm_init = """    init {
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0 }
                .distinctUntilChanged { a, b -> a.profileId == b.profileId && a.sourceIds == b.sourceIds }
                .collect {
                    var hadSavedCategory = false
                    categoryMemory.restore(
                        stored = {
                            val saved = if (settings.rememberCategorySeries.first()) settings.lastSeriesCategory.first() else null
                            hadSavedCategory = !saved.isNullOrBlank()
                            saved
                        },
                        // A folder of the new profile's playlists may take a moment to reach the rail.
                        rail = {
                            val wanted = parseLiveKey(settings.lastSeriesCategory.first())
                            kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) {
                                railItems.first { list -> wanted == null || list.any { it.key == wanted } }
                            } ?: railItems.value
                        },
                        show = { key ->
                            if (lockedKey != null) previousKey = key else _selected.value = key
                        },
                    )
                }
        }
    }"""

new_svm_init = """    init {
        // v153: if no series were added in the last 14 days, automatically switch to Todas las series.
        viewModelScope.launch {
            combine(_selected, recent14dCount) { sel, n -> sel to n }.collect { (sel, n) ->
                if (n == 0) {
                    if (sel == RECENT_14_DAYS_LIVE_KEY) _selected.value = LiveKey.All
                    if (previousKey == RECENT_14_DAYS_LIVE_KEY) previousKey = LiveKey.All
                }
            }
        }
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0 }
                .distinctUntilChanged { a, b -> a.profileId == b.profileId && a.sourceIds == b.sourceIds }
                .collect {
                    var hadSavedCategory = false
                    categoryMemory.restore(
                        stored = {
                            val saved = if (settings.rememberCategorySeries.first()) settings.lastSeriesCategory.first() else null
                            hadSavedCategory = !saved.isNullOrBlank()
                            val recentCount = kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                                recent14dCount.filterNotNull().first()
                            }
                            if (recentCount == 0 && (saved.isNullOrBlank() || parseLiveKey(saved) == RECENT_14_DAYS_LIVE_KEY)) {
                                LiveKey.All.serialize()
                            } else {
                                saved
                            }
                        },
                        // A folder of the new profile's playlists may take a moment to reach the rail.
                        rail = {
                            val wanted = parseLiveKey(settings.lastSeriesCategory.first())
                            val waitTarget = if (wanted == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else wanted
                            kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) {
                                railItems.first { list -> waitTarget == null || list.any { it.key == waitTarget } }
                            } ?: railItems.value
                        },
                        show = { key ->
                            val resolved = if (key == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else key
                            if (lockedKey != null) previousKey = resolved else _selected.value = resolved
                        },
                    )
                }
        }
    }"""
svm = replace_once(svm, old_svm_init, new_svm_init, "SeriesViewModel.autoFallbackToAll")
svm_path.write_text(svm, encoding="utf-8")

# ------------------------------------------------------------------------------
# 3. HomeViewModel.kt: Agregados recientemente de Inicio estricto a 14 dias
# ------------------------------------------------------------------------------
hvm_path = ROOT / "app/src/main/java/app/done/dynamic/features/home/HomeViewModel.kt"
hvm = hvm_path.read_text(encoding="utf-8")

old_hvm_empty = """        val emptyNow = mergedHeroItems.isEmpty() && rec.recentMovies.isEmpty() && rec.recentSeries.isEmpty() && data.recentLive.isEmpty() && rec.fallbackLive.isEmpty()"""
new_hvm_empty = """        val emptyNow = mergedHeroItems.isEmpty() && rec.featured.isEmpty() && rec.recentMovies.isEmpty() && rec.recentSeries.isEmpty() && rec.topRatedMovies.isEmpty() && rec.topRatedSeries.isEmpty() && data.recentLive.isEmpty() && rec.fallbackLive.isEmpty()"""
hvm = replace_once(hvm, old_hvm_empty, new_hvm_empty, "HomeViewModel.emptyNowCheck")

old_hvm_recent = """        val recentMovies = poolMovies.take(24)
        val recentSeries = poolSeries.take(24)"""
new_hvm_recent = """        val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
        val recentMovies = poolMovies.filter { m ->
            val ts = m.addedAt ?: return@filter false
            if (ts <= 0L) return@filter false
            val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
            sec >= cutoffSec
        }.take(24)
        val recentSeries = poolSeries.filter { s ->
            val ts = s.addedAt ?: return@filter false
            if (ts <= 0L) return@filter false
            val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
            sec >= cutoffSec
        }.take(24)"""
hvm = replace_once(hvm, old_hvm_recent, new_hvm_recent, "HomeViewModel.strict14dRecent")

old_hvm_hero = """        val fallbackLive = if (recentMovies.isEmpty() && recentSeries.isEmpty() && heroItems.isEmpty()) {
            val liveSources = runCatching {
                app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.LIVE)
            }.getOrDefault(emptyList())
            if (liveSources.isEmpty()) emptyList()
            else runCatching { channelDao.snapshotAll(liveSources, 15) }.getOrDefault(emptyList())
        } else emptyList()

        val movieHeroCandidates = recentMovies.take(5).map { m ->
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
            HomeFeaturedItem.Movie(
                movie = m,
                trailerKey = otv?.youtubeVideoId,
                genres = otv?.genre.orEmpty(),
                bgUrl = otv?.backdropUrl ?: otv?.bgUrl,
            )
        }
        val seriesHeroCandidates = recentSeries.take(5).map { s ->"""

new_hvm_hero = """        val fallbackLive = if (poolMovies.isEmpty() && poolSeries.isEmpty() && heroItems.isEmpty()) {
            val liveSources = runCatching {
                app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.LIVE)
            }.getOrDefault(emptyList())
            if (liveSources.isEmpty()) emptyList()
            else runCatching { channelDao.snapshotAll(liveSources, 15) }.getOrDefault(emptyList())
        } else emptyList()

        val heroMoviePool = recentMovies.ifEmpty { poolMovies }
        val heroSeriesPool = recentSeries.ifEmpty { poolSeries }
        val movieHeroCandidates = heroMoviePool.take(5).map { m ->
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
            HomeFeaturedItem.Movie(
                movie = m,
                trailerKey = otv?.youtubeVideoId,
                genres = otv?.genre.orEmpty(),
                bgUrl = otv?.backdropUrl ?: otv?.bgUrl,
            )
        }
        val seriesHeroCandidates = heroSeriesPool.take(5).map { s ->"""
hvm = replace_once(hvm, old_hvm_hero, new_hvm_hero, "HomeViewModel.heroFallbackPool")
hvm_path.write_text(hvm, encoding="utf-8")

# ------------------------------------------------------------------------------
# 4. VodStage.kt + MoviesScreen.kt + SeriesScreen.kt: VodGenresSidebar mas grande,
#    con contador de titulos, separacion clara de GENEROS y lineas 1.mpx estilo Radio
# ------------------------------------------------------------------------------
vs_path = ROOT / "app/src/main/java/app/done/dynamic/features/shell/components/VodStage.kt"
vs = vs_path.read_text(encoding="utf-8")

old_vs_sidebar = """internal fun VodGenresSidebar(
    entries: List<app.done.dynamic.features.live.LiveCategoryEntry>,
    selectedIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    focusRequester: FocusRequester,
    focusRowIndex: Int?,
    onRowFocused: () -> Unit,
    onRowFocus: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onLongSelect: (Int) -> Unit,
    onNavigateRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val rowFocusers = remember(entries.size) { List(entries.size) { FocusRequester() } }
    val safeSelected = selectedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))

    LaunchedEffect(Unit) {
        if (entries.isNotEmpty()) {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == safeSelected }
            if (!visible) runCatching { listState.scrollToItem(safeSelected) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[safeSelected].requestFocus() }
        }
    }
    LaunchedEffect(focusRowIndex) {
        val target = focusRowIndex ?: return@LaunchedEffect
        if (target in entries.indices) {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == target }
            if (!visible) runCatching { listState.scrollToItem(target) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[target].requestFocus() }
            onRowFocused()
        }
    }

    Column(
        modifier = modifier
            .background(Color.Black)
            .padding(top = 80.mpx)
            .focusRequester(focusRequester)
            .focusProperties {
                onEnter = {
                    val target = safeSelected
                    if (target in rowFocusers.indices) {
                        runCatching { rowFocusers[target].requestFocus() }
                    }
                }
            }
            .focusGroup(),
    ) {
        Text(
            text = "GÉNEROS",
            style = stageText(14, 700, 0.12.em),
            color = StageColors.Dim,
            maxLines = 1,
            modifier = Modifier.padding(start = 24.mpx, end = 12.mpx, top = 12.mpx, bottom = 12.mpx),
        )
        androidx.compose.foundation.lazy.LazyColumn(
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 8.mpx,
                end = 10.mpx,
                top = 4.mpx,
                bottom = 28.mpx,
            ),
            verticalArrangement = Arrangement.spacedBy(4.mpx),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            items(entries.size, key = { i -> entries[i].item.key.toString() }) { idx ->
                val entry = entries[idx]
                val isSelected = idx == selectedIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier
                            .width(4.mpx)
                            .height(30.mpx)
                            .background(
                                color = if (isSelected) accent else Color.Transparent,
                                shape = RoundedCornerShape(topEnd = 3.mpx, bottomEnd = 3.mpx),
                            ),
                    )
                    Spacer(Modifier.width(6.mpx))
                    StageSurface(
                        onClick = { onSelect(idx) },
                        onLongClick = { onLongSelect(idx) },
                        radius = 10.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.mpx)
                            .focusRequester(rowFocusers[idx])
                            .onFocusChanged { if (it.hasFocus) onRowFocus(idx) }
                            .onPreviewKeyEvent { e ->
                                if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    androidx.compose.ui.input.key.Key.DirectionRight -> {
                                        onNavigateRight()
                                        true
                                    }
                                    androidx.compose.ui.input.key.Key.DirectionLeft -> true
                                    androidx.compose.ui.input.key.Key.Menu -> {
                                        onLongSelect(idx)
                                        true
                                    }
                                    else -> false
                                }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) { focused ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                        ) {
                            Text(
                                text = entry.label,
                                style = stageText(18.5f, if (isSelected || focused) 700 else 500),
                                color = when {
                                    focused -> Color.White
                                    isSelected -> accent
                                    else -> Color(0xFFD0D8D5)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (entry.item.sealed) {
                                Text(
                                    text = "PIN",
                                    style = stageText(13, 700),
                                    color = if (focused) accent else StageColors.Dim,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}"""

new_vs_sidebar = """internal fun VodGenresSidebar(
    entries: List<app.done.dynamic.features.live.LiveCategoryEntry>,
    selectedIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    focusRequester: FocusRequester,
    focusRowIndex: Int?,
    onRowFocused: () -> Unit,
    onRowFocus: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onLongSelect: (Int) -> Unit,
    onNavigateRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val rowFocusers = remember(entries.size) { List(entries.size) { FocusRequester() } }
    val safeSelected = selectedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    // Todas las peliculas/series y Agregados recientemente no cuentan como genero:
    // el encabezado GENEROS aparece recien antes del primer genero/carpeta real.
    val firstGenreIndex = remember(entries) {
        entries.indexOfFirst { e ->
            val k = e.item.key
            k is app.done.dynamic.core.live.LiveKey.Folder ||
                (k is app.done.dynamic.core.live.LiveKey.Custom && k.id != "__recent_14d__")
        }
    }
    fun listIndexOf(entryIdx: Int): Int =
        if (firstGenreIndex >= 0 && entryIdx >= firstGenreIndex) entryIdx + 1 else entryIdx

    LaunchedEffect(Unit) {
        if (entries.isNotEmpty()) {
            val li = listIndexOf(safeSelected)
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == li }
            if (!visible) runCatching { listState.scrollToItem(li) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[safeSelected].requestFocus() }
        }
    }
    LaunchedEffect(focusRowIndex) {
        val target = focusRowIndex ?: return@LaunchedEffect
        if (target in entries.indices) {
            val li = listIndexOf(target)
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == li }
            if (!visible) runCatching { listState.scrollToItem(li) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[target].requestFocus() }
            onRowFocused()
        }
    }

    Row(modifier = modifier.background(Color.Black)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(top = 74.mpx)
                .focusRequester(focusRequester)
                .focusProperties {
                    onEnter = {
                        val target = safeSelected
                        if (target in rowFocusers.indices) {
                            runCatching { rowFocusers[target].requestFocus() }
                        }
                    }
                }
                .focusGroup(),
        ) {
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 10.mpx,
                    end = 14.mpx,
                    top = 8.mpx,
                    bottom = 32.mpx,
                ),
                verticalArrangement = Arrangement.spacedBy(0.mpx),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                entries.forEachIndexed { idx, entry ->
                    if (idx == firstGenreIndex) {
                        item(key = "__genres_heading__") {
                            Text(
                                text = "GÉNEROS",
                                style = stageText(14, 800, 0.12.em),
                                color = StageColors.Dim,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 20.mpx, end = 12.mpx, top = 18.mpx, bottom = 10.mpx),
                            )
                        }
                    }
                    item(key = entry.item.key.toString()) {
                        val isSelected = idx == selectedIndex
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                Modifier
                                    .width(4.mpx)
                                    .height(32.mpx)
                                    .background(
                                        color = if (isSelected) accent else Color.Transparent,
                                        shape = RoundedCornerShape(topEnd = 3.mpx, bottomEnd = 3.mpx),
                                    ),
                            )
                            Spacer(Modifier.width(6.mpx))
                            StageSurface(
                                onClick = { onSelect(idx) },
                                onLongClick = { onLongSelect(idx) },
                                radius = 12.mpx,
                                focusStyle = StageFocus.FX,
                                idle = Modifier,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.mpx)
                                    .focusRequester(rowFocusers[idx])
                                    .onFocusChanged { if (it.hasFocus) onRowFocus(idx) }
                                    .onPreviewKeyEvent { e ->
                                        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (e.key) {
                                            androidx.compose.ui.input.key.Key.DirectionRight -> {
                                                onNavigateRight()
                                                true
                                            }
                                            androidx.compose.ui.input.key.Key.DirectionLeft -> true
                                            androidx.compose.ui.input.key.Key.Menu -> {
                                                onLongSelect(idx)
                                                true
                                            }
                                            else -> false
                                        }
                                    },
                                contentAlignment = Alignment.CenterStart,
                            ) { focused ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.mpx),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.mpx),
                                ) {
                                    Text(
                                        text = entry.label,
                                        style = stageText(21.5f, if (isSelected || focused) 700 else 500),
                                        color = when {
                                            focused -> Color.White
                                            isSelected -> accent
                                            else -> Color(0xFFD6DFDC)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (entry.item.sealed) {
                                        Text(
                                            text = "PIN",
                                            style = stageText(14, 700),
                                            color = if (focused) accent else StageColors.Dim,
                                            maxLines = 1,
                                        )
                                    } else {
                                        entry.count?.let { cnt ->
                                            Text(
                                                text = app.done.dynamic.ui.components.formatCount(cnt),
                                                style = stageText(16.5f, 700),
                                                color = when {
                                                    focused -> Color.White.copy(alpha = 0.85f)
                                                    isSelected -> accent.copy(alpha = 0.85f)
                                                    else -> StageColors.Dim
                                                },
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                if (!focused) {
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.mpx)
                                            .height(1.mpx)
                                            .background(Color.White.copy(alpha = 0.10f)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier
                .width(1.mpx)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.10f)),
        )
    }
}"""
vs = replace_once(vs, old_vs_sidebar, new_vs_sidebar, "VodStage.VodGenresSidebar")
vs_path.write_text(vs, encoding="utf-8")

for scr_rel in ["features/movies/MoviesScreen.kt", "features/series/SeriesScreen.kt"]:
    sp = ROOT / "app/src/main/java/app/done/dynamic" / scr_rel
    st = sp.read_text(encoding="utf-8")
    st = replace_once(
        st,
        "modifier = categoriesModifier\n                            .width(324.mpx)\n                            .fillMaxHeight(),",
        "modifier = categoriesModifier\n                            .width(400.mpx)\n                            .fillMaxHeight(),",
        f"{scr_rel}.sidebarWidth400",
    )
    sp.write_text(st, encoding="utf-8")

# ------------------------------------------------------------------------------
# 5. LiveViewModel.kt: limite de canales recientes en 5
# ------------------------------------------------------------------------------
lvm_path = ROOT / "app/src/main/java/app/done/dynamic/features/live/LiveViewModel.kt"
lvm = lvm_path.read_text(encoding="utf-8")
lvm = replace_once(lvm, "const val HISTORY_LIST_LIMIT = 7", "const val HISTORY_LIST_LIMIT = 5", "LiveViewModel.historyLimit5")
lvm_path.write_text(lvm, encoding="utf-8")

# ------------------------------------------------------------------------------
# 6. PlayerStylePrefs.kt: boton del reproductor de TV -> "Canales"
# ------------------------------------------------------------------------------
psp_path = ROOT / "app/src/main/java/app/done/dynamic/player/PlayerStylePrefs.kt"
psp = psp_path.read_text(encoding="utf-8")
psp = replace_once(psp, 'val channelsToolLabel: String = "Guía de TV"', 'val channelsToolLabel: String = "Canales"', "PlayerStylePrefs.channelsLabel")
psp_path.write_text(psp, encoding="utf-8")

# ------------------------------------------------------------------------------
# 7. PlayerClock.kt: soportar remainingMs para calcular "Termina HH:mm" cada 10s
#    sin recomponer BottomBar en cada tick de reproduccion
# ------------------------------------------------------------------------------
pc_path = ROOT / "app/src/main/java/app/done/dynamic/player/PlayerClock.kt"
pc = pc_path.read_text(encoding="utf-8")

old_pc = """@Composable
internal fun PlayerClock(
    watchingMs: Long? = null,
    endsAtMs: Long? = null,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberSystemTimeFormatter()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val textShadow = remember { Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 4f) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watchingMs != null) {
            Text(
                formatTime(watchingMs),
                style = app.done.dynamic.ui.theme.stageText(26, 700).copy(shadow = textShadow),
                color = hudAccent,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.height(18.dp).width(1.dp).background(hudInk.copy(alpha = 0.30f)))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatTime(nowMs),
                style = app.done.dynamic.ui.theme.stageText(28, 700).copy(shadow = textShadow),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            if (endsAtMs != null && endsAtMs > nowMs) {
                Text(
                    "${PlayerStyleCopy.endsAtPrefix} ${formatTime(endsAtMs)}",
                    style = app.done.dynamic.ui.theme.stageText(15, 600).copy(shadow = textShadow),
                    color = Color.White.copy(alpha = 0.80f),
                )
            }
        }
    }
}"""

new_pc = """@Composable
internal fun PlayerClock(
    watchingMs: Long? = null,
    endsAtMs: Long? = null,
    remainingMs: (() -> Long)? = null,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberSystemTimeFormatter()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dynamicEndsAt by remember(remainingMs) {
        val rem = remainingMs?.invoke()?.coerceAtLeast(0L) ?: 0L
        mutableLongStateOf(if (rem > 0L) System.currentTimeMillis() + rem else 0L)
    }
    LaunchedEffect(remainingMs) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMs = now
            if (remainingMs != null) {
                val rem = remainingMs().coerceAtLeast(0L)
                dynamicEndsAt = if (rem > 0L) now + rem else 0L
            }
            delay(10_000)
        }
    }
    val effectiveEndsAt = endsAtMs ?: dynamicEndsAt.takeIf { it > 0L }
    val textShadow = remember { Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 4f) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watchingMs != null) {
            Text(
                formatTime(watchingMs),
                style = app.done.dynamic.ui.theme.stageText(26, 700).copy(shadow = textShadow),
                color = hudAccent,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.height(18.dp).width(1.dp).background(hudInk.copy(alpha = 0.30f)))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatTime(nowMs),
                style = app.done.dynamic.ui.theme.stageText(28, 700).copy(shadow = textShadow),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            if (effectiveEndsAt != null && effectiveEndsAt > nowMs) {
                Text(
                    "${PlayerStyleCopy.endsAtPrefix} ${formatTime(effectiveEndsAt)}",
                    style = app.done.dynamic.ui.theme.stageText(15, 600).copy(shadow = textShadow),
                    color = Color.White.copy(alpha = 0.80f),
                )
            }
        }
    }
}"""
pc = replace_once(pc, old_pc, new_pc, "PlayerClock.remainingMs")
pc_path.write_text(pc, encoding="utf-8")

# ------------------------------------------------------------------------------
# 8. PlayerHudChrome.kt:
#    a) Eliminar posNow de BottomBar + aislar position() en EpisodesStripHost (fluidez VOD)
#    b) Actualizar EndCardActionButton, NextEpisodeCard, RecommendedMovieEndCard,
#       SkipPill y NextEpisodeNotice al estilo limpio sin recuadros/bordes fijos
# ------------------------------------------------------------------------------
phc_path = ROOT / "app/src/main/java/app/done/dynamic/player/PlayerHudChrome.kt"
phc = phc_path.read_text(encoding="utf-8")

old_phc_pos = """    val posNow = position()
    val vodEndsAtMs = if (!isLive && duration > 0L) {
        System.currentTimeMillis() + (duration - posNow).coerceAtLeast(0L)
    } else null"""
new_phc_pos = """    // v153: do NOT read position() here — avoids recomposing all VOD buttons on every playback tick."""
phc = replace_once(phc, old_phc_pos, new_phc_pos, "PlayerHudChrome.removeTopLevelPosRead")

old_phc_clock = """                        PlayerClock(watchingMs = null, endsAtMs = vodEndsAtMs)"""
new_phc_clock = """                        PlayerClock(watchingMs = null, remainingMs = { (duration - position()).coerceAtLeast(0L) })"""
phc = replace_once(phc, old_phc_clock, new_phc_clock, "PlayerHudChrome.clockRemainingLambda")

old_phc_prev = """                            if (hasEpisodes && nav.hasPrev && posNow <= 10_000L) {"""
new_phc_prev = """                            if (hasEpisodes && nav.hasPrev && position() <= 10_000L) {"""
phc = replace_once(phc, old_phc_prev, new_phc_prev, "PlayerHudChrome.lazyPosInPrevClick")

old_phc_ep_strip = """            if (hasEpisodes && showEpisodesStrip && onSelectEpisode != null) {
                Spacer(Modifier.height(12.dp))
                val liveCurrentFrac = if (duration > 0L) (position().toFloat() / duration.toFloat()).coerceIn(0f, 1f) else null
                EpisodesBottomStrip(
                    episodes = vodEpisodes,
                    episodeProgress = vodEpisodeProgress,
                    completedEpisodeIds = vodCompletedEpisodeIds,
                    currentEpisodeId = currentEpisodeId,
                    currentEpisodeLiveProgress = liveCurrentFrac,
                    onSelect = onSelectEpisode,
                    onNavigateUp = onCloseEpisodesStrip,
                    firstFocus = episodesStripFocus,
                    style = style,
                )
            }"""

new_phc_ep_strip = """            if (hasEpisodes && showEpisodesStrip && onSelectEpisode != null) {
                Spacer(Modifier.height(12.dp))
                EpisodesStripHost(
                    position = position,
                    duration = duration,
                    episodes = vodEpisodes,
                    episodeProgress = vodEpisodeProgress,
                    completedEpisodeIds = vodCompletedEpisodeIds,
                    currentEpisodeId = currentEpisodeId,
                    onSelect = onSelectEpisode,
                    onNavigateUp = onCloseEpisodesStrip,
                    firstFocus = episodesStripFocus,
                    style = style,
                )
            }"""
phc = replace_once(phc, old_phc_ep_strip, new_phc_ep_strip, "PlayerHudChrome.isolateEpisodesStripPos")

old_phc_endcards = """@Composable
private fun EndCardActionButton(
    text: String,
    icon: DOneIcon,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    StageSurface(
        onClick = onClick,
        radius = 12.dp,
        focusStyle = if (primary) StageFocus.FILLED else StageFocus.FX,
        idle = Modifier
            .background(
                if (primary) hudAccent.copy(alpha = 0.24f) else hudInk.copy(alpha = 0.09f),
                shape,
            )
            .border(
                width = 1.dp,
                color = if (primary) hudAccent.copy(alpha = 0.65f) else hudInk.copy(alpha = 0.20f),
                shape = shape,
            ),
        accent = hudFocus(ring = hudAccent),
        modifier = modifier.height(40.dp),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = when {
            focused && primary -> app.done.dynamic.ui.theme.hudOnAccent
            else -> hudInk
        }
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DOneIcon(icon, tint = if (primary && !focused) hudAccent else fg, filled = primary, modifier = Modifier.size(16.dp))
            Text(
                text = text,
                style = app.done.dynamic.ui.theme.stageText(15, 800),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NextEpisodeCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    backdropUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    atCredits: Boolean = false,
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF20B101C))
            .border(1.dp, hudInk.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF141B2D))
                .border(1.dp, hudInk.copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.PLAY, hudInk.copy(alpha = 0.45f), Modifier.size(26.dp))
            }
            Text(
                text = "${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(13, 800),
                color = hudAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC060912))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = "SIGUIENTE EPISODIO",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
                maxLines = 1,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(17.5f, 800),
                color = hudInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(hudInk.copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(if (atCredits) R.string.player_watch_credits else R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun RecommendedMovieEndCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    subtitle: String?,
    posterUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrowLabel: String = "RECOMENDADA",
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xF20B101C))
            .border(1.dp, hudInk.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(102.dp)
                .height(153.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF141B2D))
                .border(1.dp, hudInk.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.MOVIES, hudInk.copy(alpha = 0.4f), Modifier.size(34.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "$eyebrowLabel · ${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(19, 800),
                color = hudInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = app.done.dynamic.ui.theme.stageText(14, 500),
                    color = hudInk.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(hudInk.copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun SkipPill(
    action: app.done.dynamic.player.SkipAction,
    focus: FocusRequester,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    app.done.dynamic.ui.stage.StageButton(
        stringResource(
            when (action) {
                app.done.dynamic.player.SkipAction.SKIP_INTRO -> R.string.player_skip_intro
                app.done.dynamic.player.SkipAction.SKIP_RECAP -> R.string.player_skip_recap
                app.done.dynamic.player.SkipAction.SKIP_CREDITS -> R.string.player_skip_credits
                app.done.dynamic.player.SkipAction.SKIP_PREVIEW -> R.string.player_skip_preview
                app.done.dynamic.player.SkipAction.NEXT_EPISODE -> R.string.content_action_next_episode
            },
        ),
        onClick = onSkip,
        modifier = modifier.focusRequester(focus),
        icon = DOneIcon.SKIP_NEXT,
        tinted = true,
    )
}

@Composable
internal fun NextEpisodeNotice(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE0101218))
            .border(1.dp, hudInk.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {"""

new_phc_endcards = """@Composable
private fun EpisodesStripHost(
    position: () -> Long,
    duration: Long,
    episodes: List<EpisodeEntity>,
    episodeProgress: Map<Long, Float>,
    completedEpisodeIds: Set<Long>,
    currentEpisodeId: Long?,
    onSelect: (EpisodeEntity) -> Unit,
    onNavigateUp: (() -> Unit)?,
    firstFocus: FocusRequester?,
    style: PlayerHudStyle,
) {
    val liveCurrentFrac = if (duration > 0L) (position().toFloat() / duration.toFloat()).coerceIn(0f, 1f) else null
    EpisodesBottomStrip(
        episodes = episodes,
        episodeProgress = episodeProgress,
        completedEpisodeIds = completedEpisodeIds,
        currentEpisodeId = currentEpisodeId,
        currentEpisodeLiveProgress = liveCurrentFrac,
        onSelect = onSelect,
        onNavigateUp = onNavigateUp,
        firstFocus = firstFocus,
        style = style,
    )
}

@Composable
private fun EndCardActionButton(
    text: String,
    icon: DOneIcon,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StageSurface(
        onClick = onClick,
        radius = 999.dp,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        accent = hudFocus(ring = hudAccent),
        modifier = modifier.height(42.dp),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = when {
            focused -> Color.White
            primary -> hudAccent
            else -> Color.White.copy(alpha = 0.78f)
        }
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DOneIcon(icon, tint = fg, filled = primary, modifier = Modifier.size(16.dp))
            Text(
                text = text,
                style = app.done.dynamic.ui.theme.stageText(15.5f, 800),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NextEpisodeCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    backdropUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    atCredits: Boolean = false,
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.PLAY, hudInk.copy(alpha = 0.45f), Modifier.size(26.dp))
            }
            Text(
                text = "${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(13, 800),
                color = hudAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = "SIGUIENTE EPISODIO",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
                maxLines = 1,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(17.5f, 800),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(if (atCredits) R.string.player_watch_credits else R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun RecommendedMovieEndCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    subtitle: String?,
    posterUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrowLabel: String = "RECOMENDADA",
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(102.dp)
                .height(153.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.MOVIES, hudInk.copy(alpha = 0.4f), Modifier.size(34.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "$eyebrowLabel · ${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(19, 800),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = app.done.dynamic.ui.theme.stageText(14, 500),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun SkipPill(
    action: app.done.dynamic.player.SkipAction,
    focus: FocusRequester,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(
        when (action) {
            app.done.dynamic.player.SkipAction.SKIP_INTRO -> R.string.player_skip_intro
            app.done.dynamic.player.SkipAction.SKIP_RECAP -> R.string.player_skip_recap
            app.done.dynamic.player.SkipAction.SKIP_CREDITS -> R.string.player_skip_credits
            app.done.dynamic.player.SkipAction.SKIP_PREVIEW -> R.string.player_skip_preview
            app.done.dynamic.player.SkipAction.NEXT_EPISODE -> R.string.content_action_next_episode
        },
    )
    StageSurface(
        onClick = onSkip,
        radius = 999.dp,
        focusStyle = StageFocus.FX,
        idle = Modifier.background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(999.dp)),
        accent = hudFocus(ring = hudAccent),
        modifier = modifier.height(50.dp).focusRequester(focus),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DOneIcon(DOneIcon.SKIP_NEXT, tint = if (focused) Color.White else hudAccent, filled = true, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = app.done.dynamic.ui.theme.stageText(18, 800),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NextEpisodeNotice(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {"""
phc = replace_once(phc, old_phc_endcards, new_phc_endcards, "PlayerHudChrome.cleanEndCardsAndSkipPill")
phc_path.write_text(phc, encoding="utf-8")

# ------------------------------------------------------------------------------
# 9. ChannelListOverlay.kt: guia transparente estilo Radio sin recuadros completos,
#    miniatura EPG 288x162 hardware-backed y debounce 90ms al recorrer rapido
# ------------------------------------------------------------------------------
clo_path = ROOT / "app/src/main/java/app/done/dynamic/features/shell/components/ChannelListOverlay.kt"
clo = clo_path.read_text(encoding="utf-8")

old_clo_prod = """    val focusedProgrammes by produceState<List<EpgProgrammeEntity>>(emptyList(), focusedChannel?.id) {
        val ch = focusedChannel ?: run { value = emptyList(); return@produceState }
        value = epgVm.cachedProgrammes(ch) ?: epgVm.programmesFor(ch)
    }"""
new_clo_prod = """    val focusedProgrammes by produceState<List<EpgProgrammeEntity>>(emptyList(), focusedChannel?.id) {
        val ch = focusedChannel ?: run { value = emptyList(); return@produceState }
        val cached = epgVm.cachedProgrammes(ch)
        if (cached != null) {
            value = cached
            return@produceState
        }
        delay(90)
        value = epgVm.programmesFor(ch)
    }"""
clo = replace_once(clo, old_clo_prod, new_clo_prod, "ChannelListOverlay.debounceEpg")

old_clo_right = """            // Unified right EPG column matching Emisiones en directo (LiveStagePane), transparent over live video
            val ch = focusedChannel
            if (ch != null && !history) {
                val formatTime = rememberSystemTimeFormatter()
                val accent = stageAccent.accent
                val nowProg = focusedProgrammes.firstOrNull { overlayClockMs in it.startMs until it.stopMs }
                val fallbackNow = nowProgrammes[ch.id]
                val upcoming = focusedProgrammes.filter { it.startMs >= overlayClockMs }.take(5)
                val cardShape = RoundedCornerShape(16.mpx)
                val titleNow = nowProg?.title ?: fallbackNow?.title ?: nowPlaying[ch.id]
                val startMs = nowProg?.startMs ?: fallbackNow?.startMs ?: 0L
                val stopMs = nowProg?.stopMs ?: fallbackNow?.stopMs ?: 0L
                val progImageUrl = remember(ch.epgChannelId, startMs, titleNow) {
                    if (titleNow.isNullOrBlank()) null
                    else app.done.dynamic.core.epg.EpgProgrammeIcons.find(ch.epgChannelId, startMs, titleNow)
                }

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.44f),
                    verticalArrangement = Arrangement.spacedBy(14.mpx),
                ) {
                    // Top transparent bordered card: channel + programme + optional uncropped EPG image + progress
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.mpx, Color.White.copy(alpha = 0.12f), cardShape)
                            .padding(horizontal = 22.mpx, vertical = 18.mpx),
                    ) {"""

new_clo_right = """            // Unified right EPG column matching Emisiones en directo & Radio (pure hairlines, zero outer boxes)
            val ch = focusedChannel
            if (ch != null && !history) {
                Box(
                    Modifier
                        .width(1.mpx)
                        .fillMaxHeight()
                        .padding(vertical = 18.mpx)
                        .background(Color.White.copy(alpha = 0.10f)),
                )
                val formatTime = rememberSystemTimeFormatter()
                val accent = stageAccent.accent
                val nowProg = focusedProgrammes.firstOrNull { overlayClockMs in it.startMs until it.stopMs }
                val fallbackNow = nowProgrammes[ch.id]
                val upcoming = focusedProgrammes.filter { it.startMs >= overlayClockMs }.take(5)
                val titleNow = nowProg?.title ?: fallbackNow?.title ?: nowPlaying[ch.id]
                val startMs = nowProg?.startMs ?: fallbackNow?.startMs ?: 0L
                val stopMs = nowProg?.stopMs ?: fallbackNow?.stopMs ?: 0L
                val progImageUrl = remember(ch.epgChannelId, startMs, titleNow) {
                    if (titleNow.isNullOrBlank()) null
                    else app.done.dynamic.core.epg.EpgProgrammeIcons.find(ch.epgChannelId, startMs, titleNow)
                }

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.44f),
                    verticalArrangement = Arrangement.spacedBy(0.mpx),
                ) {
                    // Top borderless section: channel + programme + optional hardware EPG image + progress
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.mpx, vertical = 20.mpx),
                    ) {"""
clo = replace_once(clo, old_clo_right, new_clo_right, "ChannelListOverlay.borderlessRightTop")

old_clo_img = """                                val imgReq = remember(progImageUrl, imgCtx) {
                                    coil3.request.ImageRequest.Builder(imgCtx)
                                        .data(progImageUrl)
                                        .size(384, 216)
                                        .scale(coil3.size.Scale.FIT)
                                        .precision(coil3.size.Precision.INEXACT)
                                        .build()
                                }"""
new_clo_img = """                                val imgReq = remember(progImageUrl, imgCtx) {
                                    coil3.request.ImageRequest.Builder(imgCtx)
                                        .data(progImageUrl)
                                        .size(288, 162)
                                        .scale(coil3.size.Scale.FIT)
                                        .precision(coil3.size.Precision.INEXACT)
                                        .memoryCacheKey("epg_hw_288_$progImageUrl")
                                        .allowHardware(true)
                                        .build()
                                }"""
clo = replace_once(clo, old_clo_img, new_clo_img, "ChannelListOverlay.epgThumbHw288")

old_clo_upcoming = """                    // Bottom transparent bordered upcoming schedule card (up to 5 programmes, large legible titles)
                    if (upcoming.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.mpx, Color.White.copy(alpha = 0.12f), cardShape)
                                .padding(horizontal = 22.mpx, vertical = 16.mpx),
                            verticalArrangement = Arrangement.spacedBy(12.mpx),
                        ) {"""

new_clo_upcoming = """                    // Bottom borderless upcoming schedule separated by a subtle 1.mpx hairline
                    if (upcoming.isNotEmpty()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.mpx)
                                .height(1.mpx)
                                .background(Color.White.copy(alpha = 0.10f)),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.mpx, vertical = 18.mpx),
                            verticalArrangement = Arrangement.spacedBy(12.mpx),
                        ) {"""
clo = replace_once(clo, old_clo_upcoming, new_clo_upcoming, "ChannelListOverlay.borderlessUpcoming")

old_clo_panel_border = """    Column(
        modifier = modifier
            .border(1.mpx, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.mpx))
            .onPreviewKeyEvent { e ->"""
new_clo_panel_border = """    Column(
        modifier = modifier
            .onPreviewKeyEvent { e ->"""
clo = replace_once(clo, old_clo_panel_border, new_clo_panel_border, "ChannelListOverlay.borderlessLeftPanel")

if "import coil3.request.allowHardware" not in clo:
    clo = replace_once(
        clo,
        "import app.done.dynamic.R\n",
        "import coil3.request.allowHardware\nimport app.done.dynamic.R\n",
        "ChannelListOverlay.allowHardwareImport",
    )
clo_path.write_text(clo, encoding="utf-8")

# ------------------------------------------------------------------------------
# Verificaciones finales
# ------------------------------------------------------------------------------
assert "data.take(30)" not in mvm_path.read_text(encoding="utf-8")
assert "data.take(30)" not in svm_path.read_text(encoding="utf-8")
assert "recent14dCount" in mvm_path.read_text(encoding="utf-8")
assert "recent14dCount" in svm_path.read_text(encoding="utf-8")
assert "cutoffSec" in hvm_path.read_text(encoding="utf-8")
assert "HISTORY_LIST_LIMIT = 5" in lvm_path.read_text(encoding="utf-8")
assert 'channelsToolLabel: String = "Canales"' in psp_path.read_text(encoding="utf-8")
assert "remainingMs: (() -> Long)? = null" in pc_path.read_text(encoding="utf-8")
assert "val posNow = position()" not in phc_path.read_text(encoding="utf-8")
assert "Color(0xF20B101C)" not in phc_path.read_text(encoding="utf-8")
assert "size(288, 162)" in clo_path.read_text(encoding="utf-8")
assert "firstGenreIndex" in vs_path.read_text(encoding="utf-8")
print("OK v153 proyecto: VOD 14d estrictos + barra generos + reproductor fluido + Canales + 5 recientes + guia transparente limpia.")

print("LISTO: proyecto actualizado con v152 + v153 (24 archivos modificados).")
