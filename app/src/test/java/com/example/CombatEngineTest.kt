package com.example

import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.PlayerProfile
import com.example.game.CombatEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CombatEngineTest {
    private val sampleProfile = PlayerProfile(
        id = "test_uid",
        userId = "test_uid",
        callsign = "TestStriker",
        operatorId = "aegis",
        primaryWeaponId = "m4a1",
        secondaryWeaponId = "mp40",
    )

    @Test
    fun battleRoyale_spawnsCombatantsAndDeploysGlooWall() {
        val engine = CombatEngine(
            mode = GameMode.BATTLE_ROYALE,
            profile = sampleProfile,
            localUid = "test_uid",
        )
        val initialGloo = engine.glooWallsLeft
        assertEquals(4, initialGloo) // Aegis operator perk starts with 4 Gloo Walls
        assertTrue(engine.combatants.size >= 10)

        engine.deployGlooWall(3000L)
        assertEquals(initialGloo - 1, engine.glooWallsLeft)
        assertEquals(1, engine.glooWalls.size)
    }

    @Test
    fun swapWeapon_switchesBetweenPrimaryAndSecondary() {
        val engine = CombatEngine(
            mode = GameMode.CLASH_SQUAD,
            profile = sampleProfile,
            localUid = "test_uid",
        )
        assertEquals("m4a1", engine.activeWeapon().id)
        engine.swapWeapon()
        assertEquals("mp40", engine.activeWeapon().id)
        assertEquals("Grandmaster", GameCatalog.rankTierName(3500))
    }
}
