package br.bsp.tarefas

import android.app.Application
import android.util.Log

/** Guarda o último erro fatal para aparecer em Ajustes (ajuda a diagnosticar sem computador). */
class BspApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                getSharedPreferences("bsp_crash", MODE_PRIVATE).edit()
                    .putString("trace", java.util.Date().toString() + "\n" + Log.getStackTraceString(e))
                    .commit()
            } catch (_: Throwable) {
            }
            anterior?.uncaughtException(t, e)
        }
    }
}
