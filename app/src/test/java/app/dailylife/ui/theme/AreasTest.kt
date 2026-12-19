package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color
import app.dailylife.core.plan.BlockKind
import org.junit.Assert.assertEquals
import org.junit.Test

class AreasTest {
    @Test fun everyKindHasAnArea() { BlockKind.entries.forEach { it.area() } }

    @Test fun everyKindHasAnIcon() { BlockKind.entries.forEach { it.icon() } }

    @Test fun mainAreasMatchTheSpec() {
        assertEquals(Area.FOCUS, BlockKind.STUDY.area()); assertEquals(Area.FOCUS, BlockKind.WORK.area())
        assertEquals(Area.GAMING, BlockKind.GAMING.area())
        assertEquals(Area.READING, BlockKind.NIGHT_READING.area())
        assertEquals(Color(0xFF4F46E5), Area.PRAYER.strong); assertEquals(Color(0xFFEDE9FE), Area.PRAYER.tint)
        assertEquals(Color(0xFF16A34A), Area.GROW.strong); assertEquals(Color(0xFFF2F3F7), Canvas)
    }

    @Test fun otherKindsMapToTheirGroups() {
        listOf(BlockKind.RUN, BlockKind.SHOWER, BlockKind.CLEANING).forEach { assertEquals(Area.CYAN, it.area()) }
        listOf(BlockKind.COOKING, BlockKind.FREE_TIME, BlockKind.FRIENDS).forEach { assertEquals(Area.AMBER, it.area()) }
        listOf(BlockKind.CENTRE, BlockKind.CUSTOM).forEach { assertEquals(Area.SLATE, it.area()) }
        assertEquals(Area.READING, BlockKind.READING.area())
    }
}
