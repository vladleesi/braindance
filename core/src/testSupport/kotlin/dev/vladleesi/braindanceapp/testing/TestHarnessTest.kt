// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.testing

import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.home.HomeViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertIs

class TestHarnessTest : ViewModelTest() {
    @Test
    fun homeViewModelLoadsThroughTheMockBackend() =
        runTest(dispatcher) {
            val client = mockBackendClient(dispatcher) { respondJson("""[{"id":1,"name":"A"}]""") }
            val viewModel =
                HomeViewModel(
                    homeRepo = HomeRepo(GamesRemote(client)),
                    gamerPowerRepo = GamerPowerRepo(GamerPowerRemote(client)),
                )

            viewModel.load()
            advanceUntilIdle()

            assertIs<SectionState.Success<*>>(viewModel.trendingNow.value)
        }
}
