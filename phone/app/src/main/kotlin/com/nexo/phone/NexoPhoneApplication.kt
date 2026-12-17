package com.nexo.phone

import android.app.Application
import com.nexo.core.communication.PeerKind
import com.nexo.wearable.WearableDataLayerTransport

class NexoPhoneApplication : Application() {
    val wearableTransport by lazy { WearableDataLayerTransport(this, PeerKind.PHONE, PeerKind.WATCH) }
    lateinit var localStore: PhoneLocalStore
        private set

    override fun onCreate() {
        super.onCreate()
        localStore = PhoneLocalStore(this)
    }
}
