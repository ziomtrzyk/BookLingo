package com.booklingo

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.booklingo.data.Book
import com.booklingo.ui.library.LibraryScreen
import com.booklingo.ui.reader.TextReaderScreen
import com.booklingo.ui.theme.BookLingoTheme
import java.net.URLDecoder
import java.net.URLEncoder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BookLingoTheme {
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = "library") {

                    composable("library") {
                        LibraryScreen(
                            onOpenBook = { book ->
                                val encodedUri = URLEncoder.encode(book.uri.toString(), "UTF-8")
                                val encodedTitle = URLEncoder.encode(book.title, "UTF-8")
                                navController.navigate("reader/${book.id}/$encodedUri/$encodedTitle")
                            }
                        )
                    }

                    composable(
                        route = "reader/{bookId}/{uri}/{title}",
                        arguments = listOf(
                            navArgument("bookId") { type = NavType.StringType },
                            navArgument("uri")    { type = NavType.StringType },
                            navArgument("title")  { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val bookId = backStackEntry.arguments?.getString("bookId") ?: ""
                        val uriStr = URLDecoder.decode(backStackEntry.arguments?.getString("uri") ?: "", "UTF-8")
                        val title  = URLDecoder.decode(backStackEntry.arguments?.getString("title") ?: "", "UTF-8")
                        TextReaderScreen(
                            book = Book(id = bookId, title = title, uri = Uri.parse(uriStr)),
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
