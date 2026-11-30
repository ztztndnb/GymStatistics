package com.gymstatistics

import android.app.Application

class GymStatisticsApplication : Application() {
    internal val gymViewModel by lazy { GymViewModel(this) }
}
