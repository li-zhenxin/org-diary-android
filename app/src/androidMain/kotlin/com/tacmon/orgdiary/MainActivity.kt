package com.tacmon.orgdiary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val controller = remember {
                createDiaryController(
                    rootDirectory = filesDir.absolutePath,
                    remoteService = GiteeContentService(createAndroidHttpClient())
                )
            }
            OrgDiaryApp(controller = controller)
        }
    }
}

private fun createAndroidHttpClient(): HttpClient {
    return HttpClient(OkHttp) {
        configureDiaryHttpClient()
    }
}
