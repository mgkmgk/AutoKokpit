package com.autokokpit.player.car

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.autokokpit.player.R
import com.autokokpit.player.player.AutoKokpitController

class AutoKokpitPlayerScreen(carContext: CarContext) : Screen(carContext) {

    private val controller = AutoKokpitController.getInstance(carContext)

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            val surface = surfaceContainer.surface ?: return
            controller.onCarSurfaceAvailable(
                surface = surface,
                width = surfaceContainer.width,
                height = surfaceContainer.height,
                dpi = surfaceContainer.dpi
            )
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            controller.onCarSurfaceDestroyed()
        }

        override fun onClick(x: Float, y: Float) {
            controller.onCarSurfaceClick(x, y)
        }

        override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
            // Android Auto hızlı ardışık dokunuşları (klavyede hızlı harf yazarken) double-tap zoom (onScale) olarak gönderir;
            // ikinci harfin yutulmaması için doğrudan tıklama olarak da işle!
            if (scaleFactor >= 1.4f && focusX >= 0f && focusY >= 0f) {
                controller.onCarSurfaceClick(focusX, focusY)
            }
        }

        override fun onScroll(distanceX: Float, distanceY: Float) {
            controller.onCarSurfaceScroll(distanceX, distanceY)
        }

        override fun onFling(velocityX: Float, velocityY: Float) {
            controller.onCarSurfaceScroll(-velocityX * 0.10f, -velocityY * 0.10f)
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                controller.setCarUiInvalidator { invalidate() }
                controller.setCarPermissionRequester {
                    requestMicAndLocationFromCar()
                }
                controller.setCarSearchOpener { modeName ->
                    if (modeName == "IPTV") {
                        screenManager.push(ChannelSearchCarScreen(carContext))
                    } else {
                        screenManager.push(YouTubeCarSearchScreen(carContext))
                    }
                }
                controller.setCarMapSwitcher {
                    switchCarScreenToMaps()
                }
                controller.setCarAppFinisher {
                    carContext.finishCarApp()
                }
                runCatching {
                    carContext.getCarService(AppManager::class.java)
                        .setSurfaceCallback(surfaceCallback)
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                controller.setCarUiInvalidator(null)
                controller.setCarPermissionRequester(null)
                controller.setCarSearchOpener(null)
                controller.setCarMapSwitcher(null)
                controller.setCarAppFinisher(null)
            }
        })
    }

    private fun switchCarScreenToMaps() {
        controller.prepareBackgroundPlaybackForMaps()
        val launchedInCar = runCatching {
            val navIntent = Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:0,0"))
            carContext.startCarApp(navIntent)
            true
        }.getOrDefault(false)
        if (!launchedInCar) {
            controller.openExternalNavigationApp(preferYandex = false)
        }
    }

    private fun requestMicAndLocationFromCar() {
        runCatching {
            val perms = listOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            carContext.requestPermissions(
                perms,
                ContextCompat.getMainExecutor(carContext)
            ) { granted, _ ->
                if (granted.contains(Manifest.permission.RECORD_AUDIO)) {
                    controller.triggerVoiceAssistant()
                }
            }
        }
    }

    override fun onGetTemplate(): Template {
        val kokpitIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_kokpit)
        ).build()

        val tvIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_tv)
        ).build()

        val ytIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_youtube)
        ).build()

        val mapIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_map)
        ).build()

        val backIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_back)
        ).build()

        val nextIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_next)
        ).build()

        val fullscreenIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_fullscreen)
        ).build()

        // Üst Kompakt İkon Çubuğu (0-ms Anında Geçiş: ⊞ Kokpit, 📺 TV, ▶️ YouTube, 🗺️ Harita [Arkada Çal])
        val topActionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(kokpitIcon)
                    .setOnClickListener {
                        controller.toggleKokpitOverlayOnCar()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(tvIcon)
                    .setOnClickListener {
                        controller.openIptvCategoriesOnCar()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(ytIcon)
                    .setOnClickListener {
                        controller.openYouTubeHomeOnCar()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(mapIcon)
                    .setOnClickListener {
                        switchCarScreenToMaps()
                    }
                    .build()
            )
            .build()

        // Sağ Dikey Kontrol Çubuğu (4 Buton: 🤚 Dokunmatik Mod, ⬅️ Geri Al / -15sn, ⏩ +15sn / Sonraki, 📐 Ekran Oranı)
        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(
                Action.Builder()
                    .setIcon(backIcon)
                    .setOnClickListener {
                        controller.navigateBack()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(nextIcon)
                    .setOnClickListener {
                        controller.nextChannel()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(fullscreenIcon)
                    .setOnClickListener {
                        controller.toggleFullscreenOrAspectRatio()
                    }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(topActionStrip)
            .setMapActionStrip(mapActionStrip)
            .setBackgroundColor(CarColor.SECONDARY)
            .setPanModeListener { isInPanMode ->
                if (isInPanMode) {
                    CarToast.makeText(
                        carContext,
                        "Dokunmatik Kokpit Açık: Ekrana, klavyeye veya ilerleme çubuğuna dokunabilirsiniz",
                        CarToast.LENGTH_SHORT
                    ).show()
                }
            }
            .build()
    }
}
