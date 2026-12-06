package com.maciasdxv.igglass

import android.content.Context
import android.content.pm.PackageManager

/**
 * Versión de Instagram instalada y lo que depende de ella.
 *
 * Instagram 452 trae su propia barra de pestañas flotante (en forma de
 * píldora, sin desenfoque), activada desde el servidor por MobileConfig.
 * Dentro de Instagram se detecta mirando la barra (ver TabBarGlass); la
 * versión solo la usa la vista previa de la app, que no puede ver eso.
 */
internal object InstagramVersion {

    const val PACKAGE = "com.instagram.android"

    /** Primera versión con la barra flotante propia de Instagram. */
    const val FLOATING_BAR_SINCE = 452

    /** Cuánto sube Instagram su barra flotante sobre la franja del sistema. */
    const val FLOATING_BAR_OFFSET_DP = 32f

    /** Versión principal (459 de 459.0.0.0.17), o null si no está instalado o no se puede leer. */
    fun major(context: Context): Int? = try {
        context.packageManager.getPackageInfo(PACKAGE, 0).versionName
            ?.substringBefore('.')?.toIntOrNull()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Separación base bajo la cápsula: la de la barra flotante de Instagram, o 0 en versiones anteriores. */
    fun baseBottomOffsetDp(context: Context): Float {
        val major = major(context) ?: return 0f
        return if (major >= FLOATING_BAR_SINCE) FLOATING_BAR_OFFSET_DP else 0f
    }
}
