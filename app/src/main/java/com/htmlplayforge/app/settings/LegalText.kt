package com.htmlplayforge.app.settings

/** Static text for the in-app Privacy and Licenses screens. Mirrors PRIVACY.md and LICENSES.md in the repo. */
object LegalText {
    const val PRIVACY = "HTMLPlayForge does not collect, store or send any personal data.\n\n" +
        "• No analytics, no ads, no trackers of any kind.\n" +
        "• No INTERNET permission: the app cannot reach the internet, and the preview only ever loads your own project files.\n" +
        "• Your projects, settings and any crash log stay on your phone's storage, inside this app's own folder.\n" +
        "• A crash log is created only after a crash, kept on the device, and is only ever sent anywhere if you choose " +
        "to attach it to a bug report email yourself.\n" +
        "• Nothing is uploaded when you use Export, Share or Backup: those actions hand a file to Android's own " +
        "share sheet or file picker, and only go where you send them.\n\n" +
        "If this ever changes, this screen and PRIVACY.md in the project's source code will be updated first."

    const val LICENSES = "HTMLPlayForge is built with the following open-source components:\n\n" +
        "• AndroidX (AppCompat, Core, RecyclerView, Activity, WebKit) — Apache License 2.0\n" +
        "• Material Components for Android — Apache License 2.0\n" +
        "• Kotlin Coroutines — Apache License 2.0\n" +
        "• JetBrains Mono, Fira Code, Roboto Mono, Courier Prime fonts — SIL Open Font License 1.1 / Apache License 2.0\n\n" +
        "Full license texts are included in LICENSES.md in the project's source code, alongside this app's own source, " +
        "which is open as well."
}
