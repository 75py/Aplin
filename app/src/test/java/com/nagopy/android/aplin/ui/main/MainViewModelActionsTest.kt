package com.nagopy.android.aplin.ui.main

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Parcelable
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.ShareCompat
import com.nagopy.android.aplin.R
import com.nagopy.android.aplin.domain.model.PackageModel
import com.nagopy.android.aplin.ui.prefs.SortOrder
import com.nagopy.android.aplin.ui.prefs.UserDataStore
import io.mockk.EqMatcher
import io.mockk.OfTypeMatcher
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** What Aplin asks other apps to do. Android's classes do nothing in unit tests, so mocks record the calls. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelActionsTest {
    private val activity = mockk<Activity>()
    private val toast = mockk<Toast>()
    private val app = PackageModel("com.example.maps", "Atlas", mockk(), true, 0L, 0L, null)
    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        // This dispatcher runs nothing by itself, so no load starts.
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        mockkStatic(Uri::class, Toast::class)
        mockkConstructor(Intent::class, ShareCompat.IntentBuilder::class)
        every { activity.isInMultiWindowMode } returns false
        every { activity.startActivity(any()) } just runs
        every { Toast.makeText(activity, R.string.web_search_unavailable, any()) } returns toast
        every { toast.show() } just runs
        viewModel =
            MainViewModel(
                activityManager = mockk(relaxed = true),
                packageManager = mockk(),
                loadPackagesUseCase = mockk(),
                ioDispatcher = dispatcher,
                userDataStore = mockk<UserDataStore>().also { every { it.sortOrder } returns flowOf(SortOrder.DEFAULT) },
            )
    }

    @After
    fun tearDown() {
        unmockkAll()
        Dispatchers.resetMain()
    }

    @Test
    fun startDetailSettingsActivity_opensTheSettingsOfTheApp() {
        val flags = recordFlagsOfAppSettings()

        viewModel.startDetailSettingsActivity(activity, "com.example.maps")

        verify(exactly = 1) { activity.startActivity(any()) }
        assertEquals(emptyList<Int>(), flags)
    }

    @Test
    fun startDetailSettingsActivity_inASplitScreen_opensInTheOtherHalf() {
        val flags = recordFlagsOfAppSettings()
        every { activity.isInMultiWindowMode } returns true

        viewModel.startDetailSettingsActivity(activity, "com.example.maps")

        verify(exactly = 1) { activity.startActivity(any()) }
        assertEquals(
            setOf(
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT,
                Intent.FLAG_ACTIVITY_NEW_TASK,
                Intent.FLAG_ACTIVITY_CLEAR_TASK,
            ),
            flags.toSet(),
        )
    }

    @Test
    fun startDetailSettingsActivity_dropsTheProcessName() {
        recordFlagsOfAppSettings()

        viewModel.startDetailSettingsActivity(activity, "com.example.maps:remote")

        verify(exactly = 1) { activity.startActivity(any()) }
    }

    @Test
    fun startDetailSettingsActivity_withoutSettings_doesNotCrash() {
        recordFlagsOfAppSettings()
        every { activity.startActivity(any()) } throws ActivityNotFoundException()

        viewModel.startDetailSettingsActivity(activity, "com.example.maps")

        verify(exactly = 1) { activity.startActivity(any()) }
    }

    @Test
    fun searchByWeb_searchesForTheLabelAndThePackageName() {
        prepareWebSearch(isInstalled = true)

        viewModel.searchByWeb(activity, app)

        verify(exactly = 1) { activity.startActivity(any()) }
        verify(exactly = 0) { toast.show() }
    }

    @Test
    fun searchByWeb_withoutASearchApp_saysSo() {
        prepareWebSearch(isInstalled = false)

        viewModel.searchByWeb(activity, app)

        verify(exactly = 0) { activity.startActivity(any()) }
        verify(exactly = 1) { toast.show() }
    }

    @Test
    fun searchByWeb_whenTheSearchAppDoesNotStart_saysSo() {
        prepareWebSearch(isInstalled = true)
        every { activity.startActivity(any()) } throws SecurityException()

        viewModel.searchByWeb(activity, app)

        verify(exactly = 1) { toast.show() }
    }

    @Test
    fun sharePackages_sharesOnePackageNamePerLine() {
        prepareIntentOfShareCompat()
        val texts = mutableListOf<CharSequence>()
        every { anyConstructed<ShareCompat.IntentBuilder>().setText(capture(texts)) } answers
            { self as ShareCompat.IntentBuilder }
        every { anyConstructed<ShareCompat.IntentBuilder>().setType("text/plain") } answers
            { self as ShareCompat.IntentBuilder }
        every { anyConstructed<ShareCompat.IntentBuilder>().startChooser() } just runs

        viewModel.sharePackages(activity, listOf(app, app.copy(packageName = "com.example.another")))

        assertEquals(listOf("com.example.maps\ncom.example.another"), texts)
        verify(exactly = 1) { anyConstructed<ShareCompat.IntentBuilder>().startChooser() }
    }

    /** Any other address makes the test fail, because [Uri.parse] has no answer for it. */
    private fun recordFlagsOfAppSettings(): List<Int> {
        every { Uri.parse("package:com.example.maps") } returns mockk()
        val flags = mutableListOf<Int>()
        every {
            constructedWith<Intent>(EqMatcher(Settings.ACTION_APPLICATION_DETAILS_SETTINGS), OfTypeMatcher<Uri>(Uri::class))
                .addFlags(capture(flags))
        } answers { self as Intent }
        return flags
    }

    /** The builder fills an [Intent] as soon as it is created. */
    private fun prepareIntentOfShareCompat() {
        every { activity.packageName } returns "com.nagopy.android.aplin"
        every { activity.componentName } returns mockk()
        every { anyConstructed<Intent>().setAction(any()) } answers { self as Intent }
        every { anyConstructed<Intent>().addFlags(any()) } answers { self as Intent }
        every { anyConstructed<Intent>().putExtra(any(), any<String>()) } answers { self as Intent }
        every { anyConstructed<Intent>().putExtra(any(), any<Parcelable>()) } answers { self as Intent }
    }

    /** Any other search makes the test fail, because the [Intent] has no answer for it. */
    private fun prepareWebSearch(isInstalled: Boolean) {
        val action = EqMatcher(Intent.ACTION_WEB_SEARCH)
        every {
            constructedWith<Intent>(action).putExtra(SearchManager.QUERY, "Atlas com.example.maps")
        } answers { self as Intent }
        every {
            constructedWith<Intent>(action).resolveActivity(any())
        } returns if (isInstalled) mockk<ComponentName>() else null
    }
}
