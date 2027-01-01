package voice.core.googledrive

public interface DriveLibrary {
  public suspend fun folders(parent: DriveFolder?): List<DriveFolder>

  public suspend fun files(folder: DriveFolder): List<DriveFile>
}
