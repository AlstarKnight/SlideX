package io.github.alstarknight.slidex

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The panel itself: swipeable pages of cards. A page is edited on the page (its cards, the pages and its look), and
 * each card in its settings, which open below the page.
 */
@Composable
fun PanelContent(
    store: ConfigStore,
    launcher: ItemLauncher,
    initialPage: Int,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val config by store.config.collectAsState()
    val switches by launcher.switches.collectAsState()
    var editingPage by remember { mutableStateOf(false) }
    // The settings of one card. While they are open, its page looks as it does when it is not edited.
    val sheet = remember { CardSheetState() }
    val pageEditing = editingPage && sheet.cardId == null
    var addingToCard by remember { mutableStateOf<String?>(null) }
    // The icon being renamed: its card's id and its index in the card.
    var renamingItem by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var editingAccent by remember { mutableStateOf<AccentEdit?>(null) }
    var showingDrawer by remember { mutableStateOf(false) }
    // The page whose scene apps are being picked.
    var pickingSceneApps by remember { mutableStateOf<Int?>(null) }
    val pagerState = rememberPagerState(initialPage.coerceIn(0, config.pages.lastIndex)) { config.pages.size }
    val scope = rememberCoroutineScope()
    val edges = remember(pagerState) { EdgeScroll(pagerState) { sheet.covers } }
    val drag = remember(edges) { CardDrag(store, pagerState, edges, scope) }
    // The look chosen in the settings; a page can have a look of its own on top of it.
    val baseTheme = LocalThemeExtras.current
    val appearance = LocalAppearance.current

    LaunchedEffect(Unit) { launcher.refreshSwitches() }
    if (drag.cardId != null) LaunchedEffect(drag) { drag.run() }
    BackHandler(enabled = editingPage || sheet.cardId != null) {
        if (sheet.cardId != null) sheet.close() else editingPage = false
    }
    LaunchedEffect(pagerState.currentPage) { sheet.close() }
    val focus = LocalFocusManager.current
    LaunchedEffect(sheet.cardId) { if (sheet.cardId != null) focus.clearFocus() }
    val openCard = sheet.cardId?.let(config::card)
    // While something is typed on a page, the keyboard takes the place of the settings.
    var typing by remember { mutableStateOf(false) }
    val keyboardUp = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current) > 0
    val sheetOpen = openCard != null && !(typing && keyboardUp)

    Box(
        Modifier
            .fillMaxSize()
            .holdsSheet(sheet),
    ) {
        // Every page brings its own background, which slides in and out with it.
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { typing = it.hasFocus }
                .then(edges.watchFinger)
                .then(drag.followFinger),
        ) { pageIndex ->
            val page = drag.preview(config).pages.getOrNull(pageIndex) ?: return@HorizontalPager
            val look = config.lookOf(page)
            PageTheme(look, baseTheme) {
                Box(Modifier.fillMaxSize()) {
                    PageBackground(look)
                    Column(
                        Modifier
                            .fillMaxSize()
                            .safeDrawingPadding(),
                    ) {
                        // Room for the header, which stays in place above the pages.
                        Spacer(Modifier.height(HEADER_HEIGHT))
                        if (pageEditing) {
                            var hint = stringResource(R.string.page_edit_hint)
                            if (config.pages.size > 1) hint += stringResource(R.string.page_edit_hint_pages)
                            OnColor(LocalPageColor.current) {
                                Text(
                                    hint,
                                    Modifier.padding(horizontal = 16.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // While the page is edited, every card takes a whole row, which leaves room for its buttons
                        // and lets it be dragged. A card of icons also does while those are edited.
                        fun units(card: Card): Int = when {
                            pageEditing || card is GridCard && sheet.editsContent(card) -> ROW_UNITS
                            else -> card.style.width.units
                        }
                        val rows = cardRows(page.cards, ::units)
                        val rowKeys = remember { RowKeys() }.of(rows, sheet.lastCardId)
                        val openRow = rows.indexOfFirst { row -> row.any { it.id == sheet.cardId } }
                        if (sheetOpen && openRow >= 0) {
                            val fromTop = with(LocalDensity.current) {
                                (appearance.panelPaddingDp.dp - OPEN_CARD_TOP).roundToPx()
                            }
                            LaunchedEffect(sheet.cardId, openRow) { edges.list(pageIndex).keepInView(openRow, fromTop) }
                        }
                        val density = LocalDensity.current
                        LazyColumn(
                            Modifier
                                .fillMaxSize()
                                .then(edges.watchList),
                            state = edges.list(pageIndex),
                            contentPadding = remember(appearance.panelPaddingDp, density) {
                                PagePadding(appearance.panelPaddingDp.dp) { with(density) { sheet.covers.toDp() } }
                            },
                            verticalArrangement = Arrangement.spacedBy(appearance.cardGapDp.dp),
                        ) {
                            itemsIndexed(rows, key = { i, _ -> rowKeys[i] }) { _, row ->
                                val dragged = row.first().id == drag.cardId
                                if (dragged) KeepItem()
                                CardRow(
                                    widths = row.map(::units),
                                    gap = appearance.cardGapDp.dp,
                                    modifier = when {
                                        dragged ->
                                            Modifier
                                                .zIndex(1f)
                                                .then(drag.underFinger)
                                        sheet.cardId == null -> Modifier.animateItem()
                                        // Cards that only go to another row would blink if they faded.
                                        else ->
                                            Modifier
                                                .zIndex(if (row.any { it.id == sheet.cardId }) 1f else 0f)
                                                .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    },
                                ) {
                                    row.forEach { card ->
                                        key(card.id) {
                                            PanelCard(
                                                card = card,
                                                mode = when {
                                                    pageEditing -> CardMode.PAGE_EDITED
                                                    sheet.cardId == null -> CardMode.USED
                                                    sheet.cardId != card.id -> CardMode.OTHER_OPEN
                                                    sheet.editsContent(card) -> CardMode.CONTENT_EDITED
                                                    else -> CardMode.OPEN
                                                },
                                                dragHandle = Modifier.pointerInput(card.id) {
                                                    detectDragGestures(
                                                        onDragStart = { drag.start(card.id, pageIndex) },
                                                        onDrag = { change, _ -> change.consume() },
                                                    )
                                                },
                                                edges = edges,
                                                switches = switches,
                                                onStartEditing = { sheet.open(card) },
                                                onLaunch = { item ->
                                                    when {
                                                        item is ActionItem && item.action == Action.APP_DRAWER ->
                                                            showingDrawer = true
                                                        !launcher.launch(item) -> onClose()
                                                    }
                                                },
                                                store = store,
                                                onAddItem = { addingToCard = card.id },
                                                onRenameItem = { index -> renamingItem = card.id to index },
                                                onClose = onClose,
                                                cardOpacity = 1f -
                                                    look.cardTransparency.coerceIn(TRANSPARENCY_RANGE) / 100f,
                                            )
                                        }
                                    }
                                }
                            }
                            if (page.cards.isEmpty() && !editingPage) {
                                item { EmptyPageHint() }
                            }
                            if (pageEditing) {
                                // A new card's settings open straight away.
                                fun addCard(card: Card) {
                                    store.update { it.addCard(pageIndex, card) }
                                    sheet.open(card)
                                }
                                item {
                                    PageEditor(
                                        canDelete = config.pages.size > 1,
                                        canMoveLeft = pageIndex > 0,
                                        canMoveRight = pageIndex < config.pages.size - 1,
                                        onAddGrid = { addCard(GridCard(ConfigStore.newId(), it)) },
                                        onAddNote = { addCard(NoteCard(ConfigStore.newId(), it)) },
                                        onAddText = { addCard(TextCard(ConfigStore.newId(), it)) },
                                        onAddHitokoto = { addCard(HitokotoCard(ConfigStore.newId(), it)) },
                                        onAddSystem = { kind, title ->
                                            addCard(SystemCard(ConfigStore.newId(), title, kind))
                                        },
                                        onAddUsage = { kind, title ->
                                            addCard(UsageCard(ConfigStore.newId(), title, kind))
                                        },
                                        onAddScreenTime = { addCard(ScreenTimeCard(ConfigStore.newId(), it)) },
                                        onAddWidget = {
                                            val intent = WidgetPickerActivity.intent(context, pageIndex)
                                            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            onClose()
                                        },
                                        onAddPage = {
                                            val before = pagerState.layoutInfo
                                            store.update { it.addPage() }
                                            scope.launch {
                                                // The pager scrolls no further than the pages it has laid out.
                                                snapshotFlow { pagerState.layoutInfo }.first { it !== before }
                                                pagerState.animateScrollToPage(config.pages.lastIndex)
                                            }
                                        },
                                        onDeletePage = {
                                            store.update { it.removePage(pageIndex) }
                                            store.deleteUnused()
                                        },
                                        onMovePage = { offset ->
                                            store.update { it.movePage(pageIndex, offset) }
                                            scope.launch { pagerState.scrollToPage(pageIndex + offset) }
                                        },
                                    )
                                }
                                item {
                                    PageStyleEditor(
                                        pageIndex,
                                        page.style,
                                        config.panelStyle,
                                        store,
                                        onEditAccent = { editingAccent = it },
                                    ) { panelWide ->
                                        val intent = BackgroundPickerActivity.intent(context, pageIndex, panelWide)
                                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        onClose()
                                    }
                                }
                                item { SceneEditor(page.sceneApps) { pickingSceneApps = pageIndex } }
                            }
                        }
                    }
                }
            }
        }
        // The header takes the look of the page in view.
        PageTheme(config.pages.getOrNull(pagerState.currentPage)?.let { config.lookOf(it) } ?: PageStyle(), baseTheme) {
            PanelHeader(
                pageLabel = if (config.pages.size > 1) "${pagerState.currentPage + 1} / ${config.pages.size}" else null,
                editing = editingPage || sheet.cardId != null,
                onToggleEditing = {
                    if (editingPage || sheet.cardId != null) {
                        editingPage = false
                        sheet.close()
                    } else {
                        editingPage = true
                    }
                },
                onOpenSettings = onOpenSettings,
            )
            CardSheet(sheet, openCard, sheetOpen, store, onEditAccent = { editingAccent = it })
        }
        if (showingDrawer) {
            AppDrawer(
                onLaunch = { app ->
                    launcher.launch(app)
                    onClose()
                },
                onDismiss = { showingDrawer = false },
            )
        }
        pickingSceneApps?.let { pageIndex ->
            val close = { pickingSceneApps = null }
            BackHandler(onBack = close)
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                AppChecklist(
                    title = stringResource(R.string.scene_apps),
                    selected = config.pages.getOrNull(pageIndex)?.sceneApps.orEmpty(),
                    onDone = { apps ->
                        store.update { it.setSceneApps(pageIndex, apps) }
                        close()
                    },
                    onDismiss = close,
                    modifier = Modifier.safeDrawingPadding(),
                )
            }
        }
        addingToCard?.let { cardId ->
            AddItemSheet(
                onAdd = { items ->
                    store.update { it.addItems(cardId, items) }
                    addingToCard = null
                },
                onDismiss = { addingToCard = null },
                inCard = config.gridCard(cardId)?.items.orEmpty(),
            )
        }
        renamingItem?.let { (cardId, index) ->
            val item = config.gridCard(cardId)?.items?.getOrNull(index)
            if (item != null) {
                RenameItemDialog(
                    label = item.label,
                    onRename = { label ->
                        store.update { it.renameItem(cardId, index, label) }
                        renamingItem = null
                    },
                    onDismiss = { renamingItem = null },
                )
            }
        }
        editingAccent?.let { edit -> AccentEditor(edit, inPanel = true) { editingAccent = null } }
    }
}

/** Asks for an icon's new name over the panel. */
@Composable
private fun RenameItemDialog(label: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(label) }
    PanelDialog(onDismiss) {
        Text(stringResource(R.string.item_rename), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onRename(text.trim()) }),
        )
        Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            TextButton(onClick = { onRename(text.trim()) }) { Text(stringResource(R.string.done)) }
        }
    }
}

