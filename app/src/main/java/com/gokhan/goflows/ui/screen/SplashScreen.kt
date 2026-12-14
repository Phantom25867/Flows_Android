package com.gokhan.goflows.ui.screen

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.gokhan.goflows.R
import kotlinx.coroutines.delay

/**
 * Uygulamanın açılış ekranı: app_splash görseli tam ekran gösterilir. Görsel ekran oranına
 * göre kırpılır (logo ortada olduğu için kenarlardan yalnızca düz arka plan kesilir).
 * Arka plan rengi (splash_background) görselin rengiyle aynıdır; sistem açılış ekranından
 * geçiş fark edilmez.
 */
@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    val currentOnTimeout by rememberUpdatedState(onTimeout)
    var didTrigger by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (didTrigger) return@LaunchedEffect
        delay(1200)
        didTrigger = true
        currentOnTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorResource(R.color.splash_background))
    ) {
        Image(
            painter = painterResource(R.drawable.app_splash),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
