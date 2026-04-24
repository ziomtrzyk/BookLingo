package com.booklingo.ui.reader

import android.app.Application
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.booklingo.data.Book
import com.booklingo.data.ProgressRepository
import com.booklingo.data.ReadingProgress
import com.booklingo.ui.theme.BookLingoColors
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

// ── Stan ──────────────────────────────────────────────────────────────────────

data class TextReaderState(
    val isLoading: Boolean = true,
    val pages: List<String> = emptyList(),
    val currentPage: Int = 0,
    val errorMessage: String? = null,
    val selectedWord: String = "",
    val translation: String = "",
    val isTranslating: Boolean = false,
    val showTranslation: Boolean = false,
    val bookmarkSaved: Boolean = false
)

// ── ViewModel ─────────────────────────────────────────────────────────────────

class TextReaderViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ProgressRepository(app)
    private val _state = MutableStateFlow(TextReaderState())
    val state = _state.asStateFlow()
    private var bookId = ""

    fun init(book: Book) {
        bookId = book.id
        PDFBoxResourceLoader.init(getApplication())
        loadText(book)
        viewModelScope.launch {
            repo.getProgress(bookId).collect { progress ->
                if (progress.currentPage > 0 && _state.value.pages.isNotEmpty()) {
                    _state.value = _state.value.copy(currentPage = progress.currentPage)
                }
            }
        }
    }

    private fun loadText(book: Book) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val inputStream = context.contentResolver.openInputStream(book.uri)
                    ?: java.io.FileInputStream(book.uri.path!!)

                val doc = PDDocument.load(inputStream)
                val stripper = PDFTextStripper()
                val fullText = stripper.getText(doc)
                doc.close()

                // Podziel tekst na strony (~500 słów na stronę)
                val words = fullText.split(" ")
                val pages = words.chunked(500).map { it.joinToString(" ") }

                _state.value = _state.value.copy(
                    isLoading = false,
                    pages = pages
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = "Błąd wczytywania: ${e.message}"
                )
            }
        }
    }

    fun nextPage() {
        val next = (_state.value.currentPage + 1).coerceAtMost(_state.value.pages.size - 1)
        _state.value = _state.value.copy(currentPage = next)
        savePage(next)
    }

    fun prevPage() {
        val prev = (_state.value.currentPage - 1).coerceAtLeast(0)
        _state.value = _state.value.copy(currentPage = prev)
        savePage(prev)
    }

    private fun savePage(page: Int) {
        viewModelScope.launch {
            repo.saveProgress(ReadingProgress(bookId, page, _state.value.pages.size))
        }
    }

    fun saveBookmark() {
        viewModelScope.launch {
            repo.saveProgress(ReadingProgress(bookId, _state.value.currentPage, _state.value.pages.size))
            _state.value = _state.value.copy(bookmarkSaved = true)
            kotlinx.coroutines.delay(2000)
            _state.value = _state.value.copy(bookmarkSaved = false)
        }
    }

    fun translateWord(word: String) {
        // Wyczyść słowo z interpunkcji
        val clean = word.trim().replace(Regex("[^a-zA-ZąćęłńóśźżĄĆĘŁŃÓŚŹŻ]"), "")
        if (clean.length < 2) return

        _state.value = _state.value.copy(
            selectedWord = clean,
            translation = "",
            isTranslating = true,
            showTranslation = true
        )

        viewModelScope.launch(Dispatchers.IO) {
            try {
                // MyMemory API — darmowe tłumaczenie bez klucza
                val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
                val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=en|pl"
                val response = URL(url).readText()
                val json = JSONObject(response)
                val translated = json
                    .getJSONObject("responseData")
                    .getString("translatedText")

                _state.value = _state.value.copy(
                    translation = translated,
                    isTranslating = false
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    translation = "Błąd tłumaczenia",
                    isTranslating = false
                )
            }
        }
    }

    fun dismissTranslation() {
        _state.value = _state.value.copy(showTranslation = false, selectedWord = "", translation = "")
    }
}

// ── Ekran ─────────────────────────────────────────────────────────────────────