/**
 * A dialog drawn over the panel. The panel is a window of the service's, which has no activity to open a dialog window
 * from: an AlertDialog or Dialog in the panel crashes the app.
 */
@Composable
fun PanelDialog(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier
                .fillMaxWidth()
                .padding(24.dp)
                // Taps on the card stay on it instead of closing it.
                .pointerInput(Unit) { detectTapGestures() },
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** The [space] around a page's cards, with room below them for what is [covered] by the settings of a card. */
private class PagePadding(private val space: Dp, private val covered: () -> Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = space
    override fun calculateTopPadding() = space
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = space
    override fun calculateBottomPadding(): Dp {
        val covered = covered()
        return maxOf(space, covered + minOf(covered, ABOVE_SHEET))
    }
}

/**
 * The keys of a page's rows of cards. A row keeps its key while that is one of its cards, or else its cards would all be
 * made anew. Where rows come together, the key is that of the card that is set: the list keeps its first row on the
 * screen in place by its key, and so that card does not move.
 */
private class RowKeys {
    private var last = emptyList<String>()

    fun of(rows: List<List<Card>>, setCard: String?): List<String> {
        last = rows.map { row ->
            val known = row.map { it.id }.filter { it in last }
            known.find { it == setCard } ?: known.firstOrNull() ?: row.first().id
        }
        return last
    }
}

/**
 * Scrolls to the [row] of a card whose settings open, to [fromTop] pixels below its top, or as close to that as the end
 * of the page lets it get. When the card grows there, the page moves up, or the settings would cover what is new.
 */
private suspend fun LazyListState.keepInView(row: Int, fromTop: Int) = coroutineScope {
    fun item() = layoutInfo.visibleItemsInfo.find { it.index == row }
    // A finger on the page ends only this.
    launch { animateScrollToItem(row, fromTop) }.join()
    snapshotFlow { item()?.size }.filterNotNull().distinctUntilChanged().drop(1).collect {
        val item = item() ?: return@collect
        val covered = item.offset + item.size - (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding)
        val above = item.offset + fromTop
        if (covered > 0 && above > 0) scrollBy(minOf(covered, above).toFloat())
    }
}

/** Space between the settings of a card and the last card above them. */
private val ABOVE_SHEET = 16.dp

/** Where a card goes when its settings open: so far below the title row above the pages. */
private val OPEN_CARD_TOP = 12.dp

/** The title row above the pages, with the page number and the edit and settings buttons. */
@Composable
private fun PanelHeader(
    pageLabel: String?,
    editing: Boolean,
    onToggleEditing: () -> Unit,
    onOpenSettings: () -> Unit,
) = OnColor(LocalPageColor.current) {
    val extras = LocalThemeExtras.current
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(HEADER_HEIGHT)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.app_name),
            style = extras.titleBrush?.let { MaterialTheme.typography.titleLarge.copy(brush = it) }
                ?: MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.weight(1f))
        if (pageLabel != null) {
            Text(
                pageLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToggleEditing) {
            Icon(
                if (editing) Icons.Default.Check else Icons.Default.Edit,
                contentDescription = stringResource(if (editing) R.string.edit_done else R.string.edit_start),
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.panel_open_settings))
        }
    }
}

