package voice.core.googledrive

import kotlinx.coroutines.flow.StateFlow

public interface DriveAuth {
  public val available: Boolean
  public val account: StateFlow<DriveAccount?>

  public suspend fun disconnect()
}