@Composable
fun TextReaderScreen(
    book: Book,
    onBack: () -> Unit,
    vm: TextReaderViewModel = viewModel()
) {
    val state by vm.state.collectAsState()

    LaunchedEffect(book.id) { vm.init(book) }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFAF8F4))) {

        // Top bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .windowInsetsPadding(WindowInsets.statusBars),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Wróć")
                }
                Text(
                    text = book.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                IconButton(onClick = { vm.saveBookmark() }) {
                    Icon(Icons.Outlined.Bookmark, "Zakładka")
                }
            }
        }

        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = BookLingoColors.Green700)
                    Spacer(Modifier.height(16.dp))
                    Text("Wczytywanie tekstu...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            state.errorMessage != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Wróć") }
                }
            }
            state.pages.isNotEmpty() -> {
                val pageText = state.pages[state.currentPage]
                val words = pageText.split(" ")

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 72.dp, bottom = 100.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    // Renderuj tekst słowo po słowie
                    item {
                        Spacer(Modifier.height(16.dp))
                        FlowText(
                            words = words,
                            selectedWord = state.selectedWord,
                            onWordClick = { vm.translateWord(it) }
                        )
                        Spacer(Modifier.height(24.dp))
                    }
                }

                // Nawigacja stron na dole
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .padding(bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = { vm.prevPage() },
                            enabled = state.currentPage > 0
                        ) {
                            Text("← Poprzednia")
                        }

                        Text(
                            text = "${state.currentPage + 1} / ${state.pages.size}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        TextButton(
                            onClick = { vm.nextPage() },
                            enabled = state.currentPage < state.pages.size - 1
                        ) {
                            Text("Następna →")
                        }
                    }
                }
            }
        }

        // Popup tłumaczenia
        if (state.showTranslation) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f))
                    .clickable { vm.dismissTranslation() },
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .padding(32.dp)
                        .fillMaxWidth()
                        .clickable { /* nie zamykaj po kliknięciu karty */ },
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.selectedWord,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "EN → PL",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        Spacer(Modifier.height(16.dp))

                        if (state.isTranslating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = BookLingoColors.Green700,
                                strokeWidth = 3.dp
                            )
                        } else {
                            Text(
                                text = state.translation,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Medium,
                                color = BookLingoColors.Green700,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(20.dp))
                        TextButton(onClick = { vm.dismissTranslation() }) {
                            Text("Zamknij", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Toast zakładka
        AnimatedVisibility(
            visible = state.bookmarkSaved,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = BookLingoColors.Green700.copy(alpha = 0.92f)
            ) {
                Text(
                    "🔖 Zakładka zapisana",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

// ── Tekst z klikalnymi słowami ────────────────────────────────────────────────

@Composable
fun FlowText(
    words: List<String>,
    selectedWord: String,
    onWordClick: (String) -> Unit
) {
    val cleanSelected = selectedWord.trim().lowercase()

    // Budujemy tekst akapitami
    val paragraphs = words.joinToString(" ")
        .split("\n")
        .filter { it.isNotBlank() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        paragraphs.forEach { paragraph ->
            val paraWords = paragraph.trim().split(" ").filter { it.isNotBlank() }
            WordRow(words = paraWords, selectedWord = cleanSelected, onWordClick = onWordClick)
        }
    }
}

@Composable
fun WordRow(
    words: List<String>,
    selectedWord: String,
    onWordClick: (String) -> Unit
) {
    // Używamy Text z AnnotatedString dla całego akapitu
    // ale każde słowo jest osobnym klikniętym elementem
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        words.forEach { word ->
            val clean = word.trim().replace(Regex("[^a-zA-ZąćęłńóśźżĄĆĘŁŃÓŚŹŻ]"), "").lowercase()
            val isSelected = clean == selectedWord && clean.length > 1
            val isClickable = clean.length > 1

            Box(
                modifier = Modifier
                    .padding(end = 4.dp, bottom = 4.dp)
                    .then(
                        if (isSelected) Modifier.background(
                            BookLingoColors.Green100,
                            RoundedCornerShape(4.dp)
                        ) else Modifier
                    )
                    .then(
                        if (isClickable) Modifier.clickable { onWordClick(word) }
                        else Modifier
                    )
                    .padding(horizontal = if (isSelected) 4.dp else 0.dp, vertical = if (isSelected) 2.dp else 0.dp)
            ) {
                Text(
                    text = word,
                    fontSize = 18.sp,
                    lineHeight = 28.sp,
                    fontFamily = FontFamily.Serif,
                    color = if (isSelected) BookLingoColors.Green700
                    else MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}
