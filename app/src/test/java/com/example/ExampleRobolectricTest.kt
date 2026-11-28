package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.airbnb.lottie.LottieCompositionFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Quick Map", appName)
  }

  @Test
  fun `splash lottie composition parses cleanly without warnings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val result = LottieCompositionFactory.fromRawResSync(context, R.raw.lottie_quickmap_logo_reveal)
    assertNull("Lottie parser threw exception: ${result.exception}", result.exception)
    val composition = result.value
    assertNotNull("Lottie composition should load cleanly", composition)
    assertEquals(12, composition!!.layers.size)
    assertTrue("Duration should be ~1.9s", composition.duration in 1800f..2000f)
    assertTrue("Unexpected Lottie warnings: ${composition.warnings}", composition.warnings.isEmpty())
  }
}
