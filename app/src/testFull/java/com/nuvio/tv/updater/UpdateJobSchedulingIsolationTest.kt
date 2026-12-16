package com.nuvio.tv.updater

import android.app.job.JobScheduler
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class UpdateJobSchedulingIsolationTest {
    private val scheduler = mockk<JobScheduler>(relaxed = true)
    private val context =
        mockk<Context>(relaxed = true) {
            every { getSystemService(Context.JOB_SCHEDULER_SERVICE) } returns scheduler
        }

    @Test
    fun `unauthorized builds never schedule updater jobs and cancel residual work`() {
        UpdateJobService.schedulePeriodicCheck(context)
        UpdateJobService.scheduleCheckNow(context)
        UpdateJobService.scheduleIdleInstall(context)

        verify(exactly = 0) { scheduler.schedule(any()) }
        verify(atLeast = 1) { scheduler.cancel(10_020) }
        verify(atLeast = 1) { scheduler.cancel(10_021) }
        verify(atLeast = 1) { scheduler.cancel(10_022) }
    }
}
