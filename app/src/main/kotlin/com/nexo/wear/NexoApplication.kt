package com.nexo.wear

import android.app.Application

/**
 * Punto de entrada de NEXO.
 *
 * Crea el contenedor de dependencias manual (sin frameworks de inyección) y arranca el núcleo en
 * segundo plano. Ninguna inicialización bloquea el hilo principal.
 */
class NexoApplication : Application() {

    lateinit var container: NexoContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = NexoContainer(this).also { it.start() }
    }
}
