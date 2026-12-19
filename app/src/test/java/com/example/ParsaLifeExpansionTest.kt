package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CalendarEventEntity
import com.example.data.CountryId
import com.example.data.GameRepository
import com.example.data.GraphicsQuality
import com.example.data.MigrationCaseEntity
import com.example.data.MissionEntity
import com.example.data.NpcProfileEntity
import com.example.data.OwnedPropertyEntity
import com.example.data.OwnedVehicleEntity
import com.example.data.ParsaDatabase
import com.example.data.PlayerStateEntity
import com.example.data.SaveSlotSerializer
import com.example.data.SocialPostEntity
import com.example.data.TransactionEntity
import com.example.data.WorldEventEntity
import com.example.simulation.LifeExpansionEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParsaLifeExpansionTest {

    private lateinit var db: ParsaDatabase
    private lateinit var repo: GameRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ParsaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = GameRepository(db.parsaDao())
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `serializer round trip preserves player needs money camera and collections`() {
        val player = PlayerStateEntity(
            saveSeed = 7777L,
            currentCountry = CountryId.IRAN.name,
            bankToman = 98_500_000L,
            cashToman = 2_400_000L,
            energy = 64,
            hunger = 52,
            thirst = 41,
            sleep = 73,
            hygiene = 88,
            health = 91,
            mood = 79,
            social = 66,
            stress = 31,
            camSensitivityH = 1.85f,
            camSensitivityV = 0.42f,
            autoSaveEnabled = false,
            graphicsQuality = GraphicsQuality.ULTRA_NATURAL.name,
            drawDistanceSteps = 450,
            showFps = false,
            musicVolume = 0.3f,
            envVolume = 0.7f,
            sfxVolume = 0.9f,
            ownedFurnitureCsv = "furn_tv,furn_sofa"
        )
        val bundle = SaveSlotSerializer.WorldSnapshotBundle(
            player = player,
            properties = listOf(
                OwnedPropertyEntity("p_1", "IRAN", "واحد پونک", "تهران، پونک", 2, 85, 55_000_000L, 2_500_000L, false, true, "آقای کریمی")
            ),
            vehicles = listOf(
                OwnedVehicleEntity("car_1", "ir_peugeot", "IRAN", "پژو ۲۰۶ تیپ ۵", 0xFF9EA8B3.toInt(), 34_000_000L, 38.5f, 45f, 96, 10f, -5f, 90f, false, false)
            ),
            npcs = listOf(
                NpcProfileEntity("ir_mom", "IRAN", "فاطمه", "مادر", 92, 95, 100, "told_migration", 2, "migration", 4)
            ),
            migrations = listOf(MigrationCaseEntity(targetCountry = "GERMANY", researched = true)),
            missions = listOf(MissionEntity("m_bank", "IRAN", "بررسی بانک", "توضیح", true, 1)),
            events = listOf(WorldEventEntity(eventKey = "ev_1", title = "ترافیک", summary = "توضیح", category = "TRAFFIC", country = "IRAN", dayIndex = 1, hour = 10, affectedSpotId = null)),
            socialPosts = listOf(SocialPostEntity(platform = "telegram", author = "امیر", content = "سلام", likesOrViews = 2, dayIndex = 1, timeMinutes = 600)),
            transactions = listOf(TransactionEntity(country = "IRAN", currency = "TOMAN", amount = 500_000L, category = "حقوق", description = "کار", dayIndex = 1, timeMinutes = 610)),
            calendarEvents = listOf(CalendarEventEntity(country = "IRAN", dayIndex = 1, hour = 9, title = "کلاس", category = "Study"))
        )

        val json = SaveSlotSerializer.encode(bundle)
        val decoded = SaveSlotSerializer.decode(json, slotId = 42)
        assertNotNull(decoded)
        decoded!!

        assertEquals(42, decoded.player.activeSlotId)
        assertEquals(7777L, decoded.player.saveSeed)
        assertEquals(98_500_000L, decoded.player.bankToman)
        assertEquals(64, decoded.player.energy)
        assertEquals(52, decoded.player.hunger)
        assertEquals(41, decoded.player.thirst)
        assertEquals(73, decoded.player.sleep)
        assertEquals(88, decoded.player.hygiene)
        assertEquals(91, decoded.player.health)
        assertEquals(79, decoded.player.mood)
        assertEquals(66, decoded.player.social)
        assertEquals(31, decoded.player.stress)
        assertEquals(1.85f, decoded.player.camSensitivityH, 0.001f)
        assertEquals(0.42f, decoded.player.camSensitivityV, 0.001f)
        assertEquals(false, decoded.player.autoSaveEnabled)
        assertEquals(GraphicsQuality.ULTRA_NATURAL.name, decoded.player.graphicsQuality)
        assertEquals(450, decoded.player.drawDistanceSteps)
        assertEquals(false, decoded.player.showFps)
        assertEquals("furn_tv,furn_sofa", decoded.player.ownedFurnitureCsv)
        assertEquals(1, decoded.properties.size)
        assertEquals(1, decoded.vehicles.size)
        assertEquals("پژو ۲۰۶ تیپ ۵", decoded.vehicles.first().brandModel)
        assertEquals(1, decoded.npcs.size)
        assertEquals("told_migration", decoded.npcs.first().memoryFlags)
        assertEquals(1, decoded.events.size)
        assertEquals(1, decoded.socialPosts.size)
        assertEquals(1, decoded.transactions.size)
    }

    @Test
    fun `serializer clamps out of range camera sensitivity draw distance and handles corrupt json`() {
        val raw = SaveSlotSerializer.encode(
            SaveSlotSerializer.WorldSnapshotBundle(
                player = PlayerStateEntity(camSensitivityH = 9.5f, camSensitivityV = -2.0f, drawDistanceSteps = 999),
                properties = emptyList(), vehicles = emptyList(), npcs = emptyList(),
                migrations = emptyList(), missions = emptyList(), events = emptyList(),
                socialPosts = emptyList(), transactions = emptyList(), calendarEvents = emptyList()
            )
        )
        val decoded = SaveSlotSerializer.decode(raw, slotId = 1)!!
        assertEquals(3.0f, decoded.player.camSensitivityH, 0.001f)
        assertEquals(0.1f, decoded.player.camSensitivityV, 0.001f)
        assertEquals(500, decoded.player.drawDistanceSteps)
        assertEquals(5, GraphicsQuality.entries.size)
        assertNull(SaveSlotSerializer.decode("{broken json", slotId = 1))
    }

    @Test
    fun `multiple save slots remain independent across create load rename and delete`() = runBlocking {
        val slotA = repo.seedNewGame("زندگی اول")
        val updatedA = slotA.copy(bankToman = 75_000_000L, camSensitivityH = 1.4f, camSensitivityV = 0.9f)
        repo.savePlayer(updatedA)
        repo.saveCurrentToSlot(updatedA)

        val slotB = repo.createNewSaveSlot("زندگی دوم")
        val updatedB = slotB.copy(bankToman = 12_000_000L, camSensitivityH = 0.5f, camSensitivityV = 0.4f)
        repo.savePlayer(updatedB)
        repo.saveCurrentToSlot(updatedB)

        assertNotEquals(slotA.activeSlotId, slotB.activeSlotId)
        val allSlotsBefore = repo.saveSlotsFlow.first()
        assertEquals(2, allSlotsBefore.size)

        repo.renameSlot(slotB.activeSlotId, "سفر آلمان")
        val loadedA = repo.loadSlot(slotA.activeSlotId)!!
        assertEquals(75_000_000L, loadedA.bankToman)
        assertEquals(1.4f, loadedA.camSensitivityH, 0.001f)
        assertEquals(0.9f, loadedA.camSensitivityV, 0.001f)

        // Delete slot B; slot A must stay intact!
        repo.deleteSlot(slotB.activeSlotId)
        val remaining = repo.saveSlotsFlow.first()
        assertEquals(1, remaining.size)
        assertEquals("زندگی اول", remaining.first().title)
    }

    @Test
    fun `dynamic property offers differ across unique save seeds`() {
        val offers1 = LifeExpansionEngine.generatePropertyOffers(PlayerStateEntity(saveSeed = 1001L), CountryId.IRAN)
        val offers2 = LifeExpansionEngine.generatePropertyOffers(PlayerStateEntity(saveSeed = 99999L), CountryId.IRAN)
        assertEquals(4, offers1.size)
        assertEquals(4, offers2.size)
        val signature1 = offers1.map { "${it.neighborhood}:${it.buyPrice}:${it.areaSqm}" }
        val signature2 = offers2.map { "${it.neighborhood}:${it.buyPrice}:${it.areaSqm}" }
        assertTrue("Expected distinct property offers for different save seeds", signature1 != signature2)
    }
}
