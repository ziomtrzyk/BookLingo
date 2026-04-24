package com.booklingo.ui.reader

import android.app.Application
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.booklingo.data.Book
import com.booklingo.data.ProgressRepository
import com.booklingo.data.ReadingProgress
import com.booklingo.ui.theme.BookLingoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── Stan ──────────────────────────────────────────────────────────────────────

data class ReaderState(
    val isLoading: Boolean = true,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val savedPage: Int = 0,
    val showControls: Boolean = true,
    val bookmarkSaved: Boolean = false,
    val errorMessage: String? = null
)

// ── ViewModel ─────────────────────────────────────────────────────────────────

class ReaderViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ProgressRepository(app)
    private val _state = MutableStateFlow(ReaderState())
    val state = _state.asStateFlow()

    private var pdfRenderer: PdfRenderer? = null
    private var bookId: String = ""

    fun init(book: Book) {
        bookId = book.id
        viewModelScope.launch {
            repo.getProgress(bookId).collect { progress ->
                _state.value = _state.value.copy(savedPage = progress.currentPage)
            }
        }
        openPdf(book.uri)
    }

    private fun openPdf(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val fd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw Exception("Nie można otworzyć pliku")
                pdfRenderer = PdfRenderer(fd)
                _state.value = _state.value.copy(
                    isLoading = false,
                    totalPages = pdfRenderer!!.pageCount
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Nieznany błąd"
                )
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, widthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val renderer = pdfRenderer ?: return@withContext null
            if (pageIndex >= renderer.pageCount) return@withContext null
            val page = renderer.openPage(pageIndex)
            val ratio = widthPx.toFloat() / page.width
            val bitmap = Bitmap.createBitmap(widthPx, (page.height * ratio).toInt(), Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            bitmap
        }

    fun onPageVisible(pageIndex: Int) {
        _state.value = _state.value.copy(currentPage = pageIndex)
        viewModelScope.launch {
            repo.saveProgress(ReadingProgress(bookId, pageIndex, _state.value.totalPages))
        }
    }

    fun toggleControls() {
        _state.value = _state.value.copy(showControls = !_state.value.showControls)
    }

    fun saveBookmark() {
        viewModelScope.launch {
            repo.saveProgress(ReadingProgress(bookId, _state.value.currentPage, _state.value.totalPages))
            _state.value = _state.value.copy(bookmarkSaved = true)
            kotlinx.coroutines.delay(2000)
            _state.value = _state.value.copy(bookmarkSaved = false)
        }
    }

    override fun onCleared() {
        pdfRenderer?.close()
        super.onCleared()
    }
}

// ── Ekran readera ─────────────────────────────────────────────────────────────

@Composable
fun ReaderScreen(
    book: Book,
    onBack: () -> Unit,
    vm: ReaderViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(book.id) { vm.init(book) }

    LaunchedEffect(state.savedPage, state.totalPages) {
        if (state.totalPages > 0 && state.savedPage > 0) {
            listState.scrollToItem(state.savedPage)
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        vm.onPageVisible(listState.firstVisibleItemIndex)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFAF8F4))) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = BookLingoColors.Green700
                )
            }
            state.errorMessage != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Wróć") }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onTap = { vm.toggleControls() }) },
                    contentPadding = PaddingValues(
                        top = if (state.showControls) 72.dp else 0.dp,
                        bottom = if (state.showControls) 80.dp else 0.dp
                    )
                ) {
                    items(state.totalPages) { pageIndex ->
                        PdfPageItem(pageIndex = pageIndex, onRender = { width -> vm.renderPage(pageIndex, width) })
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.showControls,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            ReaderTopBar(title = book.title, onBack = onBack, onBookmark = { vm.saveBookmark() })
        }

        AnimatedVisibility(
            visible = state.showControls && state.totalPages > 0,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReaderBottomBar(currentPage = state.currentPage + 1, totalPages = state.totalPages)
        }

        AnimatedVisibility(
            visible = state.bookmarkSaved,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp)
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = BookLingoColors.Green700.copy(alpha = 0.92f)) {
                Text(
                    text = "🔖 Zakładka zapisana",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

// ── Strona PDF ────────────────────────────────────────────────────────────────

@Composable
fun PdfPageItem(pageIndex: Int, onRender: suspend (Int) -> Bitmap?) {
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    val screenWidth = LocalContext.current.resources.displayMetrics.widthPixels

    LaunchedEffect(pageIndex) { bitmap = onRender(screenWidth) }

    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Strona ${pageIndex + 1}",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = BookLingoColors.Green500)
            }
        }
    }
}

// ── Top Bar ───────────────────────────────────────────────────────────────────

@Composable
fun ReaderTopBar(title: String, onBack: () -> Unit, onBookmark: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .windowInsetsPadding(WindowInsets.statusBars),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Wróć", tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            IconButton(onClick = onBookmark) {
                Icon(Icons.Outlined.Bookmark, "Zakładka")
            }
        }
    }
}

// ── Bottom Bar ────────────────────────────────────────────────────────────────

@Composable
fun ReaderBottomBar(currentPage: Int, totalPages: Int) {
    val progress = if (totalPages > 0) currentPage.toFloat() / totalPages else 0f

    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("str. $currentPage", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                color = BookLingoColors.Green700,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
            Text(
                "${(progress * 100).toInt()}%",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(36.dp),
                textAlign = TextAlign.End
            )
        }
    }
}
