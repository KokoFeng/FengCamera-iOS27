@file:OptIn(ExperimentalFoundationApi::class)

package com.feng.camera27

import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun GalleryScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val list by produceState(emptyList<Item>()) { value = withContext(Dispatchers.IO) { Fx.items(ctx) } }
    var open by remember { mutableStateOf<Int?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val idx = open
        if (idx == null) {
            LazyVerticalGrid(
                GridCells.Fixed(3),
                contentPadding = PaddingValues(top = 96.dp, start = 2.dp, end = 2.dp, bottom = 24.dp)
            ) {
                items(list.size) { i ->
                    val m = list[i]
                    val bmp by produceState<ImageBitmap?>(null, m.uri) {
                        value = withContext(Dispatchers.IO) { Fx.thumb(ctx, m.uri, 300)?.asImageBitmap() }
                    }
                    Box(Modifier.padding(1.dp).aspectRatio(1f).background(Color(0xFF1C1C1E)).clickable { open = i }) {
                        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (m.live != null) Text("LIVE", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(6.dp))
                        if (m.video) Text("▶", color = Color.White, fontSize = 14.sp, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                    }
                }
            }
        } else {
            val pager = rememberPagerState(initialPage = idx) { list.size }
            HorizontalPager(pager, Modifier.fillMaxSize()) { p -> Viewer(list[p]) }
        }
        Box(
            Modifier.statusBarsPadding().padding(16.dp).size(44.dp).glass()
                .clickable { if (open == null) onBack() else open = null },
            Alignment.Center
        ) { Text("‹", color = Color.White, fontSize = 26.sp) }
        if (list.isEmpty()) Text("Belum ada foto", color = Color.White.copy(.6f), modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
fun Viewer(m: Item) {
    val ctx = LocalContext.current
    var play by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().pointerInput(m.uri) {
            if (m.live != null) detectTapGestures(onPress = { play = true; tryAwaitRelease(); play = false })
        },
        Alignment.Center
    ) {
        if (m.video) {
            Player(m.uri, m.speed, true, Modifier.fillMaxSize())
        } else {
            val bmp by produceState<ImageBitmap?>(null, m.uri) {
                value = withContext(Dispatchers.IO) {
                    try {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, m.uri)) { d, info, _ ->
                            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val s = maxOf(info.size.width, info.size.height) / 2000
                            if (s > 1) d.setTargetSampleSize(s)
                        }.asImageBitmap()
                    } catch (e: Exception) { null }
                }
            }
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (m.live != null) {
                AnimatedVisibility(play, enter = fadeIn(), exit = fadeOut()) {
                    Player(m.live, 1f, false, Modifier.fillMaxSize())
                }
                Text(
                    "LIVE", color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(20.dp)
                        .clip(RoundedCornerShape(50)).background(Color.Black.copy(.4f)).padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Text("Tahan layar untuk memutar", color = Color.White.copy(.6f), fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
            }
        }
    }
}

@Composable
fun Player(uri: Uri, speed: Float, loop: Boolean, modifier: Modifier) {
    AndroidView(factory = { c ->
        VideoView(c).apply {
            setVideoURI(uri)
            setOnPreparedListener { mp ->
                mp.isLooping = loop
                if (speed != 1f) mp.playbackParams = mp.playbackParams.setSpeed(speed)
                start()
            }
        }
    }, modifier = modifier)
}