private val HEADER_HEIGHT = 56.dp

/** The page's color (the theme's, or the one set in the settings) or picture, as see-through as the page is set. */
@Composable
private fun PageBackground(style: PageStyle) {
    val color = libraryBrush(LocalAppearance.current.backgroundColor)
        ?: SolidColor(MaterialTheme.colorScheme.surfaceContainer)
    val picture = style.background?.let { rememberBackground(it) }
    val opacity = 1f - style.backgroundTransparency.coerceIn(TRANSPARENCY_RANGE) / 100f
    Canvas(Modifier.fillMaxSize()) { drawPageBackground(color, picture, style.backgroundFit, opacity) }
}

@Composable
private fun EmptyPageHint() = OnColor(LocalPageColor.current) {
    Text(
        stringResource(R.string.panel_empty_page),
        Modifier.padding(16.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Cards side by side, each [widths] of the row's [ROW_UNITS] wide with [gap] between them, so that cards of the same
 * width line up from row to row. The cards are lined up at the top.
 */
@Composable
private fun CardRow(widths: List<Int>, gap: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val unit = (constraints.maxWidth + gapPx) / ROW_UNITS.toFloat()
        var left = 0f
        val placed = measurables.mapIndexed { i, measurable ->
            val width = (widths[i] * unit - gapPx).roundToInt().coerceAtLeast(0)
            val placeable = measurable.measure(Constraints(width, width, 0, constraints.maxHeight))
            (left.roundToInt() to placeable).also { left += widths[i] * unit }
        }
        layout(constraints.maxWidth, placed.maxOfOrNull { it.second.height } ?: 0) {
            placed.forEach { (x, placeable) -> placeable.place(x, 0) }
        }
    }
}

/** What a card on a page is there for at the moment. */
private enum class CardMode {
    /** For what it was made for. */
    USED,

    /** Its page is edited: its title row has buttons to edit, delete and move it. */
    PAGE_EDITED,

    /** Its settings are open, and it shows what they do. */
    OPEN,

    /** The same, and its icons or its text are edited in it. */
    CONTENT_EDITED,

    /** The settings of another card are open, and a tap on it opens its own instead. */
    OTHER_OPEN,
}

@Composable
private fun PanelCard(
    card: Card,
    mode: CardMode,
    dragHandle: Modifier,
    edges: EdgeScroll,
    switches: Set<Action>,
    /** Opens the card's settings. */
    onStartEditing: () -> Unit,
    onLaunch: (Item) -> Unit,
    store: ConfigStore,
    onAddItem: () -> Unit,
    onRenameItem: (index: Int) -> Unit,
    onClose: () -> Unit,
    cardOpacity: Float,
) {
    // The card's own padding, names and switch colors, over the ones set for all cards.
    val appearance = LocalAppearance.current.forCard(card.style)
    val padding = appearance.cardPaddingDp
    val shape = card.style.cornerRadiusDp?.let { RoundedCornerShape(it.coerceIn(CARD_RADIUS_RANGE).dp) }
        ?: MaterialTheme.shapes.medium
    val ownColor = libraryColor(card.style.color)
    val editOnTap = Modifier.clickable(
        onClickLabel = stringResource(R.string.card_edit),
        onClick = onStartEditing,
    )
    val open = mode == CardMode.OPEN || mode == CardMode.CONTENT_EDITED
    Box(Modifier.zIndex(if (open) 1f else 0f)) {
        if (card is TextCard && !card.cardBackground && mode != CardMode.PAGE_EDITED) {
            // A text card is only its text, straight on the page unless it asks for a card.
            OnColor(LocalPageColor.current) {
                CardText(card, mode, store, onStartEditing, Modifier.padding(horizontal = padding.dp))
            }
        } else {
            CompositionLocalProvider(LocalAppearance provides appearance) {
                // Taken here, as in the card the theme can be the other one, light or dark.
                val themeColor = MaterialTheme.colorScheme.surfaceContainerHighest
                val brush = remember(ownColor, themeColor) { ownColor?.brush() ?: SolidColor(themeColor) }
                OnCard(ownColor, cardOpacity) {
                    Card(
                        // The card's color is painted here, as it can be a gradient.
                        Modifier
                            .fillMaxWidth()
                            .background(brush, shape, cardOpacity),
                        shape = shape,
                        colors = CardDefaults.cardColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Column(Modifier.padding(horizontal = padding.dp, vertical = (padding * 2 / 3).dp)) {
                            val pageEditing = mode == CardMode.PAGE_EDITED
                            if (pageEditing || card.showTitle) {
                                CardHeader(card, pageEditing, dragHandle, onStartEditing, store)
                            }
                            // While the page is edited, a tap on a card's content edits the card. The content is
                            // covered for that, all but icons: they are dragged there. It is also covered while the
                            // card's settings are open, all but a note: it can still be written.
                            val cover = when {
                                pageEditing && card !is GridCard -> editOnTap
                                mode == CardMode.OPEN && card !is NoteCard -> Modifier.pointerInput(Unit) {}
                                else -> null
                            }
                            Box(Modifier.fillMaxWidth().then(if (pageEditing && cover == null) editOnTap else Modifier)) {
                                Column {
                                    TextsIn(libraryColor(card.style.textColor)) {
                                        CardBody(
                                            card, mode, edges, switches, onStartEditing, onLaunch, store, onAddItem,
                                            onRenameItem, onClose,
                                        )
                                    }
                                }
                                if (cover != null) Box(Modifier.matchParentSize().then(cover))
                            }
                        }
                    }
                }
            }
        }
        if (mode == CardMode.OTHER_OPEN) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .then(editOnTap),
            )
        }
        if (open) OpenCardRing(shape)
    }
}

