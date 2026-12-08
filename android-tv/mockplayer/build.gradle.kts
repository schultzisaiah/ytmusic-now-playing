plugins {
    id("com.android.application")
}

android {
    namespace = "dev.ytmnp.mockplayer"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.ytmnp.mockplayer"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
}

// Made-up covers, thumbnails and the 104-bpm loop from tools/make_assets.py
// (git-ignored, like the web mock's). Run that script before building.
androidComponents {
    onVariants { v ->
        v.sources.assets?.addStaticSourceDirectory(rootDir.resolve("mockplayer/mock-assets").absolutePath)
    }
}
