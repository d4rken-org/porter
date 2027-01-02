package eu.darken.porter.manager.ui.mascot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.TestApplication
import java.io.File
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class OccasionDebugOverrideTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = File(context.getExternalFilesDir(null), "occasion-override")

    @After fun cleanUp() {
        file.delete()
    }

    @Test fun releaseBuildsIgnoreTheOverrideFile() {
        file.writeText("HALLOWEEN")
        assertNull(OccasionDebugOverride.read(context))
    }
}
