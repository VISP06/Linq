package com.vishruth.linq.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.theme.LinqTheme

/** Root composable shared by Android and desktop. */
@Composable
fun App() {
    LinqTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = Strings.APP_NAME, style = MaterialTheme.typography.headlineLarge)
            }
        }
    }
}

@Preview
@Composable
private fun AppPreview() {
    App()
}
