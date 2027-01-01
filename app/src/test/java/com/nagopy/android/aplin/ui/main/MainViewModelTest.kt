package com.nagopy.android.aplin.ui.main

import android.app.ActivityManager
import com.nagopy.android.aplin.domain.model.PackageModel
import com.nagopy.android.aplin.domain.model.PackagesModel
import com.nagopy.android.aplin.domain.usecase.LoadPackagesUseCase
import com.nagopy.android.aplin.ui.prefs.SortOrder
import com.nagopy.android.aplin.ui.prefs.UserDataStore
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Every load waits until the test finishes it, so the tests can look at the state while the app is loading. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val sortOrder = MutableStateFlow(SortOrder.AppName)
    private val loads = mutableListOf<CompletableDeferred<PackagesModel>>()
    private lateinit var viewModel: MainViewModel

    private val state get() = viewModel.viewModelState.value

    // Sorting by label and sorting by package name give different orders.
    private val atlas = createPackageModel("com.example.z", "Atlas")
    private val browser = createPackageModel("com.example.a", "Browser")

    @Before
    fun setUp() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val loadPackagesUseCase = mockk<LoadPackagesUseCase>()
        coEvery { loadPackagesUseCase.execute() } coAnswers {
            CompletableDeferred<PackagesModel>().also { loads += it }.await()
        }
        viewModel =
            MainViewModel(
                activityManager = mockk<ActivityManager>(relaxed = true),
                packageManager = mockk(),
                loadPackagesUseCase = loadPackagesUseCase,
                ioDispatcher = dispatcher,
                userDataStore = mockk<UserDataStore>().also { every { it.sortOrder } returns sortOrder },
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun start_loadsTheAppsOnce() {
        assertNull(state.packagesModel)

        finishLoad(0, atlas, browser)

        assertEquals(createPackagesModel(atlas, browser), state.packagesModel)
        assertFalse(state.isLoading)
        assertEquals(1, loads.size)
    }

    @Test
    fun updatePackages_keepsTheOldListUntilTheNewOneIsReady() {
        finishLoad(0, atlas)

        viewModel.updatePackages()

        assertTrue(state.isLoading)
        assertEquals(createPackagesModel(atlas), state.packagesModel)

        finishLoad(1, browser)

        assertFalse(state.isLoading)
        assertEquals(createPackagesModel(browser), state.packagesModel)
    }

    @Test
    fun updatePackages_duringALoad_loadsOnceMoreAfterwards() {
        // An app may change after the running load has read it.
        repeat(3) { viewModel.updatePackages() }
        assertEquals(1, loads.size)

        finishLoad(0, atlas)
        assertEquals(2, loads.size)

        finishLoad(1, browser)
        assertEquals(2, loads.size)
        assertEquals(createPackagesModel(browser), state.packagesModel)
    }

    @Test
    fun loadedApps_areInTheStoredSortOrder() {
        sortOrder.value = SortOrder.AppPackageName

        finishLoad(0, atlas, browser)

        assertEquals(createPackagesModel(browser, atlas), state.packagesModel)
    }

    @Test
    fun newSortOrder_sortsTheShownAppsWithoutLoading() {
        finishLoad(0, atlas, browser)

        sortOrder.value = SortOrder.AppPackageName

        assertEquals(createPackagesModel(browser, atlas), state.packagesModel)
        assertEquals(1, loads.size)
    }

    @Test
    fun start_isLoadingUntilTheAppsAreReady() {
        // The stored sort order has already arrived. Only the load may end the loading.
        assertTrue(state.isLoading)
    }

    @Test
    fun newSortOrder_duringALoad_keepsLoading() {
        finishLoad(0, atlas, browser)
        viewModel.updatePackages()

        sortOrder.value = SortOrder.AppPackageName

        assertEquals(createPackagesModel(browser, atlas), state.packagesModel)
        assertTrue(state.isLoading)

        finishLoad(1, atlas, browser)

        assertEquals(createPackagesModel(browser, atlas), state.packagesModel)
        assertFalse(state.isLoading)
    }

    @Test
    fun search_staysAsItIsWhenTheAppsAreLoadedOrSortedAgain() {
        finishLoad(0, atlas)
        viewModel.updateSearchWidgetState(SearchWidgetState.OPENED)
        viewModel.updateSearchTextState("atl")

        viewModel.updatePackages()
        finishLoad(1, atlas, browser)
        sortOrder.value = SortOrder.AppPackageName

        assertEquals(SearchWidgetState.OPENED, state.searchWidgetState)
        assertEquals("atl", state.searchText)
        // The screens narrow the lists. The state keeps every app for when the search is closed.
        assertEquals(createPackagesModel(browser, atlas), state.packagesModel)
    }

    @Test
    fun search_isClosedAtFirstAndCanBeClosedAgain() {
        assertEquals(SearchWidgetState.CLOSED, state.searchWidgetState)
        viewModel.updateSearchWidgetState(SearchWidgetState.OPENED)
        viewModel.updateSearchTextState("atl")

        // The first tap on the cross clears the text and the second one closes the search.
        viewModel.updateSearchTextState("")
        assertEquals("", state.searchText)
        assertEquals(SearchWidgetState.OPENED, state.searchWidgetState)

        viewModel.updateSearchWidgetState(SearchWidgetState.CLOSED)
        assertEquals(SearchWidgetState.CLOSED, state.searchWidgetState)
    }

    private fun finishLoad(
        index: Int,
        vararg packages: PackageModel,
    ) {
        loads[index].complete(createPackagesModel(*packages))
    }

    private fun createPackagesModel(vararg packages: PackageModel) = packages.toList().let { PackagesModel(it, it, it, it) }

    private fun createPackageModel(
        packageName: String,
        label: String,
    ) = PackageModel(packageName, label, mockk(), true, 0L, 0L, null)
}
