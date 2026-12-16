package ai.nexus.skydive

import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupSmokeTest {
    @Test
    fun dashboardStartsWithCaptureStopped() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val title = activity.findViewById<TextView>(R.id.nexus_title)
                val start = activity.findViewById<Button>(R.id.nexus_start_live)
                val stop = activity.findViewById<Button>(R.id.nexus_stop_live)

                assertNotNull(title)
                assertEquals("NEXUS SKYDIVE", title.text.toString())
                assertNotNull(start)
                assertNotNull(stop)
                assertFalse(start.isEnabled)
                assertFalse(stop.isEnabled)
            }
        }
    }
}
