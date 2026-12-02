package it.kore.training.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import it.kore.training.R

// La lince di KORE compare solo nel benvenuto, nel nuovo record e nel rientro dopo una pausa.

private val LynxTileBg = Color(0xFF181818)

/** True when the user turned animations off (Accessibility → Remove animations). */
@Composable
private fun animationsOff(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Lince che saluta: animata da Android 9 in poi, ferma prima o se le animazioni sono disattivate. */
@Composable
fun LynxWave(modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val shape = RoundedCornerShape(size * 0.16f)
    val box = modifier.size(size).clip(shape).background(LynxTileBg)
        .semantics { contentDescription = "La lince di KORE saluta con la zampa" }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !animationsOff()) {
        AndroidView(
            modifier = box,
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    val src = ImageDecoder.createSource(ctx.resources, R.raw.lince_saluto)
                    val d = ImageDecoder.decodeDrawable(src)
                    setImageDrawable(d)
                    if (d is AnimatedImageDrawable) {
                        d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        d.start()
                    }
                }
            }
        )
    } else {
        Image(painterResource(R.drawable.lince_saluto_ferma), null, box, contentScale = ContentScale.Fit)
    }
}

/** Muso della lince (stessa immagine dell'icona). */
@Composable
fun LynxFace(modifier: Modifier = Modifier, size: Dp = 64.dp, description: String? = null) {
    Image(
        painterResource(R.drawable.lince_muso), description,
        modifier.size(size).clip(RoundedCornerShape(size * 0.22f)),
        contentScale = ContentScale.Crop
    )
}

/** Muso della lince con la coppa: per il nuovo record. */
@Composable
fun LynxRecord(size: Dp = 88.dp) {
    Box {
        LynxFace(size = size, description = "La lince di KORE festeggia il record")
        Box(
            Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).size(34.dp).clip(CircleShape).background(K.Accent),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.EmojiEvents, null, Modifier.size(18.dp), tint = Color(0xFF1B1209)) }
    }
}
