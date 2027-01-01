package voice.core.googledrive

public sealed interface DriveDownloadState {
  public data object Empty : DriveDownloadState

  public data class Downloading(val downloadedBytes: Long, val totalBytes: Long?) :
    DriveDownloadState {
    init {
      require(downloadedBytes >= 0)
      require(totalBytes == null || downloadedBytes <= totalBytes)
    }
  }

  public data object Interrupted : DriveDownloadState

  public data object Ready : DriveDownloadState
}
