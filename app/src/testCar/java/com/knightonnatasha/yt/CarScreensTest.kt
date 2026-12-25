package com.knightonnatasha.yt

import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** สร้างหน้าจอด้วยไลบรารีจริง ถ้าผิดกติกา Android Auto จะโยน exception */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarScreensTest {
    private val ctx = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())

    private class Fake(override var locked: Boolean, override var playing: Boolean = false, override val dark: Boolean = false) : CarController {
        var opened: String? = null
        override fun home() = Unit
        override fun back() = Unit
        override fun togglePlay() = Unit
        override fun toggleCinema() = Unit
        override fun toggleDark() = Unit
        override fun open(url: String) { opened = url }
        override fun confirmParked() { locked = false }
        override fun setEq(eq: EqSettings) = Unit
        override val eq = EqSettings.PRESETS[1]
    }

    @Test fun lockedOffersOnlyParkedConfirmAndPlay() {
        val t = MainScreen(ctx, Fake(true)).onGetTemplate() as NavigationTemplate
        val actions = t.actionStrip!!.actions
        assertEquals(2, actions.size)
        assertTrue(actions[0].onClickDelegate!!.isParkedOnly)
        // แตะหน้ามืดได้ขณะรถวิ่ง แต่ไม่มีหน้าแรก ค้นหา หรือเต็มจอ
        assertEquals(2, t.mapActionStrip!!.actions.size)
    }

    @Test fun darkModeKeepsOnlyExitAndPan() {
        val t = MainScreen(ctx, Fake(true, dark = true)).onGetTemplate() as NavigationTemplate
        assertEquals(1, t.actionStrip!!.actions.size)
        assertEquals(Action.TYPE_PAN, t.mapActionStrip!!.actions.single().type)
    }

    @Test fun unlockedHasPanSoTouchesReachUs() {
        val t = MainScreen(ctx, Fake(false, true)).onGetTemplate() as NavigationTemplate
        assertEquals(4, t.actionStrip!!.actions.size)
        assertTrue(t.mapActionStrip!!.actions.any { it.type == Action.TYPE_PAN })
    }

    @Test fun searchAndEqScreensAreValid() {
        assertTrue(SearchScreen(ctx, Fake(false)).onGetTemplate() is SearchTemplate)
        val eq = EqScreen(ctx, Fake(false)).onGetTemplate() as ListTemplate
        assertEquals(6, eq.singleList!!.items.size)
    }
}
