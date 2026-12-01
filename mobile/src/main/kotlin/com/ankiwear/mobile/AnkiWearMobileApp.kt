package com.ankiwear.mobile

import android.app.Application
import com.ankiwear.mobile.anki.AnkiDroidBridge
import com.ankiwear.mobile.data.MobileSyncStore
import com.ankiwear.mobile.sync.PhoneSyncManager

class AnkiWearMobileApp : Application() {

    val ankiBridge: AnkiDroidBridge by lazy { AnkiDroidBridge(this) }
    val syncStore: MobileSyncStore by lazy { MobileSyncStore(this) }
    val syncManager: PhoneSyncManager by lazy {
        PhoneSyncManager(
            context = this,
            ankiBridge = ankiBridge,
            store = syncStore
        )
    }
}
