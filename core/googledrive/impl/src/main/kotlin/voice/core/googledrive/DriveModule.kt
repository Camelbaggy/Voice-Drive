package voice.core.googledrive

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@BindingContainer
@ContributesTo(AppScope::class)
object DriveModule {
  @Provides internal fun driveAuth(): DriveAuth = DisabledDriveAuth
}

private object DisabledDriveAuth : DriveAuth {
  override val available = false
  override val account = MutableStateFlow<DriveAccount?>(null).asStateFlow()

  override suspend fun disconnect() = Unit
}