/** The line around the card whose settings are open. It is drawn on the page around the card and takes no room. */
@Composable
private fun BoxScope.OpenCardRing(shape: CornerBasedShape) = OnColor(LocalPageColor.current) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .matchParentSize()
            .drawBehind {
                val line = 2.dp.toPx()
                val radius = shape.topStart.toPx(size, this).coerceAtMost(size.minDimension / 2)
                drawRoundRect(
                    color,
                    topLeft = Offset(-line / 2, -line / 2),
                    size = Size(size.width + line, size.height + line),
                    cornerRadius = CornerRadius(radius + line / 2),
                    style = Stroke(line),
                )
            },
    )
}

/** What a card shows under its title. */
@Composable
private fun CardBody(
    card: Card,
    mode: CardMode,
    edges: EdgeScroll,
    switches: Set<Action>,
    onStartEditing: () -> Unit,
    onLaunch: (Item) -> Unit,
    store: ConfigStore,
    onAddItem: () -> Unit,
    onRenameItem: (index: Int) -> Unit,
    onClose: () -> Unit,
) {
    when (card) {
        is GridCard -> {
            val editing = mode == CardMode.CONTENT_EDITED
            val pageEditing = mode == CardMode.PAGE_EDITED
            if (editing) Hint(stringResource(R.string.edit_drag_hint))
            ItemGrid(
                items = card.items,
                columns = card.columns,
                editing = editing,
                switches = switches,
                onLaunch = if (pageEditing) { _ -> onStartEditing() } else onLaunch,
                onRemove = { index -> store.update { it.removeItem(card.id, index) } },
                onAdd = onAddItem,
                onMove = { from, to -> store.update { it.moveItem(card.id, from, to) } },
                onEdit = onRenameItem,
                edges = edges.takeIf { editing || pageEditing },
                showLabels = card.showLabels,
                rowGap = card.rowGapDp.dp,
                columnGap = card.columnGapDp?.dp,
            )
        }
        is NoteCard -> NoteField(card, store)
        is TextCard -> CardText(card, mode, store, onStartEditing)
        is HitokotoCard -> HitokotoContent(onStartEditing)
        is SystemCard -> SystemCardContent(card, onClose)
        is UsageCard -> UsageCardContent(card, onLaunch, onClose)
        is ScreenTimeCard -> ScreenTimeContent(onLaunch, onClose)
        is WidgetCard -> WidgetCardContent(card, onClose)
    }
}

