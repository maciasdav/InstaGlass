package com.maciasdxv.igglass.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maciasdxv.igglass.BuildConfig
import androidx.compose.material3.Text as M3Text
import top.yukonga.miuix.kmp.basic.Text as MiuixText

private const val IG_PACKAGE = "com.instagram.android"

/**
 * La tarjeta de estado. Activa: la de "Working" del gestor de KernelSU en
 * Miuix (verde, con un check enorme asomando por la esquina), igual en los
 * dos estilos y sin animaciones. Tocarla abre Instagram.
 *
 * "Activa" solo significa que el módulo está habilitado en LSPosed / Vector
 * (ver [SettingsStore]): no que Instagram esté en su scope ni que el hook haya
 * cargado allí. Por eso dice "Enabled" y debajo recuerda lo que suele faltar.
 */
@Composable
internal fun StatusCard(active: Boolean) {
    val context = LocalContext.current
    val igVersion = remember { instagramVersion(context) }
    val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openInstagram: () -> Unit = {
        context.packageManager.getLaunchIntentForPackage(IG_PACKAGE)?.let(context::startActivity)
    }
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    val shape = RoundedCornerShape(if (miuix) 16.dp else 24.dp)
    val card = Modifier
        .padding(horizontal = if (miuix) 12.dp else 16.dp)
        .padding(bottom = 12.dp)
        .fillMaxWidth()
        .clip(shape)
    // Sin indicación ni inclinación: la tarjeta no se anima.
    val click = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = openInstagram,
    )
    if (!active) {
        NotActiveCard(card)
        return
    }
    Column {
        WorkingCard(card.then(click), version, igVersion)
        Box(Modifier.padding(horizontal = if (miuix) 24.dp else 28.dp).padding(bottom = 12.dp)) {
            CardText(
                if (igVersion == null) {
                    "The official Instagram app (com.instagram.android) isn't installed. " +
                        "InstaGlass only works with it, not with Lite, clones or mods."
                } else {
                    "No glass bar in Instagram? Tick Instagram in InstaGlass's scope, " +
                        "then force-stop Instagram and open it again."
                },
                13.sp,
                FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun WorkingCard(modifier: Modifier, version: String, igVersion: String?) {
    val dark = LocalDarkTheme.current
    val dynamic = LocalDynamicColor.current
    val container = when {
        dynamic -> Palette.container
        dark -> Color(0xFF1A3825)
        else -> Color(0xFFDFFAE4)
    }
    Box(modifier.height(116.dp).background(container)) {
        // El check enorme, asomando por la esquina inferior derecha.
        Box(
            modifier = Modifier.fillMaxSize().offset(27.dp, 31.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                tint = if (dynamic) Palette.primary.copy(alpha = 0.8f) else Color(0xFF36D167),
                modifier = Modifier.size(110.dp),
            )
        }
        if (igVersion != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(16.dp, 10.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                CardText("Instagram $igVersion", 16.sp, FontWeight.Medium)
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp, 14.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            Column {
                CardText("Module enabled", 22.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(1.dp))
                CardText("Version: $version", 15.sp, FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun NotActiveCard(modifier: Modifier) {
    Row(
        modifier.background(Palette.error).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning)
        Spacer(Modifier.width(12.dp))
        Column {
            CardText("Not activated", 18.sp, FontWeight.SemiBold)
            CardText(
                "Enable InstaGlass in LSPosed / Vector and tick Instagram in its scope. " +
                    "Right after installing or updating, close this app and open it again.",
                14.sp,
                FontWeight.Normal,
            )
        }
    }
}

/** Texto de la tarjeta con el mismo tamaño en Miuix y en Material 3. */
@Composable
private fun CardText(text: String, size: TextUnit, weight: FontWeight) {
    val color = Palette.onSurface
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(text, fontSize = size, fontWeight = weight, color = color)
    } else {
        M3Text(text, fontSize = size, fontWeight = weight, color = color)
    }
}

/** La versión de Instagram instalada (sin el sufijo de compilación), o null si no está. */
private fun instagramVersion(context: Context): String? = try {
    context.packageManager.getPackageInfo(IG_PACKAGE, 0).versionName
        ?.split('.')?.take(3)?.joinToString(".")
} catch (e: PackageManager.NameNotFoundException) {
    null
}
