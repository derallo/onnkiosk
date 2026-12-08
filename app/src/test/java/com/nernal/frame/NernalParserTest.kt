package com.nernal.frame

import com.nernal.frame.data.AlbumPhoto
import com.nernal.frame.data.FramePrefs
import com.nernal.frame.data.GoogleAuthManager
import com.nernal.frame.data.NernalRepository
import com.nernal.frame.data.ReminderCategory
import com.nernal.frame.data.ReminderItem
import com.nernal.frame.data.WeatherConditionKind
import com.nernal.frame.data.isEventWithinReminderWindow
import com.nernal.frame.data.selectNextUpcomingEvent
import com.nernal.frame.data.shouldAutoCloseEventAlert
import com.nernal.frame.data.sortReminders
import com.nernal.frame.data.wmoDescription
import com.nernal.frame.data.wmoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class NernalParserTest {

    @Test
    fun albumPhotoDisplayUrlAddsSizingForGooglePhotos() {
        val photo = AlbumPhoto(
            id = "p1",
            url = "https://lh3.googleusercontent.com/pw/AP1GczTestTokenHere",
            width = 4032,
            height = 3024,
            timestampMs = null,
            year = 2025,
            albumTitle = "Summer Trip",
        )
        assertEquals(
            "https://lh3.googleusercontent.com/pw/AP1GczTestTokenHere=w1280-h800",
            photo.displayUrl(),
        )
    }

    @Test
    fun parsesGoogleCalendarListAndEvents() {
        val calJson = """
            {
              "items": [
                { "id": "family@group.calendar.google.com", "summary": "Family Calendar", "backgroundColor": "#9fe1e7", "primary": false, "accessRole": "writer" },
                { "id": "user@gmail.com", "summary": "Personal", "primary": true, "accessRole": "owner" }
              ]
            }
        """.trimIndent()
        val cals = NernalRepository.parseCalendarListJson(calJson)
        assertEquals(2, cals.size)
        assertEquals("user@gmail.com", cals.first().id)
        assertTrue(cals.first().primary)
        assertTrue(cals.last().isWritable)

        val eventsJson = """
            {
              "items": [
                {
                  "id": "ev1",
                  "status": "confirmed",
                  "summary": "Dentist Appointment",
                  "start": { "dateTime": "2026-11-15T14:30:00-05:00" }
                },
                {
                  "id": "ev2",
                  "status": "confirmed",
                  "summary": "School Holiday",
                  "start": { "date": "2026-11-20" }
                },
                {
                  "id": "ev3",
                  "status": "cancelled",
                  "summary": "Canceled Meeting",
                  "start": { "date": "2026-11-21" }
                }
              ]
            }
        """.trimIndent()
        val parsed = NernalRepository.parseCalendarEventsJson(
            jsonText = eventsJson,
            calendarId = "user@gmail.com",
            zoneId = ZoneId.of("America/New_York"),
        )
        assertEquals(2, parsed.size)
        assertEquals("Dentist Appointment", parsed[0].text)
        assertEquals("2026-11-15", parsed[0].dateKey)
        assertEquals("2:30 PM", parsed[0].time)
        assertEquals(ReminderCategory.EVENT, parsed[0].category)
        assertEquals("user@gmail.com", parsed[0].sourceId)
        assertEquals("ev1", parsed[0].remoteId)

        assertEquals("School Holiday", parsed[1].text)
        assertEquals("2026-11-20", parsed[1].dateKey)
        assertNull(parsed[1].time)
    }

    @Test
    fun parsesGoogleTaskListsAndTasks() {
        val listsJson = """
            {
              "items": [
                { "id": "list_default", "title": "My Tasks" },
                { "id": "list_groceries", "title": "Errands" }
              ]
            }
        """.trimIndent()
        val lists = NernalRepository.parseTaskListsJson(listsJson)
        assertEquals(2, lists.size)
        assertEquals("Errands", lists[1].title)

        val tasksJson = """
            {
              "items": [
                { "id": "t1", "title": "Pay electric bill", "status": "needsAction", "due": "2026-11-16T00:00:00.000Z" },
                { "id": "t2", "title": "Milk & Eggs", "status": "completed", "updated": "2026-11-14T18:00:00.000Z" },
                { "id": "t3", "title": "Deleted item", "status": "needsAction", "deleted": true }
              ]
            }
        """.trimIndent()
        val parsedTasks = NernalRepository.parseTasksListJson(tasksJson, "list_default", ReminderCategory.TASK)
        assertEquals(2, parsedTasks.size)
        assertFalse(parsedTasks[0].completed)
        assertEquals("2026-11-16", parsedTasks[0].dateKey)
        assertEquals(ReminderCategory.TASK, parsedTasks[0].category)
        assertTrue(parsedTasks[1].completed)
        assertEquals("t2", parsedTasks[1].remoteId)
    }

    @Test
    fun parsesGooglePhotosAlbumsAndMediaItems() {
        val albumsJson = """
            {
              "albums": [
                { "id": "alb1", "title": "Family Trip", "mediaItemsCount": "42", "coverPhotoBaseUrl": "https://lh3.googleusercontent.com/cover1" }
              ],
              "nextPageToken": "tok_next"
            }
        """.trimIndent()
        val (albums, nextAlbumTok) = NernalRepository.parsePhotoAlbumsJson(albumsJson, "albums", isShared = false)
        assertEquals(1, albums.size)
        assertEquals("Family Trip", albums.first().title)
        assertEquals(42, albums.first().mediaItemsCount)
        assertEquals("tok_next", nextAlbumTok)

        val mediaJson = """
            {
              "mediaItems": [
                {
                  "id": "m1",
                  "baseUrl": "https://lh3.googleusercontent.com/lr/item1",
                  "mimeType": "image/jpeg",
                  "mediaMetadata": { "width": "4000", "height": "3000", "creationTime": "2025-07-04T15:00:00Z" }
                },
                {
                  "id": "m2",
                  "baseUrl": "https://lh3.googleusercontent.com/lr/vid1",
                  "mimeType": "video/mp4",
                  "mediaMetadata": { "width": "1920", "height": "1080" }
                }
              ]
            }
        """.trimIndent()
        val (photos, nextMediaTok) = NernalRepository.parseMediaItemsJson(mediaJson, "Family Trip", "alb1")
        assertNull(nextMediaTok)
        assertEquals(1, photos.size)
        assertEquals("m1", photos.first().id)
        assertEquals(2025, photos.first().year)
        assertEquals("https://lh3.googleusercontent.com/lr/item1=w1280-h800", photos.first().displayUrl())
    }

    @Test
    fun pkceChallengeAndOAuthCodeExtractionWork() {
        val verifier = GoogleAuthManager.generateCodeVerifier()
        val challenge = GoogleAuthManager.computeCodeChallenge(verifier)
        assertTrue(verifier.length >= 43)
        assertNotEquals(verifier, challenge)
        assertFalse(challenge.contains("="))

        val defaultRedirect = GoogleAuthManager.defaultRedirectUriFor(
            "test-client-id.apps.googleusercontent.com",
            3000,
        )
        assertEquals("http://localhost:3000/auth/callback", defaultRedirect)

        val url = GoogleAuthManager.buildAuthorizationUrl(
            clientId = "test-client-id",
            redirectUri = defaultRedirect,
            codeChallenge = challenge,
            state = "xyz123",
        )
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("calendar"))
        assertTrue(url.contains("tasks"))

        val parsedUrl = GoogleAuthManager.extractAuthCodeAndState(
            "http://localhost:3000/auth/callback?state=xyz123&code=4%2F0TestAuthCode&scope=email"
        )
        assertEquals("4/0TestAuthCode", parsedUrl.code)
        assertEquals("xyz123", parsedUrl.state)
        assertNull(parsedUrl.error)

        val parsedRaw = GoogleAuthManager.extractAuthCodeAndState("4/0RawCodeOnly")
        assertEquals("4/0RawCodeOnly", parsedRaw.code)

        val parsedUrlEncodedRaw = GoogleAuthManager.extractAuthCodeAndState("4%2F0UrlEncodedRawCode&scope=email")
        assertEquals("4/0UrlEncodedRawCode", parsedUrlEncodedRaw.code)

        val parsedBareUrlWithoutCode = GoogleAuthManager.extractAuthCodeAndState("http://localhost:3000/auth/callback")
        assertNull(parsedBareUrlWithoutCode.code)

        val parsedErr = GoogleAuthManager.extractAuthCodeAndState("http://localhost:8080/?error=access_denied")
        assertEquals("access_denied", parsedErr.error)
    }

    @Test
    fun selectBalancedPhotosPreservesAllFavoritesAndBalancesAlbums() {
        val a1 = (1..20).map {
            AlbumPhoto("a-$it", "https://example.com/a/$it", 100, 100, null, 2024, "Album One", "alb1")
        }
        val a2 = (1..20).map {
            AlbumPhoto("b-$it", "https://example.com/b/$it", 100, 100, null, 2025, "Album Two", "alb2")
        }
        val favs = setOf("a-1", "b-2")
        val selected = NernalRepository.selectBalancedPhotos(a1 + a2, maxCount = 10, favorites = favs)
        assertEquals(10, selected.size)
        val ids = selected.map { it.id }.toSet()
        assertTrue("a-1" in ids && "b-2" in ids)
        assertTrue(selected.any { it.albumTitle == "Album One" })
        assertTrue(selected.any { it.albumTitle == "Album Two" })
    }

    @Test
    fun iemNexradFramesAndUrlsBuildCleanly() {
        val data = NernalRepository.buildIemNexradData(nowSec = 1794698450L)
        assertEquals(11, data.frames.size)
        assertEquals("/nexrad-n0q-900913-m50m", data.frames.first().path)
        assertEquals("/nexrad-n0q-900913", data.frames.last().path)
        assertEquals(
            "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/nexrad-n0q-900913/6/18/24.png",
            NernalRepository.radarTileUrl(data.host, data.frames.last().path, 6, 18, 24),
        )
        assertEquals(
            "https://tilecache.rainviewer.com/v2/radar/abc/256/6/18/24/2/1_1.png",
            NernalRepository.radarTileUrl("https://tilecache.rainviewer.com", "/v2/radar/abc", 6, 18, 24),
        )
    }

    @Test
    fun localPhotoFiltersAndWmoCodesWork() {
        val photos = listOf(
            AlbumPhoto("1", "https://example.com/1", 100, 100, null, 2024, "Trip"),
            AlbumPhoto("2", "https://example.com/2", 100, 100, null, 2025, "Family"),
            AlbumPhoto("3", "https://example.com/3", 100, 100, null, 2025, "Trip"),
        )
        assertEquals(10, FramePrefs.DEFAULT_SLIDE_INTERVAL_SEC)
        assertEquals(listOf("2", "3"), NernalRepository.filterPhotos(photos, yearFilter = 2025).map { it.id })
        assertEquals(listOf("2"), NernalRepository.filterPhotos(photos, yearFilter = 2025, albumFilter = "Family").map { it.id })
        assertEquals("Clear Sky", wmoDescription(0))
        assertEquals(WeatherConditionKind.RAIN, wmoKind(63))
        assertTrue(NernalRepository.calculateInSampleSize(4000, 3000, 1280, 800) >= 2)
    }

    @Test
    fun autoDetectPhotoLinksFromTaskTextAndNotes() {
        val regex = NernalRepository.PHOTO_LINK_REGEX
        val sampleTask = "Photos: https://photos.app.goo.gl/AbCdEfGh12345"
        val sampleNotes = "Check this album out: https://photos.google.com/share/AF1QipN9_87654?key=abc; and enjoy"

        val matches = mutableListOf<String>()
        regex.findAll(sampleTask).forEach { matches.add(it.value.trimEnd('.', ',', ')', '>', ';')) }
        regex.findAll(sampleNotes).forEach { matches.add(it.value.trimEnd('.', ',', ')', '>', ';')) }

        assertEquals(2, matches.size)
        assertEquals("https://photos.app.goo.gl/AbCdEfGh12345", matches[0])
        assertEquals("https://photos.google.com/share/AF1QipN9_87654?key=abc", matches[1])
    }

    @Test
    fun sortRemindersUsesChronologicalAmPmOrderAndSelectsUpcomingEvent() {
        val afternoon = ReminderItem(
            id = "e1",
            text = "Afternoon Dentist",
            category = ReminderCategory.EVENT,
            dateKey = "2026-06-15",
            time = "1:15 PM",
            createdAtMs = 1L,
        )
        val morning = ReminderItem(
            id = "e2",
            text = "Morning Standup",
            category = ReminderCategory.EVENT,
            dateKey = "2026-06-15",
            time = "9:30 AM",
            createdAtMs = 2L,
        )
        val untimed = ReminderItem(
            id = "e3",
            text = "All Day Picnic",
            category = ReminderCategory.EVENT,
            dateKey = "2026-06-15",
            time = null,
            createdAtMs = 3L,
        )
        val tomorrow = ReminderItem(
            id = "e4",
            text = "Tomorrow Flight",
            category = ReminderCategory.EVENT,
            dateKey = "2026-06-16",
            time = "7:00 AM",
            createdAtMs = 4L,
        )

        val sorted = sortReminders(listOf(tomorrow, afternoon, untimed, morning))
        // All-day / untimed events sort to the top of the day
        assertEquals(listOf("e3", "e2", "e1", "e4"), sorted.map { it.id })

        // At 10:00 AM (600 min), morning 9:30 AM has already started so afternoon 1:15 PM should be selected.
        val nextAt10am = selectNextUpcomingEvent(sorted, todayKey = "2026-06-15", nowMinutes = 600)
        assertEquals("e1", nextAt10am?.id)

        // At 2:00 PM (840 min), both timed today events have started so today's all-day event is selected when present.
        val nextAt2pmWithAllDay = selectNextUpcomingEvent(sorted, todayKey = "2026-06-15", nowMinutes = 840)
        assertEquals("e3", nextAt2pmWithAllDay?.id)

        // When only timed events are present and today's have started, tomorrow's timed event is next.
        val nextAt2pmTimedOnly = selectNextUpcomingEvent(
            listOf(morning, afternoon, tomorrow),
            todayKey = "2026-06-15",
            nowMinutes = 840,
        )
        assertEquals("e4", nextAt2pmTimedOnly?.id)
    }

    @Test
    fun eventReminderWindowAndAutoCloseAtStartTime() {
        val today = "2026-06-15"
        val event = ReminderItem(
            id = "cal:primary:evt1",
            text = "School Pickup",
            category = ReminderCategory.EVENT,
            dateKey = today,
            time = "3:30 PM", // 15 * 60 + 30 = 930 minutes
        )

        // Window is 1..5 minutes before start (925..929 inclusive).
        org.junit.Assert.assertFalse(isEventWithinReminderWindow(event, today, nowMinutes = 924))
        org.junit.Assert.assertTrue(isEventWithinReminderWindow(event, today, nowMinutes = 925))
        org.junit.Assert.assertTrue(isEventWithinReminderWindow(event, today, nowMinutes = 929))
        org.junit.Assert.assertFalse(isEventWithinReminderWindow(event, today, nowMinutes = 930))

        val list = listOf(event)
        // Popup stays open 2 minutes before start when wake is enabled.
        org.junit.Assert.assertFalse(shouldAutoCloseEventAlert(event, list, today, nowMinutes = 928, wakeEnabled = true))
        // Popup auto-closes right at start time (930) and after start time (935).
        org.junit.Assert.assertTrue(shouldAutoCloseEventAlert(event, list, today, nowMinutes = 930, wakeEnabled = true))
        org.junit.Assert.assertTrue(shouldAutoCloseEventAlert(event, list, today, nowMinutes = 935, wakeEnabled = true))
        // Also closes if disabled, removed, or completed.
        org.junit.Assert.assertTrue(shouldAutoCloseEventAlert(event, list, today, nowMinutes = 928, wakeEnabled = false))
        org.junit.Assert.assertTrue(shouldAutoCloseEventAlert(event, emptyList(), today, nowMinutes = 928, wakeEnabled = true))
        org.junit.Assert.assertTrue(
            shouldAutoCloseEventAlert(
                event,
                listOf(event.copy(completed = true)),
                today,
                nowMinutes = 928,
                wakeEnabled = true,
            )
        )
    }

    @Test
    fun parseCalendarEventsExpandsMultiDayAllDayEvents() {
        val json = """
            {
              "items": [
                {
                  "id": "trip1",
                  "status": "confirmed",
                  "summary": "Beach Trip",
                  "start": { "date": "2026-07-10" },
                  "end": { "date": "2026-07-13" }
                }
              ]
            }
        """.trimIndent()

        val items = NernalRepository.parseCalendarEventsJson(
            jsonText = json,
            calendarId = "primary",
            zoneId = ZoneId.of("America/New_York"),
        )
        assertEquals(1, items.size)
        assertEquals("2026-07-10", items[0].dateKey)
        assertEquals("cal:primary:trip1", items[0].id)
        assertTrue(items[0].notes?.contains("Through 2026-07-12") == true)
    }

    @Test
    fun parseWeatherAndRainViewerJson() {
        val weatherJson = """
            {
              "current": {
                "temperature_2m": 74.6,
                "apparent_temperature": 76.2,
                "relative_humidity_2m": 58,
                "wind_speed_10m": 8.4,
                "weather_code": 2,
                "is_day": 1,
                "precipitation": 0.0
              },
              "daily": {
                "time": ["2026-06-15", "2026-06-16"],
                "weather_code": [2, 61],
                "temperature_2m_max": [82.1, 75.4],
                "temperature_2m_min": [61.9, 59.2],
                "precipitation_probability_max": [10, 70],
                "sunrise": ["2026-06-15T05:50"],
                "sunset": ["2026-06-15T20:35"]
              }
            }
        """.trimIndent()

        val weather = NernalRepository.parseWeatherJson(weatherJson, alerts = emptyList())
        assertEquals(75, weather.currentTempF)
        assertEquals(76, weather.apparentTempF)
        assertEquals(2, weather.daily.size)
        assertEquals("Today", weather.daily[0].dayLabel)
        assertEquals("Tue", weather.daily[1].dayLabel)
        assertEquals(70, weather.daily[1].precipChance)

        val radarJson = """
            {
              "host": "https://tilecache.rainviewer.com",
              "radar": {
                "past": [{ "time": 1700000000, "path": "/v2/radar/1700000000" }],
                "nowcast": [{ "time": 1700000600, "path": "/v2/radar/nowcast_1" }]
              }
            }
        """.trimIndent()
        val radar = NernalRepository.parseRainViewerJson(radarJson)
        assertEquals("https://tilecache.rainviewer.com", radar.host)
        assertEquals(2, radar.frames.size)
        org.junit.Assert.assertFalse(radar.frames[0].isForecast)
        org.junit.Assert.assertTrue(radar.frames[1].isForecast)
    }

    @Test
    fun parseSharedAlbumHtmlHelpersExtractTitleAndPhotos() {
        val html = """
            <html><head>
            <meta property="og:title" content="Summer Vacation &amp; Lake · Shared album">
            </head><body>
            <script>AF_initDataCallback({key: 'ds:1', hash: '1', data:[null,[["id1",["https://lh3.googleusercontent.com/abc",1600,1200],1700000000]], "tok2"], sideChannel: {}});</script>
            </body></html>
        """.trimIndent()

        assertEquals("Summer Vacation & Lake", NernalRepository.extractAlbumTitle(html))
        val (arr, nextTok) = NernalRepository.extractInitialItemsArray(html)
        org.junit.Assert.assertNotNull(arr)
        assertEquals("tok2", nextTok)

        val rawList = buildList {
            for (i in 0 until arr!!.length()) {
                add(arr.getJSONArray(i))
            }
        }
        val photos = NernalRepository.parseItemsToPhotos(rawList, albumTitle = "Summer Vacation & Lake", albumUrl = "https://photos.app.goo.gl/xyz")
        assertEquals(1, photos.size)
        assertEquals("id1", photos[0].id)
        assertEquals(1600, photos[0].width)
        assertEquals(1200, photos[0].height)
        assertEquals(1700000000000L, photos[0].timestampMs)
    }

    @Test
    fun appUpdateManagerVersionComparison() {
        assertTrue(com.nernal.frame.data.AppUpdateManager.isNewerVersion("v0.2.1", "0.2.0-oauth"))
        assertTrue(com.nernal.frame.data.AppUpdateManager.isNewerVersion("0.3.0", "0.2.0-oauth"))
        assertTrue(com.nernal.frame.data.AppUpdateManager.isNewerVersion("v1.0.0", "0.2.0-oauth"))
        assertFalse(com.nernal.frame.data.AppUpdateManager.isNewerVersion("v0.2.0", "0.2.0-oauth"))
        assertFalse(com.nernal.frame.data.AppUpdateManager.isNewerVersion("0.1.9", "0.2.0-oauth"))
        assertFalse(com.nernal.frame.data.AppUpdateManager.isNewerVersion("v0.2.0-oauth", "0.2.0-oauth"))
        assertFalse(com.nernal.frame.data.AppUpdateManager.isNewerVersion("", "0.2.0-oauth"))
    }

    @Test
    fun scrubSensitiveTokensRedactsBearerAndSecrets() {
        val raw = """
            Authorization: Bearer ya29.a0AfB_test_token_123456
            {"access_token":"secret_access_val","refresh_token":"1//0gTestRefreshToken","client_secret":"GOCSPX-TestSecretValue","geminiApiKey":"AIzaSyTestFakeKey1234567890abcdefg"}
            callback?code=4/0TestCode123&access_token=tokABC&key=AIzaSyAnotherFakeKey0987654321xyz
        """.trimIndent()
        val scrubbed = NernalRepository.scrubSensitiveTokens(raw)
        assertFalse(scrubbed.contains("ya29.a0AfB_test_token_123456"))
        assertFalse(scrubbed.contains("secret_access_val"))
        assertFalse(scrubbed.contains("1//0gTestRefreshToken"))
        assertFalse(scrubbed.contains("GOCSPX-TestSecretValue"))
        assertFalse(scrubbed.contains("AIzaSyTestFakeKey1234567890abcdefg"))
        assertFalse(scrubbed.contains("AIzaSyAnotherFakeKey0987654321xyz"))
        assertFalse(scrubbed.contains("4/0TestCode123"))
        assertFalse(scrubbed.contains("tokABC"))
        assertTrue(scrubbed.contains("[REDACTED]"))
    }

    @Test
    fun piUrlNormalizationAndCategoryMapping() {
        assertEquals("http://192.168.68.86:3000", com.nernal.frame.data.FramePrefs.normalizePiUrl("192.168.68.86"))
        assertEquals("http://192.168.68.86:3000", com.nernal.frame.data.FramePrefs.normalizePiUrl("http://192.168.68.86/"))
        assertEquals("http://touchscreen-pi.local:8080", com.nernal.frame.data.FramePrefs.normalizePiUrl("touchscreen-pi.local:8080"))
        assertEquals(ReminderCategory.EVENT, ReminderCategory.fromPi("calendar"))
        assertEquals(ReminderCategory.TASK, ReminderCategory.fromPi("shopping"))
        assertEquals(ReminderCategory.TASK, ReminderCategory.fromPi("task"))
    }

    @Test
    fun onDeviceVoiceEngineHandlesCommandsAndActions() {
        val weather = com.nernal.frame.data.WeatherData(
            currentTempF = 68,
            apparentTempF = 68,
            humidityPercent = 50,
            windMph = 5,
            weatherCode = 1,
            isDay = true,
            description = "Mainly Clear",
            precipInches = 0.0,
            sunriseIso = "06:45",
            sunsetIso = "17:15",
            daily = listOf(
                com.nernal.frame.data.DailyForecast("2026-11-21", "Today", 1, 72, 49, 10),
            ),
            alerts = emptyList(),
            fetchedAtMs = 1L,
        )
        val ctx = com.nernal.frame.data.VoiceContextSnapshot(
            clockTime = "9:15",
            clockAmPm = "AM",
            clockDate = "Saturday, Nov 21, 2026",
            todayKey = "2026-11-21",
            locationName = "MINERAL, VA",
            weather = weather,
            reminders = listOf(
                ReminderItem("e1", "Dentist", ReminderCategory.EVENT, dateKey = "2026-11-21", time = "2:00 PM"),
                ReminderItem("t1", "Buy eggs", ReminderCategory.TASK),
            ),
            isFullscreen = false,
            isCalendarPrimary = false,
            showRadarModal = false,
        )

        val timeRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("What time is it?", ctx)
        assertTrue(timeRes.spokenText.contains("9:15 AM"))

        val weatherRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("What is the weather forecast?", ctx)
        assertTrue(weatherRes.spokenText.contains("68 degrees"))
        assertTrue(weatherRes.spokenText.contains("72"))

        val briefRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("Give me my morning briefing", ctx)
        assertTrue(briefRes.spokenText.contains("Dentist"))
        assertTrue(briefRes.spokenText.contains("Buy eggs"))

        val addTaskRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("Remind me to pick up milk", ctx)
        val addAction = addTaskRes.actions.filterIsInstance<com.nernal.frame.data.VoiceAction.AddReminder>().first()
        assertEquals("pick up milk", addAction.text)
        assertEquals(ReminderCategory.TASK, addAction.category)

        val radarRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("Open radar", ctx)
        assertEquals(
            "open_radar",
            radarRes.actions.filterIsInstance<com.nernal.frame.data.VoiceAction.DashboardCommand>().first().command,
        )

        val byeRes = com.nernal.frame.data.OnDeviceVoiceEngine.handleCommand("Goodbye", ctx)
        assertTrue(byeRes.shouldEndConversation)
    }

    @Test
    fun geminiVisionHintAndMotionDetection() {
        assertTrue(com.nernal.frame.data.GeminiAssistantClient.looksLikeVisionQuestion("What am I holding in my hand?"))
        assertTrue(com.nernal.frame.data.GeminiAssistantClient.looksLikeVisionQuestion("Read this recipe card"))
        assertFalse(com.nernal.frame.data.GeminiAssistantClient.looksLikeVisionQuestion("What time is my appointment?"))

        val staticFrame = ByteArray(32 * 24) { 100.toByte() }
        val lightingShiftFrame = ByteArray(32 * 24) { 120.toByte() }
        assertFalse(com.nernal.frame.hardware.CameraMotionController.detectGridMotion(staticFrame, lightingShiftFrame))

        val movedFrame = staticFrame.copyOf()
        for (i in 0 until 200) movedFrame[i] = 220.toByte()
        assertTrue(com.nernal.frame.hardware.CameraMotionController.detectGridMotion(staticFrame, movedFrame))
    }

    @Test
    fun parsePiMemoryBookJsonExtractsRecipesAndNotes() {
        val json = """
            {
              "notebooks": [
                {"id": "recipes", "name": "Recipes"},
                {"id": "family", "name": "Family"}
              ],
              "docs": [
                {
                  "id": "recipes/chili",
                  "notebookId": "recipes",
                  "title": "Grandma's Chili",
                  "summary": "Classic beef chili",
                  "content": "Simmer slowly.",
                  "recipe": {
                    "ingredients": ["1 lb beef", "1 can kidney beans"],
                    "steps": ["Brown beef", "Add beans"]
                  },
                  "updatedAt": "2026-11-18T10:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val entries = NernalRepository.parsePiMemoryBookJson(json)
        assertEquals(1, entries.size)
        assertEquals("Recipes", entries[0].notebook)
        assertEquals("Grandma's Chili", entries[0].title)
        assertTrue(entries[0].content.contains("1 lb beef"))
        assertTrue(entries[0].content.contains("Brown beef"))
        assertTrue(entries[0].fromPi)
    }

    @Test
    fun extractsGeminiApiKeyCandidatesFromTasksOnlyAndAlertKeysAreStable() {
        val fakeKey = "AIzaSyD1234567890abcdefghijklmnopqrstuv"
        val items = listOf(
            ReminderItem("t1", "Gemini key $fakeKey", ReminderCategory.TASK),
            ReminderItem("t2", "Buy milk", ReminderCategory.TASK, notes = "No key here"),
            ReminderItem("e1", "Event with $fakeKey", ReminderCategory.EVENT),
        )
        val candidates = NernalRepository.extractGeminiKeyCandidates(items)
        assertEquals(1, candidates.size)
        assertEquals("t1", candidates[0].taskId)
        assertEquals("Gemini key", candidates[0].taskTitle)
        assertEquals(fakeKey, candidates[0].apiKey)
        assertTrue(candidates[0].maskedKey.startsWith("AIzaSyD1"))
        assertTrue(candidates[0].maskedKey.endsWith("stuv"))

        val alert = com.nernal.frame.data.WeatherAlert(
            event = "Wind Advisory",
            headline = "Wind Advisory issued until 8 PM",
            severity = "Moderate",
            description = "Gusts up to 45 mph.",
        )
        assertEquals("Wind Advisory|Wind Advisory issued until 8 PM", alert.alertKey())
    }

    @Test
    fun alarmConfigFormats12HourTimesAndDefaults() {
        val def = com.nernal.frame.data.AlarmConfig()
        assertFalse(def.enabled)
        assertEquals("7:00 AM", def.formattedTime)
        assertEquals(com.nernal.frame.data.AlarmBriefTiming.ON_DISMISS, def.speakBriefTiming)

        assertEquals("12:05 AM", def.copy(hour24 = 0, minute = 5).formattedTime)
        assertEquals("12:30 PM", def.copy(hour24 = 12, minute = 30).formattedTime)
        assertEquals("6:45 PM", def.copy(hour24 = 18, minute = 45).formattedTime)
    }

    @Test
    fun extendedWeatherParsingAndAssessmentHelpersWork() {
        val weatherJson = """
            {
              "current": {
                "temperature_2m": 52.3,
                "apparent_temperature": 47.8,
                "relative_humidity_2m": 78,
                "wind_speed_10m": 16.4,
                "wind_gusts_10m": 28.2,
                "wind_direction_10m": 225,
                "cloud_cover": 85,
                "uv_index": 2.4,
                "weather_code": 61,
                "is_day": 1,
                "precipitation": 0.12
              },
              "daily": {
                "time": ["2026-11-25", "2026-11-26"],
                "weather_code": [61, 0],
                "temperature_2m_max": [58.0, 44.2],
                "temperature_2m_min": [38.0, 29.4],
                "apparent_temperature_max": [54.0, 39.0],
                "apparent_temperature_min": [32.0, 22.0],
                "precipitation_probability_max": [75, 5],
                "precipitation_sum": [0.45, 0.0],
                "wind_speed_10m_max": [18.0, 12.0],
                "wind_gusts_10m_max": [30.0, 18.0],
                "wind_direction_10m_dominant": [210, 315],
                "uv_index_max": [3.5, 6.8],
                "sunrise": ["2026-11-25T07:02", "2026-11-26T07:03"],
                "sunset": ["2026-11-25T16:54", "2026-11-26T16:53"]
              },
              "hourly": {
                "time": ["2026-11-25T09:00", "2026-11-25T10:00", "2026-11-26T09:00"],
                "temperature_2m": [50.0, 52.0, 36.0],
                "apparent_temperature": [46.0, 48.0, 30.0],
                "precipitation_probability": [60, 75, 5],
                "precipitation": [0.05, 0.10, 0.0],
                "weather_code": [61, 61, 0],
                "wind_speed_10m": [14.0, 16.0, 10.0],
                "relative_humidity_2m": [80, 82, 55]
              }
            }
        """.trimIndent()

        val weather = NernalRepository.parseWeatherJson(weatherJson, alerts = emptyList())
        assertEquals(28, weather.windGustsMph)
        assertEquals(225, weather.windDirectionDeg)
        assertEquals(85, weather.cloudCoverPercent)
        assertEquals(2.4, weather.uvIndex!!, 0.01)
        assertEquals(3, weather.hourly.size)
        assertEquals(9, weather.hourly[0].hour24)
        assertEquals("2026-11-26", weather.hourly[2].dateIso)

        val today = weather.daily[0]
        assertEquals(54, today.apparentMaxTempF)
        assertEquals(0.45, today.precipSumInches, 0.001)
        assertEquals(30, today.maxWindGustsMph)
        assertEquals("2026-11-25T07:02", today.sunriseIso)

        assertEquals("SW", com.nernal.frame.data.windDirectionCompass(225))
        assertEquals("N", com.nernal.frame.data.windDirectionCompass(355))
        assertEquals("High", com.nernal.frame.data.uvIndexCategory(6.8))
        assertEquals("7:02 AM", com.nernal.frame.data.formatWeatherTimeIso("2026-11-25T07:02"))
        assertEquals("4:54 PM", com.nernal.frame.data.formatWeatherTimeIso("2026-11-25T16:54"))

        val todayAssessment = com.nernal.frame.data.buildWeatherAssessment(weather, today, isToday = true)
        assertTrue(todayAssessment.contains("52°F"))
        assertTrue(todayAssessment.contains("75% chance"))
        assertTrue(todayAssessment.contains("gusts up to 28 mph"))
        assertTrue(todayAssessment.contains("umbrella"))

        val tomorrow = weather.daily[1]
        val tomorrowAssessment = com.nernal.frame.data.buildWeatherAssessment(weather, tomorrow, isToday = false)
        assertTrue(tomorrowAssessment.contains("44°F"))
        assertTrue(tomorrowAssessment.contains("high UV"))
        assertTrue(tomorrowAssessment.contains("freezing overnight lows"))
    }

    @Test
    fun deviceCapabilitiesVoiceRequiresOnDeviceSpeechRecognition() {
        val noSpeech = com.nernal.frame.data.DeviceCapabilities(
            hasCamera = true,
            hasMicrophone = true,
            hasAudioOutput = true,
            hasOnDeviceSpeech = false,
        )
        assertFalse(noSpeech.hasVoiceInputAndOutput)

        val noMic = com.nernal.frame.data.DeviceCapabilities(
            hasMicrophone = false,
            hasAudioOutput = true,
            hasOnDeviceSpeech = true,
        )
        assertFalse(noMic.hasVoiceInputAndOutput)

        val allPresent = com.nernal.frame.data.DeviceCapabilities(
            hasMicrophone = true,
            hasAudioOutput = true,
            hasOnDeviceSpeech = true,
        )
        assertTrue(allPresent.hasVoiceInputAndOutput)
    }

    @Test
    fun parseLocationQueryHandlesUsZipsAndCommaOptionalStates() {
        val zip5 = NernalRepository.parseLocationQuery("23117")
        assertEquals("23117", zip5.searchName)
        assertEquals("US", zip5.countryCode)
        assertNull(zip5.stateNameFilter)

        val zip9 = NernalRepository.parseLocationQuery(" 23117-1234 ")
        assertEquals("23117", zip9.searchName)
        assertEquals("US", zip9.countryCode)

        val noComma = NernalRepository.parseLocationQuery("Mineral VA")
        assertEquals("Mineral", noComma.searchName)
        assertEquals("US", noComma.countryCode)
        assertEquals("Virginia", noComma.stateNameFilter)

        val withComma = NernalRepository.parseLocationQuery("Mineral, VA")
        assertEquals("Mineral", withComma.searchName)
        assertEquals("US", withComma.countryCode)
        assertEquals("Virginia", withComma.stateNameFilter)

        val austin = NernalRepository.parseLocationQuery("Austin tx")
        assertEquals("Austin", austin.searchName)
        assertEquals("US", austin.countryCode)
        assertEquals("Texas", austin.stateNameFilter)

        val intl = NernalRepository.parseLocationQuery("London")
        assertEquals("London", intl.searchName)
        assertNull(intl.countryCode)
        assertNull(intl.stateNameFilter)

        assertTrue(com.nernal.frame.data.CalendarViewMode.NONE in com.nernal.frame.data.CalendarViewMode.entries)
    }

    @Test
    fun parseWavPcmExtractsHeaderAndFallsBackToRawPcm() {
        val pcmLen = 16
        val wav = ByteArray(44 + pcmLen)
        "RIFF".toByteArray().copyInto(wav, 0)
        "WAVE".toByteArray().copyInto(wav, 8)
        "fmt ".toByteArray().copyInto(wav, 12)
        wav[16] = 16 // fmt chunk size
        wav[20] = 1 // PCM format
        wav[22] = 1 // mono
        // 24000 Hz little-endian (0x00005DC0)
        wav[24] = 0xC0.toByte()
        wav[25] = 0x5D
        "data".toByteArray().copyInto(wav, 36)
        wav[40] = pcmLen.toByte()

        val parsed = com.nernal.frame.hardware.VoiceAndAudioController.parseWavPcm(wav)
        assertNotNull(parsed)
        assertEquals(24_000, parsed!!.sampleRate)
        assertEquals(1, parsed.channels)
        assertEquals(44, parsed.dataOffset)
        assertEquals(pcmLen, parsed.dataLength)

        val rawFallback = com.nernal.frame.hardware.VoiceAndAudioController.parseWavPcm(ByteArray(32))
        assertNotNull(rawFallback)
        assertEquals(24_000, rawFallback!!.sampleRate)
        assertEquals(0, rawFallback.dataOffset)
        assertEquals(32, rawFallback.dataLength)
    }

    @Test
    fun alarmNextOccurrenceLabelFormatsTodayTomorrowAndWeekday() {
        val wedEvening = java.time.ZonedDateTime.of(2026, 11, 25, 20, 30, 0, 0, ZoneId.of("America/New_York")) // Wednesday = 3

        val disabled = com.nernal.frame.data.AlarmConfig(enabled = false, hour24 = 7, minute = 0)
        assertNull(disabled.nextOccurrenceLabel(wedEvening))

        val laterToday = com.nernal.frame.data.AlarmConfig(enabled = true, hour24 = 21, minute = 15, daysOfWeek = setOf(3))
        assertEquals("Today · 9:15 PM", laterToday.nextOccurrenceLabel(wedEvening))

        val tomorrowMorning = com.nernal.frame.data.AlarmConfig(enabled = true, hour24 = 7, minute = 0, daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7))
        assertEquals("Tomorrow · 7:00 AM", tomorrowMorning.nextOccurrenceLabel(wedEvening))

        val fridayOnly = com.nernal.frame.data.AlarmConfig(enabled = true, hour24 = 6, minute = 30, daysOfWeek = setOf(5))
        assertEquals("Fri · 6:30 AM", fridayOnly.nextOccurrenceLabel(wedEvening))
    }

    @Test
    fun youtubeChannelExtractionAndUrlNormalization() {
        val sampleId = "UCHnyfMqiRRG1u-2MsSQLbXA"
        assertEquals(sampleId, com.nernal.frame.data.extractYouTubeChannelId(sampleId))
        assertEquals(sampleId, com.nernal.frame.data.extractYouTubeChannelId("https://www.youtube.com/channel/$sampleId/videos"))
        assertEquals(sampleId, com.nernal.frame.data.extractYouTubeChannelId("""{"externalId":"$sampleId"}"""))
        assertEquals(sampleId, com.nernal.frame.data.extractYouTubeChannelId("https://www.youtube.com/feeds/videos.xml?channel_id=$sampleId"))
        assertNull(com.nernal.frame.data.extractYouTubeChannelId("@Veritasium"))

        assertEquals("https://www.youtube.com/@Veritasium", com.nernal.frame.data.normalizeYouTubeChannelUrl("@Veritasium"))
        assertEquals("https://www.youtube.com/@Veritasium", com.nernal.frame.data.normalizeYouTubeChannelUrl("Veritasium"))
        assertEquals("https://youtube.com/@Veritasium", com.nernal.frame.data.normalizeYouTubeChannelUrl("youtube.com/@Veritasium"))
    }

    @Test
    fun parseYouTubeRssFeedAndSelectRandomUnwatched() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns="http://www.w3.org/2005/Atom">
              <title>Science &amp; Tech</title>
              <entry>
                <yt:videoId>short123456</yt:videoId>
                <title>Quick Short</title>
                <link rel="alternate" href="https://www.youtube.com/shorts/short123456"/>
                <author><name>Science &amp; Tech</name></author>
                <published>2026-12-04T10:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>fullVid0001</yt:videoId>
                <title>Deep Dive &quot;Part 1&quot;</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=fullVid0001"/>
                <author><name>Science &amp; Tech</name></author>
                <published>2026-12-03T10:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>fullVid0002</yt:videoId>
                <title>Deep Dive Part 2</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=fullVid0002"/>
                <author><name>Science &amp; Tech</name></author>
                <published>2026-12-02T10:00:00+00:00</published>
              </entry>
            </feed>
        """.trimIndent()

        val (channelTitle, videos) = com.nernal.frame.data.parseYouTubeRssFeed(xml)
        assertEquals("Science & Tech", channelTitle)
        assertEquals(3, videos.size)
        assertTrue(videos[0].isShort)
        org.junit.Assert.assertFalse(videos[1].isShort)
        assertEquals("Deep Dive \"Part 1\"", videos[1].title)

        // Prefers non-Shorts and skips watched video IDs.
        val picked = com.nernal.frame.data.selectRandomUnwatchedVideo(
            pool = videos,
            watchedIds = listOf("fullVid0001"),
            random = kotlin.random.Random(42),
        )
        assertEquals("fullVid0002", picked?.videoId)

        // When all full-length videos are watched, cycles back while avoiding current video.
        val recycled = com.nernal.frame.data.selectRandomUnwatchedVideo(
            pool = videos,
            watchedIds = listOf("fullVid0001", "fullVid0002"),
            excludeVideoId = "fullVid0002",
            random = kotlin.random.Random(42),
        )
        assertEquals("fullVid0001", recycled?.videoId)
    }

    @Test
    fun parseYouTubeSubscriptionsJsonExtractsChannelsAndPageToken() {
        val json = """
            {
              "nextPageToken": "CAUQAA",
              "items": [
                {
                  "snippet": {
                    "title": "Veritasium",
                    "resourceId": { "channelId": "UCHnyfMqiRRG1u-2MsSQLbXA" }
                  }
                },
                {
                  "snippet": {
                    "title": "3Blue1Brown",
                    "resourceId": { "channelId": "UCYO_jab_esuFRV4b17AJtAw" }
                  }
                },
                {
                  "snippet": {
                    "title": "Missing ID",
                    "resourceId": {}
                  }
                }
              ]
            }
        """.trimIndent()

        val (channels, nextToken) = NernalRepository.parseYouTubeSubscriptionsJson(json)
        assertEquals("CAUQAA", nextToken)
        assertEquals(2, channels.size)
        assertEquals("UCHnyfMqiRRG1u-2MsSQLbXA", channels[0].channelId)
        assertEquals("Veritasium", channels[0].displayTitle)
        assertEquals("UCYO_jab_esuFRV4b17AJtAw", channels[1].channelId)
        assertEquals("3Blue1Brown", channels[1].displayTitle)
    }

    @Test
    fun youtubeOAuthFlowIsIsolatedFromMainScopesAndIncrementalGrants() {
        org.junit.Assert.assertFalse(
            GoogleAuthManager.OAUTH_SCOPES.any { it.contains("youtube") },
        )
        assertEquals(
            listOf("https://www.googleapis.com/auth/youtube.readonly"),
            GoogleAuthManager.YOUTUBE_OAUTH_SCOPES,
        )
        val ytAuthUrl = GoogleAuthManager.buildAuthorizationUrl(
            clientId = "test-client",
            redirectUri = "http://localhost:3000/auth/callback",
            codeChallenge = "challenge",
            state = "state123",
            scopes = GoogleAuthManager.YOUTUBE_OAUTH_SCOPES,
            includeGrantedScopes = false,
        )
        assertTrue(ytAuthUrl.contains("youtube.readonly"))
        org.junit.Assert.assertFalse(ytAuthUrl.contains("include_granted_scopes"))
        org.junit.Assert.assertFalse(ytAuthUrl.contains("photospicker"))
        org.junit.Assert.assertFalse(ytAuthUrl.contains("drive.file"))
    }

    @Test
    fun alarmFireKeyIfDueSupportsCatchUpWindowAndDeduplication() {
        val zone = ZoneId.of("America/New_York")
        // Monday 2026-12-07 = dayOfWeek 1
        val cfg = com.nernal.frame.data.AlarmConfig(
            enabled = true,
            hour24 = 18,
            minute = 50,
            daysOfWeek = setOf(1),
        )
        val before = java.time.ZonedDateTime.of(2026, 12, 7, 18, 49, 55, 0, zone)
        assertNull(cfg.alarmFireKeyIfDue(before, null))

        val exact = java.time.ZonedDateTime.of(2026, 12, 7, 18, 50, 12, 0, zone)
        val key = cfg.alarmFireKeyIfDue(exact, null)
        assertEquals("2026-12-07@18:50", key)

        // Already fired today -> null
        assertNull(cfg.alarmFireKeyIfDue(exact, key))

        // Catch-up window +2 min still fires if not yet fired
        val plusTwo = java.time.ZonedDateTime.of(2026, 12, 7, 18, 52, 0, 0, zone)
        assertEquals("2026-12-07@18:50", cfg.alarmFireKeyIfDue(plusTwo, null))

        // +3 min is outside catch-up window
        val plusThree = java.time.ZonedDateTime.of(2026, 12, 7, 18, 53, 0, 0, zone)
        assertNull(cfg.alarmFireKeyIfDue(plusThree, null))

        // Disabled -> null
        assertNull(cfg.copy(enabled = false).alarmFireKeyIfDue(exact, null))
    }
}
