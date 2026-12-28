package com.stellar.musicplayer.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/** Widget grande: portada arriba, info y controles abajo. */
class StellarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.pushIdle(context)
    }
}

/** Widget compacto: portada a la izquierda, título, controles y línea de tiempo. */
class StellarWidgetSmallProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.pushIdle(context)
    }
}
