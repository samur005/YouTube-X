package com.samur005.youtubex.ui.screens

import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.samur005.youtubex.web.WebPlayerController

/** Область веб-плеера YouTube внутри страницы видео. */
@Composable
fun WebPlayerSurface(controller: WebPlayerController, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            controller.currentActivity = ctx.findActivityCompat()
            FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                controller.attach(this)
            }
        },
        update = { container -> controller.attach(container) },
        modifier = modifier.fillMaxSize().background(Color.Black)
    )
}

private fun android.content.Context.findActivityCompat(): android.app.Activity? =
    com.samur005.youtubex.web.findActivity(this)

/** Пояснение под видео в режиме веб-плеера и ограничения этого режима. */
@Composable
fun WebPlayerNotice(onRetryNative: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        Text(
            text = "Видео открыто в веб-плеере YouTube",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "YouTube потребовал вход или проверку для обычного плеера с этого IP-адреса, поэтому используется страница YouTube с вашим входом. " +
                "Если YouTube покажет проверку, пройдите её здесь же.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "В этом режиме недоступны: фоновое воспроизведение (при сворачивании приложения видео ставится на паузу), " +
                "скачивание, пропуск вставок SponsorBlock, выбор качества и скорости в приложении, жесты плеера. " +
                "Качество и скорость можно менять в самом плеере YouTube. Рекламу YouTube веб-плеер может показывать.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRetryNative) { Text("Попробовать обычный плеер") }
        }
    }
}

/** Кнопки для ошибки «нужен вход». */
@Composable
fun SignInRequiredActions(onSignIn: () -> Unit, onRetry: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Button(onClick = onSignIn) { Text("Войти в аккаунт") }
        TextButton(onClick = onRetry) { Text("Повторить") }
    }
}
