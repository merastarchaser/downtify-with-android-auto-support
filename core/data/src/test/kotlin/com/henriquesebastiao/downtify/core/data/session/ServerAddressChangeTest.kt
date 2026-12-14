package com.henriquesebastiao.downtify.core.data.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.henriquesebastiao.downtify.core.data.sync.RoomLibraryStore
import com.henriquesebastiao.downtify.core.model.Capabilities
import com.henriquesebastiao.downtify.core.model.ServerInfo
import com.henriquesebastiao.downtify.core.network.ServerProbe
import com.henriquesebastiao.downtify.core.network.session.Session
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerAddressChangeTest {
    private val original = Session("http://192.168.1.2:8000", "same-server", "Home", "device", "private-token")
    private var session = original
    private val sessions = mockk<SessionStore> {
        every { current } answers { this@ServerAddressChangeTest.session }
        every { update(any()) } answers {
            this@ServerAddressChangeTest.session =
                firstArg<(Session) -> Session>()(this@ServerAddressChangeTest.session)
        }
    }
    private val probe = mockk<ServerProbe>()
    private val library = mockk<RoomLibraryStore>()
    private val destination = "http://100.64.1.2:8000"
    private val info = ServerInfo("same-server", "Home", "Downtify", "3.7.0", 1, false, Capabilities())
    private val prefs = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    @Test
    fun `same server keeps credentials and never touches library or downloads`() = runTest {
        coEvery { probe.probe(destination) } returns ServerProbe.Result.Found(destination, info)

        assertEquals(AddressChangeResult.Changed, repository().changeAddress(destination))

        assertEquals(original.copy(baseUrl = destination), session)
        verify { library wasNot Called }
    }

    @Test
    fun `another server cannot receive this session`() = runTest {
        coEvery { probe.probe(destination) } returns
            ServerProbe.Result.Found(destination, info.copy(serverId = "different-server"))

        assertEquals(AddressChangeResult.DifferentServer, repository().changeAddress(destination))

        assertEquals(original, session)
        verify(exactly = 0) { sessions.update(any()) }
        verify { library wasNot Called }
    }

    @Test
    fun `unreachable or invalid address leaves old session intact`() = runTest {
        val repository = repository()
        coEvery { probe.probe(destination) } returns ServerProbe.Result.Unreachable
        assertEquals(AddressChangeResult.Unreachable, repository.changeAddress(destination))
        coEvery { probe.probe(destination) } returns ServerProbe.Result.InvalidAddress
        assertEquals(AddressChangeResult.InvalidAddress, repository.changeAddress(destination))
        assertEquals(original, session)
        verify(exactly = 0) { sessions.update(any()) }
    }

    @Test
    fun `session changed during probe is not overwritten`() = runTest {
        val replacement = original.copy(deviceId = "another-device")
        coEvery { probe.probe(destination) } coAnswers {
            session = replacement
            ServerProbe.Result.Found(destination, info)
        }

        assertEquals(AddressChangeResult.SessionChanged, repository().changeAddress(destination))
        assertEquals(replacement, session)
    }

    private fun TestScope.repository() = ServerRepository(
        context = mockk(),
        sessions = sessions,
        probe = probe,
        pairing = mockk(),
        apis = mockk(),
        library = library,
        prefs = prefs,
        scope = backgroundScope,
    )
}
