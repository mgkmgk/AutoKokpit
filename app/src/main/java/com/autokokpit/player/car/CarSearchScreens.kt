package com.autokokpit.player.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import com.autokokpit.player.player.AutoKokpitController

class ChannelSearchCarScreen(carContext: CarContext) : Screen(carContext) {

    private val controller = AutoKokpitController.getInstance(carContext)
    private var queryText: String = ""

    override fun onGetTemplate(): Template {
        val allChannels = controller.channels.value
        val results = if (queryText.isBlank()) {
            allChannels.take(6)
        } else {
            allChannels.filter {
                it.name.contains(queryText, ignoreCase = true) ||
                    it.group.contains(queryText, ignoreCase = true)
            }.take(6)
        }

        val listBuilder = ItemList.Builder()
        for (ch in results) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("📺 ${ch.name}")
                    .addText("${ch.group} • ${ch.categoryType.label}")
                    .setOnClickListener {
                        controller.selectChannel(ch)
                        screenManager.popToRoot()
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {
                    queryText = searchText
                    invalidate()
                }

                override fun onSearchSubmitted(searchText: String) {
                    queryText = searchText
                    invalidate()
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setSearchHint("Kanal, film veya dizi adı yazın...")
            .setItemList(listBuilder.build())
            .build()
    }
}

class YouTubeCarSearchScreen(carContext: CarContext) : Screen(carContext) {

    private val controller = AutoKokpitController.getInstance(carContext)
    private var currentQuery: String = ""

    private val quickSuggestions = listOf(
        "Canlı Haber Yayını",
        "Türkçe Pop Müzik 2026",
        "4K Doğa ve Sürüş Videosu",
        "Spor ve Maç Özetleri",
        "Belgesel ve Teknoloji"
    )

    override fun onGetTemplate(): Template {
        val itemListBuilder = ItemList.Builder()

        if (currentQuery.isNotBlank()) {
            itemListBuilder.addItem(
                Row.Builder()
                    .setTitle("🔍 \"$currentQuery\" için YouTube'da Ara")
                    .addText("Araç ekranında sonuçları açmak için dokunun")
                    .setOnClickListener {
                        controller.searchYouTube(currentQuery)
                        screenManager.popToRoot()
                    }
                    .build()
            )
        }

        for (suggestion in quickSuggestions) {
            itemListBuilder.addItem(
                Row.Builder()
                    .setTitle("▶️ $suggestion")
                    .addText("Hızlı YouTube Araması")
                    .setOnClickListener {
                        controller.searchYouTube(suggestion)
                        screenManager.popToRoot()
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {
                    currentQuery = searchText
                    invalidate()
                }

                override fun onSearchSubmitted(searchText: String) {
                    if (searchText.isNotBlank()) {
                        controller.searchYouTube(searchText)
                        screenManager.popToRoot()
                    }
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setSearchHint("YouTube'da video veya kanal ara...")
            .setItemList(itemListBuilder.build())
            .build()
    }
}
