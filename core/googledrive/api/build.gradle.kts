plugins {
  id("voice.library")
}

kotlin {
  explicitApi()
}

dependencies {
  api(libs.coroutines.core)
}