/** Recently or frequently used apps; asks for usage access first. */
@Composable
private fun UsageCardContent(card: UsageCard, onLaunch: (Item) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    if (!UsageApps.hasAccess(context)) {
        Box(Modifier.padding(bottom = 12.dp)) {
            PermissionHint(R.string.needs_usage_access) {
                context.startActivity(UsageApps.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                onClose()
            }
        }
        return
    }
    val count = card.columns * card.rows
    val list = rememberLoaded(card.kind to count) { UsageApps.load(context, card.kind, count) } ?: return
    if (list.isEmpty()) {
        Text(
            stringResource(R.string.usage_empty),
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    ItemGrid(
        items = list,
        columns = card.columns,
        editing = false,
        switches = emptySet(),
        onLaunch = onLaunch,
        onRemove = {},
        onAdd = {},
        showLabels = card.showLabels,
        rowGap = card.rowGapDp.dp,
        columnGap = card.columnGapDp?.dp,
    )
}

/** Another app's widget. When a tap on it opens an app, the panel closes to show it; its other buttons keep it open. */
@Composable
private fun WidgetCardContent(card: WidgetCard, onClose: () -> Unit) {
    val context = LocalContext.current
    val info = remember(card.widgetId) { AppWidgetManager.getInstance(context).getAppWidgetInfo(card.widgetId) }
    if (info == null) {
        Text(
            stringResource(R.string.widget_missing),
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val onOpenScreen by rememberUpdatedState(onClose)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(card.heightDp.dp)
            .padding(bottom = 8.dp),
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        AndroidView(
            factory = { WidgetHost.get(it).createView(WidgetContext(it) { onOpenScreen() }, card.widgetId, info) },
            modifier = Modifier.fillMaxSize(),
            update = { it.updateSize(width, height) },
        )
    }
}

/**
 * A card's title row, with buttons to edit, delete and move the card while its page is edited. A long press on the
 * title opens the card's settings, and then so does a tap.
 */
@Composable
private fun CardHeader(
    card: Card,
    pageEditing: Boolean,
    dragHandle: Modifier,
    onStartEditing: () -> Unit,
    store: ConfigStore,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            card.title,
            Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .pointerInput(pageEditing) {
                    detectTapGestures(
                        onLongPress = { onStartEditing() },
                        onTap = { if (pageEditing) onStartEditing() },
                    )
                }
                // Only as wide as the title, so that a gradient runs over it and not over the empty space beside it.
                .wrapContentWidth(Alignment.Start),
            style = MaterialTheme.typography.titleMedium.copy(brush = libraryBrush(card.style.titleColor)),
        )
        if (pageEditing) {
            SmallIconButton(painterResource(R.drawable.ic_action_tune), R.string.card_edit, onClick = onStartEditing)
            SmallIconButton(rememberVectorPainter(Icons.Default.Delete), R.string.card_delete) {
                store.update { it.removeCard(card.id) }
                if (card is WidgetCard) store.deleteUnused()
            }
            Icon(
                Icons.Default.Menu,
                contentDescription = stringResource(R.string.card_drag),
                modifier = dragHandle
                    .size(36.dp)
                    .padding(8.dp),
            )
        }
    }
}

@Composable
fun SmallIconButton(icon: Painter, description: Int, size: Dp = 36.dp, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size), enabled = enabled) {
        Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ItemGrid(
    items: List<Item>,
    columns: Int,
    /** Whether the icons have buttons to remove them, and a cell after them adds more. */
    editing: Boolean,
    switches: Set<Action>,
    onLaunch: (Item) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    /** Called with an icon's index when it is tapped in edit mode. */
    onEdit: (Int) -> Unit = {},
    /** Scrolls the page while an icon is dragged; null when the icons stay where they are. */
    edges: EdgeScroll? = null,
    showLabels: Boolean = true,
    rowGap: Dp = DEFAULT_ROW_GAP.dp,
    /** Space between icons side by side, the icons filling the rest of their cells; null sizes them by [columns]. */
    columnGap: Dp? = null,
) {
    // With [edges] an icon can be long-pressed and dragged: dragFrom is its index, dragOffset how far it has moved.
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
    val itemCount by rememberUpdatedState(items.size)
    val move by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current

    // Cells are indexes into items; -1 is the "add" cell shown in edit mode.
    val cellCount = items.size + if (editing) 1 else 0
    if (cellCount == 0) {
        Text(
            stringResource(R.string.card_empty),
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    fun cellWidth() = gridSize.width.toFloat() / columns
    fun cellHeight(): Float {
        val rows = (itemCount + (if (editing) 1 else 0) + columns - 1) / columns
        return gridSize.height.toFloat() / rows
    }
    fun cellAt(index: Int) = Offset(index % columns * cellWidth(), index / columns * cellHeight())
    fun dropIndex(from: Int) =
        gridDropIndex(from, dragOffset.x, dragOffset.y, cellWidth(), cellHeight(), columns, itemCount)

    val from = dragFrom
    val target = from?.let(::dropIndex)
    val order = if (from != null && target != null) items.indices.toList().move(from, target) else items.indices.toList()
    val cells = order + if (editing) listOf(-1) else emptyList()
    // Each cell takes half the gap above and below its icon, so rows stay equally tall for dragging.
    val cellPadding = rowGap / 2
    val dragModifier = if (edges == null) Modifier else Modifier.pointerInput(columns, editing) {
        detectDragGesturesAfterLongPress(
            onDragStart = { position ->
                val index = (position.y / cellHeight()).toInt() * columns + (position.x / cellWidth()).toInt()
                if (index in 0 until itemCount) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    dragFrom = index
                    dragOffset = Offset.Zero
                }
            },
            onDragEnd = {
                dragFrom?.let { start ->
                    val end = dropIndex(start)
                    if (end != start) move(start, end)
                }
                dragFrom = null
            },
            onDragCancel = { dragFrom = null },
            onDrag = { change, amount ->
                if (dragFrom != null) {
                    change.consume()
                    dragOffset += amount
                }
            },
        )
    }
    if (edges != null && from != null) {
        LaunchedEffect(edges) {
            // The page moves away under the icon, on to rows that were off the screen.
            edges.whileDragging(
                canScroll = { down ->
                    val y = cellAt(from).y + dragOffset.y
                    if (down) y < gridSize.height - cellHeight() else y > 0
                },
            ) { scrolled -> dragOffset += Offset(0f, scrolled) }
        }
    }
    BoxWithConstraints {
        val iconSize = gridIconSize(maxWidth / columns, columns, columnGap, LocalAppearance.current.iconSizeDp?.dp)
        Column(
            Modifier
                .onSizeChanged { gridSize = it }
                .then(dragModifier),
        ) {
            cells.chunked(columns).forEachIndexed { rowIndex, row ->
                // The dragged icon's row is drawn last so the icon stays above the other rows.
                val holdsDragged = from != null && from in row
                Row(Modifier.zIndex(if (holdsDragged) 1f else 0f)) {
                    row.forEachIndexed { columnIndex, index ->
                        val cellModifier = Modifier.weight(1f)
                        if (index < 0) {
                            AddCell(iconSize, cellPadding, onAdd, cellModifier)
                        } else {
                            val item = items[index]
                            val action = (item as? ActionItem)?.action
                            val dragged = index == from
                            ItemCell(
                                item = item,
                                iconSize = iconSize,
                                switchedOn = action?.takeIf { it in SWITCH_ACTIONS }?.let { it in switches },
                                editing = editing,
                                showLabel = showLabels,
                                verticalPadding = cellPadding,
                                onClick = {
                                    when {
                                        // Letting go of an icon picked up to drag is not a tap on it.
                                        dragFrom != null -> {}
                                        editing -> onEdit(index)
                                        else -> onLaunch(item)
                                    }
                                },
                                onRemove = { onRemove(index) },
                                modifier = if (!dragged) cellModifier else {
                                    // Drawn in the cell it would drop into, shifted back under the finger.
                                    val shift = cellAt(index) + dragOffset - cellAt(rowIndex * columns + columnIndex)
                                    cellModifier
                                        .zIndex(1f)
                                        .graphicsLayer {
                                            translationX = shift.x
                                            translationY = shift.y
                                            scaleX = DRAG_SCALE
                                            scaleY = DRAG_SCALE
                                        }
                                },
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val DRAG_SCALE = 1.1f

/**
 * Icons fill their cells but for [columnGap]; without one they have the [size] set for all cards, or else one for the
 * number of [columns], made smaller to fit a narrow card.
 */
private fun gridIconSize(cellWidth: Dp, columns: Int, columnGap: Dp?, size: Dp?): Dp = when {
    columnGap != null -> (cellWidth - columnGap).coerceAtLeast(MIN_ICON_SIZE)
    size != null -> size.coerceAtMost(cellWidth - MIN_ICON_GAP)
    columns >= 6 -> 36.dp.coerceAtMost(cellWidth)
    columns == 5 -> 40.dp.coerceAtMost(cellWidth)
    else -> 44.dp.coerceAtMost(cellWidth)
}

private val MIN_ICON_SIZE = 16.dp
private val MIN_ICON_GAP = 4.dp

@Composable
private fun ItemCell(
    item: Item,
    iconSize: Dp,
    switchedOn: Boolean?,
    editing: Boolean,
    showLabel: Boolean,
    verticalPadding: Dp,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = verticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ItemIcon(item, iconSize, switchedOn)
            if (editing) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.item_remove),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onError,
                    )
                }
            }
        }
        if (showLabel) {
            Text(
                item.label,
                Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = LocalAppearance.current.labelSizeSp.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AddCell(iconSize: Dp, verticalPadding: Dp, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = verticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(iconSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(badgeSymbolSize(iconSize)))
        }
        Text(
            stringResource(R.string.item_add),
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * App or link icon when one can be loaded, otherwise a round badge with a symbol or the label's first letter.
 * [switchedOn] colors a switch's badge by its state; null shows the plain badge.
 */
@Composable
fun ItemIcon(item: Item, size: Dp, switchedOn: Boolean? = null) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val key = InstalledApps.iconKey(item)
    val bitmap by produceState(key?.let { InstalledApps.cachedIcon(it, sizePx) }, key, sizePx) {
        // The state outlives a change of icon or size, so it starts over from the cache.
        value = key?.let { InstalledApps.cachedIcon(it, sizePx) }
        if (value == null && key != null) {
            value = withContext(Dispatchers.IO) {
                when (item) {
                    is AppItem -> InstalledApps.appIcon(context, item.packageName, item.activityName, sizePx)
                    is LinkItem -> InstalledApps.linkIcon(context, item.uri, sizePx)
                    is ActionItem -> null
                }
            }
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(loaded, contentDescription = null, modifier = Modifier.size(size))
    } else {
        BadgeIcon(item, size, switchedOn)
    }
}

/** Size of the symbol on a round badge: 24dp on the usual ones (32 to 44dp), in proportion on others. */
private fun badgeSymbolSize(badge: Dp): Dp = maxOf(minOf(24.dp, badge * 0.75f), badge * (24f / 44f))

@Composable
private fun BadgeIcon(item: Item, size: Dp, switchedOn: Boolean?) {
    val colors = MaterialTheme.colorScheme
    val extras = LocalThemeExtras.current
    val appearance = LocalAppearance.current
    // A color set for the card or in the settings, with a symbol that reads on it.
    @Composable
    fun custom(value: String?): Pair<Brush, Color>? =
        libraryColor(value)?.let { color -> remember(color) { color.brush() to contentColorOn(color) } }
    val (background, content) = when (switchedOn) {
        null -> SolidColor(colors.primaryContainer) to colors.onPrimaryContainer
        // A switch that is on shows the page's color, gradient and all.
        true -> custom(appearance.switchOnColor) ?: (extras.accentBrush to extras.onAccent)
        false -> custom(appearance.switchOffColor) ?: (SolidColor(colors.surfaceVariant) to colors.onSurfaceVariant)
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        val symbol = badgeSymbolSize(size)
        if (item is ActionItem) {
            Icon(painterResource(item.action.iconRes), contentDescription = null, Modifier.size(symbol), tint = content)
        } else {
            val style = MaterialTheme.typography.titleMedium
            Text(item.label.take(1), style = style.copy(color = content, fontSize = style.fontSize * (symbol / 24.dp)))
        }
    }
}

@Composable
private fun NoteField(card: NoteCard, store: ConfigStore) {
    var text by remember(card.id) { mutableStateOf(card.text) }
    TextField(
        value = text,
        onValueChange = {
            text = it
            store.update { c -> c.setNoteText(card.id, it) }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .cardHeight(card.heightDp),
        placeholder = {
            // In a color picked for the card's texts it is paler than what is written.
            val style = LocalTextStyle.current
            Text(stringResource(R.string.note_placeholder), style = style.copy(brush = style.brush, alpha = 0.6f))
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
    )
}

/** A fixed height, or the content's own height for [AUTO_HEIGHT]. */
private fun Modifier.cardHeight(heightDp: Int) = if (heightDp == AUTO_HEIGHT) this else height(heightDp.dp)

/**
 * A text card's text, in the card's size, style and color, or else the color of the text around it. A long press on it
 * opens the card's settings; while it is edited there, it is typed here, in its place.
 */
@Composable
private fun CardText(
    card: TextCard,
    mode: CardMode,
    store: ConfigStore,
    onStartEditing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editing = mode == CardMode.CONTENT_EDITED
    val typed = remember(editing) { TextFieldState(card.text) }
    if (editing) {
        LaunchedEffect(typed) {
            snapshotFlow { typed.text.toString() }.collect { text ->
                store.update { c -> c.updateTextCard(card.id) { it.copy(text = text) } }
            }
        }
    }
    val empty = if (editing) typed.text.isEmpty() else card.text.isEmpty()
    val brush = libraryBrush(card.color) ?: SolidColor(LocalContentColor.current)
    val style = cardTextStyle(card).copy(brush = brush)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(
        modifier
            .fillMaxWidth()
            .cardHeight(card.heightDp)
            .pointerInput(editing) {
                detectTapGestures(
                    onLongPress = { onStartEditing() },
                    onTap = {
                        if (editing) {
                            focus.requestFocus()
                            keyboard?.show()
                        }
                    },
                )
            },
        contentAlignment = if (card.centered && (editing || !empty)) Alignment.Center else Alignment.CenterStart,
    ) {
        if (empty) {
            Text(
                stringResource(if (editing) R.string.text_card_hint else R.string.text_card_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        // The text is only as wide as it is, so that a gradient runs over it and not over the empty space beside it.
        if (editing) {
            BasicTextField(
                typed,
                modifier = Modifier
                    .then(if (empty) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
                    .focusRequester(focus),
                textStyle = style,
                cursorBrush = SolidColor(LocalContentColor.current),
            )
        } else if (!empty) {
            Text(card.text, overflow = TextOverflow.Ellipsis, style = style)
        }
    }
}

@Composable
private fun cardTextStyle(card: TextCard) = MaterialTheme.typography.bodyLarge.copy(
    fontSize = card.textSize.sp,
    lineHeight = (card.textSize * 1.4f).sp,
    fontWeight = if (card.bold) FontWeight.Bold else FontWeight.Normal,
    fontStyle = if (card.italic) FontStyle.Italic else FontStyle.Normal,
    textAlign = if (card.centered) TextAlign.Center else TextAlign.Start,
)

/**
 * A sentence from hitokoto.cn and where it is from. It starts with the last one fetched while the app runs and asks
 * for a new one when that is a minute old; a tap asks for another, a long press opens the card's settings.
 */
@Composable
private fun HitokotoContent(onStartEditing: () -> Unit) {
    var sentence by remember { mutableStateOf(HitokotoCache.last) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun load() {
        if (loading) return
        loading = true
        failed = false
        scope.launch {
            val fetched = withContext(Dispatchers.IO) { fetchHitokoto() }
            if (fetched != null) {
                HitokotoCache.put(fetched, System.currentTimeMillis())
                sentence = fetched
            }
            failed = fetched == null
            loading = false
        }
    }
    LaunchedEffect(Unit) { if (HitokotoCache.isStale(System.currentTimeMillis())) load() }
    val hintStyle = MaterialTheme.typography.bodySmall
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onTap = { load() }, onLongPress = { onStartEditing() }) }
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val shown = sentence
        if (shown == null) {
            Text(
                stringResource(if (failed) R.string.hitokoto_failed else R.string.hitokoto_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = hintColor,
            )
        } else {
            Text(shown.hitokoto, style = MaterialTheme.typography.bodyLarge)
            shown.attribution()?.let {
                Text(it, Modifier.align(Alignment.End), style = hintStyle, color = hintColor, textAlign = TextAlign.End)
            }
            if (failed) Text(stringResource(R.string.hitokoto_failed), style = hintStyle, color = hintColor)
        }
    }
}

@Composable
private fun PageEditor(
    canDelete: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onAddGrid: (String) -> Unit,
    onAddNote: (String) -> Unit,
    onAddText: (String) -> Unit,
    onAddHitokoto: (String) -> Unit,
    onAddSystem: (SystemKind, String) -> Unit,
    onAddUsage: (UsageKind, String) -> Unit,
    onAddScreenTime: (String) -> Unit,
    onAddWidget: () -> Unit,
    onAddPage: () -> Unit,
    onDeletePage: () -> Unit,
    onMovePage: (Int) -> Unit,
) = OnColor(LocalPageColor.current) {
    val gridTitle = stringResource(R.string.new_grid_card_title)
    val noteTitle = stringResource(R.string.default_card_note)
    val textTitle = stringResource(R.string.default_card_text)
    val hitokotoTitle = stringResource(R.string.default_card_hitokoto)
    val systemTitles = SystemKind.entries.associateWith { stringResource(it.labelRes) }
    val recentTitle = stringResource(R.string.usage_recent)
    val frequentTitle = stringResource(R.string.usage_frequent)
    val screenTimeTitle = stringResource(R.string.default_card_screen_time)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ButtonRow(
            R.string.page_add_grid_card to { onAddGrid(gridTitle) },
            R.string.page_add_note_card to { onAddNote(noteTitle) },
        )
        SystemKind.entries.chunked(2).forEach { (first, second) ->
            ButtonRow(
                first.addLabelRes to { onAddSystem(first, systemTitles.getValue(first)) },
                second.addLabelRes to { onAddSystem(second, systemTitles.getValue(second)) },
            )
        }
        ButtonRow(
            R.string.page_add_recent_card to { onAddUsage(UsageKind.RECENT, recentTitle) },
            R.string.page_add_frequent_card to { onAddUsage(UsageKind.FREQUENT, frequentTitle) },
        )
        ButtonRow(
            R.string.page_add_text_card to { onAddText(textTitle) },
            R.string.page_add_hitokoto_card to { onAddHitokoto(hitokotoTitle) },
        )
        ButtonRow(
            R.string.page_add_screen_time_card to { onAddScreenTime(screenTimeTitle) },
            R.string.page_add_widget_card to onAddWidget,
        )
        ButtonRow(
            R.string.page_add to onAddPage,
            R.string.page_delete to onDeletePage.takeIf { canDelete },
        )
        ButtonRow(
            R.string.page_move_left to { onMovePage(-1) }.takeIf { canMoveLeft },
            R.string.page_move_right to { onMovePage(1) }.takeIf { canMoveRight },
        )
    }
}

private val SystemKind.addLabelRes: Int
    get() = when (this) {
        SystemKind.BATTERY -> R.string.page_add_battery_card
        SystemKind.BRIGHTNESS -> R.string.page_add_brightness_card
        SystemKind.VOLUME -> R.string.page_add_volume_card
        SystemKind.STORAGE -> R.string.page_add_storage_card
    }

/** Equal-width buttons; a null action shows the button disabled. */
@Composable
private fun ButtonRow(vararg buttons: Pair<Int, (() -> Unit)?>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.forEach { (label, action) ->
            OutlinedButton(
                onClick = { action?.invoke() },
                enabled = action != null,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = outlinedButtonColors(),
                border = outlinedButtonBorder(action != null),
            ) {
                Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
