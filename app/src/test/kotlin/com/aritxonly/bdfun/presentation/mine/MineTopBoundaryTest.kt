package com.aritxonly.bdfun.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MineTopBoundaryTest {
    @Test fun dragPassesBottomRemainderToSpringAndBlocksOnlyTop() {
        val input = NestedScrollSource.UserInput
        for (distance in listOf(0f, 30f)) {
            assertEquals(Offset.Zero, MineTopBoundary.onPostScroll(Offset(0f, -distance), Offset(3f, -8f), input))
            assertEquals(Offset(0f, 8f), MineTopBoundary.onPostScroll(Offset(0f, distance), Offset(3f, 8f), input))
        }
    }

    @Test fun flingPassesBottomVelocityAndPreservesHorizontalMotion() = runBlocking {
        assertEquals(Velocity.Zero, MineTopBoundary.onPostFling(Velocity(0f, -500f), Velocity(80f, -200f)))
        assertEquals(Velocity(0f, 200f), MineTopBoundary.onPostFling(Velocity(0f, 500f), Velocity(80f, 200f)))
    }
}
