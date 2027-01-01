package voice.core.googledrive

import kotlinx.coroutines.flow.StateFlow

public interface DriveDownloads {
  public val state: StateFlow<DriveDownloadState>

  public suspend fun prepare(files: List<DriveFile>)

  public suspend fun cancel()

  public suspend fun clearCache()
}
