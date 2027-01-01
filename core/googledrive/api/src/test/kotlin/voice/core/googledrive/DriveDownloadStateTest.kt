package voice.core.googledrive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import voice.core.googledrive.DriveDownloadState.Downloading

class DriveDownloadStateTest {
  @Test
  fun acceptsUnknownSizeAndCompleteTransfers() {
    assertEquals(null, Downloading(1, null).totalBytes)
    assertEquals(10L, Downloading(10, 10).downloadedBytes)
  }

  @Test
  fun rejectsInvalidProgress() {
    assertFailsWith<IllegalArgumentException> { Downloading(-1, null) }
    assertFailsWith<IllegalArgumentException> { Downloading(11, 10) }
  }
}
