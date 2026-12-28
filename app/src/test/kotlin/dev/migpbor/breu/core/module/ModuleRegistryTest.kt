package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ModuleRegistryTest {
    private class FakeModule(override val id: String) : BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
    }

    private val clock = FakeModule("clock")
    private val appList = FakeModule(ModuleIds.APP_LIST)
    private val registry = ModuleRegistry(listOf(clock, appList))

    @Test
    fun unknownModuleIsSkippedAndTheOthersKeepTheirOrder() {
        val page = Page(
            "1",
            modules = listOf(
                ModuleInstance("a", ModuleIds.APP_LIST),
                ModuleInstance("b", "from_the_future"),
                ModuleInstance("c", "clock")
            )
        )
        val placed = registry.resolve(page)
        assertEquals(listOf(appList, clock), placed.map { it.module })
        assertEquals(listOf("a", "c"), placed.map { it.instance.id })
        assertNull(registry.find("from_the_future"))
    }

    @Test
    fun sameIdTwiceIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ModuleRegistry(listOf(clock, FakeModule("clock")))
        }
    }
}
