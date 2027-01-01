package voice.core.googledrive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class DriveModuleTest {
  @Test
  fun unavailableWithoutConfiguration() = runTest {
    val auth = DriveModule.driveAuth()
    assertFalse(auth.available)
    assertNull(auth.account.value)
    auth.disconnect()
    assertNull(auth.account.value)
  }

  @Test
  fun onlyReadAccess() {
    assertEquals("https://www.googleapis.com/auth/drive.readonly", DriveConfiguration.scope)
  }
}
