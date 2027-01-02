package com.example.nexus.ai

import com.example.nexus.core.model.AppScreen
import com.example.nexus.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NexusDeviceActionsTest {

    @Test
    fun extractAlarmActionFromGeminiTag() {
        val raw = "Listo, pongo tu alarma para mañana.\n[[NEXUS_ACTION:{\"type\":\"set_alarm\",\"hour\":7,\"minute\":30,\"label\":\"Despertar\"}]]"
        val (text, action) = NexusActionParser.extractActionFromResponse(raw)
        assertEquals("Listo, pongo tu alarma para mañana.", text)
        assertTrue(action is NexusDeviceAction.SetAlarm)
        val alarm = action as NexusDeviceAction.SetAlarm
        assertEquals(7, alarm.hour)
        assertEquals(30, alarm.minute)
        assertEquals("Despertar", alarm.label)
    }

    @Test
    fun extractTimerActionFromMinutes() {
        val raw = "Iniciando temporizador.\n[[NEXUS_ACTION:{\"type\":\"set_timer\",\"minutes\":5,\"label\":\"Café\"}]]"
        val (_, action) = NexusActionParser.extractActionFromResponse(raw)
        val timer = action as NexusDeviceAction.SetTimer
        assertEquals(300, timer.seconds)
        assertEquals("Café", timer.label)
    }

    @Test
    fun extractMusicActionSpotifyAndYoutubeMusic() {
        val spotifyRaw = "Abriendo Spotify.\n[[NEXUS_ACTION:{\"type\":\"play_music\",\"query\":\"Daft Punk Instant Crush\",\"app\":\"spotify\"}]]"
        val (_, spotifyAction) = NexusActionParser.extractActionFromResponse(spotifyRaw)
        val spotify = spotifyAction as NexusDeviceAction.PlayMusic
        assertEquals(MusicAppPreference.SPOTIFY, spotify.preferredApp)
        assertEquals("Daft Punk Instant Crush", spotify.query)

        val ytRaw = "Poniendo en YouTube Music.\n[[NEXUS_ACTION:{\"type\":\"play_music\",\"query\":\"Lo-fi beats\",\"app\":\"youtube_music\"}]]"
        val (_, ytAction) = NexusActionParser.extractActionFromResponse(ytRaw)
        val yt = ytAction as NexusDeviceAction.PlayMusic
        assertEquals(MusicAppPreference.YOUTUBE_MUSIC, yt.preferredApp)
    }

    @Test
    fun extractCalendarEventAction() {
        val raw = "Lo agrego a tu calendario.\n[[NEXUS_ACTION:{\"type\":\"create_calendar_event\",\"title\":\"Dentista\",\"date\":\"2027-01-12\",\"time\":\"16:30\",\"durationMinutes\":45,\"allDay\":false}]]"
        val (_, action) = NexusActionParser.extractActionFromResponse(raw)
        val cal = action as NexusDeviceAction.CreateCalendarEvent
        assertEquals("Dentista", cal.title)
        assertEquals("2027-01-12", cal.dateIso)
        assertEquals("16:30", cal.time24)
        assertEquals(45, cal.durationMinutes)
    }

    @Test
    fun stripActionTagHidesPartialStreamingTag() {
        val partial = "Aquí tienes tu alarma [[NEXUS_ACTION:{\"type\":\"set_alarm"
        assertEquals("Aquí tienes tu alarma", NexusActionParser.stripActionTagForDisplay(partial))
    }

    @Test
    fun deterministicFallbackParsesSpanishVoiceCommands() {
        val alarm = NexusActionParser.parseDeterministicAction("Pon una alarma a las 6:45 de la tarde") as NexusDeviceAction.SetAlarm
        assertEquals(18, alarm.hour)
        assertEquals(45, alarm.minute)

        val timer = NexusActionParser.parseDeterministicAction("Pon un temporizador de 12 minutos") as NexusDeviceAction.SetTimer
        assertEquals(720, timer.seconds)

        val music = NexusActionParser.parseDeterministicAction("Reproduce Soda Stereo en Spotify") as NexusDeviceAction.PlayMusic
        assertEquals(MusicAppPreference.SPOTIFY, music.preferredApp)
        assertEquals("Soda Stereo", music.query)

        val theme = NexusActionParser.parseDeterministicAction("Cambiar a tema claro") as NexusDeviceAction.ChangeTheme
        assertEquals(ThemeMode.LIGHT, theme.themeMode)

        val nav = NexusActionParser.parseDeterministicAction("Abrir ajustes") as NexusDeviceAction.NavigateLauncher
        assertEquals(AppScreen.SETTINGS, nav.screen)

        assertNull(NexusActionParser.parseDeterministicAction("Hola cómo estás"))
    }
}
