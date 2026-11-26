package com.autokokpit.player.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.autokokpit.player.player.AutoKokpitController

class AutoKokpitCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return AutoKokpitSession()
    }
}

class AutoKokpitSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                // Kontak kapandığında veya Android Auto bağlantısı kesildiğinde
                // IPTV hattını anında kapat ve park konumunu kaydet.
                AutoKokpitController.getInstance(carContext).onCarSessionEnded()
            }
        })
        return AutoKokpitPlayerScreen(carContext)
    }
}
