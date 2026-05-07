package com.tacmon.orgdiary

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    val controller = remember {
        createDiaryController(
            rootDirectory = iosDocumentsDirectory(),
            remoteService = GiteeContentService(createIosHttpClient())
        )
    }
    OrgDiaryApp(controller = controller)
}

private fun createIosHttpClient(): HttpClient {
    return HttpClient(Darwin) {
        configureDiaryHttpClient()
    }
}

private fun iosDocumentsDirectory(): String {
    val directories = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
    return directories.firstOrNull() as? String ?: error("无法获取 iOS 文档目录")
}
