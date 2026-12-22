package com.pricelens.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class DomainStubTest {
    @Test
    fun exposesModuleName() {
        assertThat(DomainStub.NAME).isEqualTo("domain")
    }
}
