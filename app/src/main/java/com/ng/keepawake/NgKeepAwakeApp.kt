package com.ng.keepawake

import android.app.Application
import com.ng.keepawake.data.KeepAwakeRepository

class NgKeepAwakeApp : Application() {
    val repository: KeepAwakeRepository by lazy { KeepAwakeRepository(this) }
}
