package com.nagopy.android.aplin.ui.ads

import android.app.Activity
import android.content.Context
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.UserMessagingPlatform
import com.nagopy.android.aplin.R
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class AdsViewModelTest {
    private val context = mockk<Context> { every { getString(R.string.ad_app_id) } returns "app id" }
    private val activity =
        mockk<Activity> {
            every { applicationContext } returns context
            every { isFinishing } returns false
            every { isDestroyed } returns false
        }
    private val consent = mockk<ConsentInformation>()
    private val started = CountDownLatch(1)
    private val mayFinish = CountDownLatch(1)

    @Volatile
    private var startThread: Thread? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkStatic(UserMessagingPlatform::class)
        every { UserMessagingPlatform.getConsentInformation(any()) } returns consent
        every { consent.privacyOptionsRequirementStatus } returns PrivacyOptionsRequirementStatus.NOT_REQUIRED
        // Like without a network: the answer of the last time counts.
        every { consent.requestConsentInfoUpdate(any(), any(), any(), any()) } answers {
            arg<ConsentInformation.OnConsentInfoUpdateFailureListener>(3).onConsentInfoUpdateFailure(mockk(relaxed = true))
        }
        mockkObject(MobileAds.Companion)
        every { MobileAds.initialize(any<Context>(), any<InitializationConfig>()) } answers {
            startThread = Thread.currentThread()
            started.countDown()
            mayFinish.await(10, TimeUnit.SECONDS)
        }
    }

    @After
    fun tearDown() {
        mayFinish.countDown()
        unmockkAll()
        Dispatchers.resetMain()
    }

    @Test
    fun `ads wait for the SDK, which starts on another thread`() {
        every { consent.canRequestAds() } returns true
        val viewModel = AdsViewModel()

        viewModel.initialize(activity)

        assertTrue("The SDK did not start", started.await(10, TimeUnit.SECONDS))
        assertNotEquals(Thread.currentThread(), startThread)
        assertEquals(AdsStatus.NotInitialized, viewModel.adsState.value)

        // Turning the device asks again while the SDK still starts.
        viewModel.initialize(activity)
        assertEquals(AdsStatus.NotInitialized, viewModel.adsState.value)

        mayFinish.countDown()
        runBlocking { withTimeout(10_000) { viewModel.adsState.first { it == AdsStatus.Ready } } }
        verify(exactly = 1) { MobileAds.initialize(any<Context>(), any<InitializationConfig>()) }
    }

    @Test
    fun `the SDK does not start without consent`() {
        every { consent.canRequestAds() } returns false
        val viewModel = AdsViewModel()

        viewModel.initialize(activity)

        assertEquals(AdsStatus.Error, viewModel.adsState.value)
        verify(exactly = 0) { MobileAds.initialize(any<Context>(), any<InitializationConfig>()) }
    }
}
