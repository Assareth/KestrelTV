package com.nuvio.tv.updater

import android.content.Context
import android.content.Intent
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class UpdateInstallResultReceiverIsolationTest {
    @Test
    fun `unauthorized receiver ignores install results before touching the installer`() {
        val context = mockk<Context>(relaxed = true)
        val intent = mockk<Intent>(relaxed = true)

        UpdateInstallResultReceiver().onReceive(context, intent)

        verify(exactly = 0) { intent.getIntExtra(any(), any()) }
        verify(exactly = 0) { intent.getBooleanExtra(any(), any()) }
        verify(exactly = 0) { intent.getStringExtra(any()) }
        verify(exactly = 0) { context.packageManager }
        verify(exactly = 0) { context.startActivity(any()) }
    }
}
