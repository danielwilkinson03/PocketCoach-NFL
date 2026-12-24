package com.pocketcoach.engine.data

import com.pocketcoach.engine.model.DataPack
import com.pocketcoach.engine.model.PackCoach
import com.pocketcoach.engine.model.PackCoaches
import com.pocketcoach.engine.model.Market
import com.pocketcoach.engine.model.PackMarkets
import com.pocketcoach.engine.model.PackPlayer
import com.pocketcoach.engine.model.PackRivalries
import com.pocketcoach.engine.model.PackSchedule
import com.pocketcoach.engine.model.PackVenues
import com.pocketcoach.engine.model.VenueInfo
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Loads the swappable data pack from engine resources (datapack/). All real club names, colors,
 * logos, rosters and schedules live only in that folder.
 */
object DataPackLoader {
    private val json = Json { ignoreUnknownKeys = true }

    fun text(name: String): String? =
        DataPackLoader::class.java.classLoader!!.getResourceAsStream("datapack/$name")?.bufferedReader()?.use { it.readText() }

    /** Raw bytes of a file in the pack (logos). */
    fun bytes(name: String): ByteArray? =
        DataPackLoader::class.java.classLoader!!.getResourceAsStream("datapack/$name")?.use { it.readBytes() }

    private val packCache by lazy { json.decodeFromString(DataPack.serializer(), text("teams.json") ?: error("datapack/teams.json missing")) }
    private val scheduleCache by lazy { text("schedule.json")?.let { json.decodeFromString(PackSchedule.serializer(), it) } }
    private val rosterCache by lazy {
        // A player listed twice (same name and position) is one player: keep the first listing.
        text("rosters.json")?.let { json.decodeFromString(MapSerializer(String.serializer(), ListSerializer(PackPlayer.serializer())), it) }
            ?.mapValues { (_, list) -> list.distinctBy { Triple(it.f, it.l, it.pos.uppercase()) } } ?: emptyMap()
    }
    private val venueCache by lazy {
        text("venues.json")?.let { json.decodeFromString(PackVenues.serializer(), it).venues } ?: emptyList()
    }
    private val venueByName by lazy { venueCache.associateBy { it.name.lowercase() } }
    private val marketCache by lazy { text("expansion.json")?.let { json.decodeFromString(PackMarkets.serializer(), it).markets }.orEmpty() }
    private val rivalryCache by lazy { text("rivalries.json")?.let { json.decodeFromString(PackRivalries.serializer(), it) } }
    private val coachCache by lazy { text("coaches.json")?.let { json.decodeFromString(PackCoaches.serializer(), it).coaches }.orEmpty().associateBy { it.team } }
    private val collegeCache by lazy {
        text("colleges.json")?.let { t -> json.parseToJsonElement(t).jsonObject.getValue("colleges").jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.int } }.orEmpty()
    }

    fun load(): DataPack = packCache
    fun venues(): List<VenueInfo> = venueCache
    /** A stadium by name, or the main stadium in a city as a fallback. */
    fun venue(name: String, city: String = ""): VenueInfo? =
        venueByName[name.lowercase()].takeIf { name.isNotBlank() }
            ?: marketCache.firstOrNull { name.isNotBlank() && it.stadium.name.equals(name, ignoreCase = true) }?.stadium
            ?: venueCache.filter { city.isNotBlank() && it.city.equals(city, ignoreCase = true) }.maxByOrNull { it.capacity }
    /** Cities that can get a club during a career. */
    fun markets(): List<Market> = marketCache
    fun rivalries(): PackRivalries? = rivalryCache
    fun schedule(): PackSchedule? = scheduleCache
    fun rosters(): Map<String, List<PackPlayer>> = rosterCache
    /** The real head coach of a club. */
    fun headCoach(teamId: String): PackCoach? = coachCache[teamId]
    /** Colleges that send players to the league, with how many are on rosters now (draft prospects come from these). */
    fun colleges(): List<Pair<String, Int>> = collegeCache
}
