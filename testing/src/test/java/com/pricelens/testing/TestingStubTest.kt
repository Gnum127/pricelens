package com.pricelens.testing

import com.google.common.truth.Truth.assertThat
import com.pricelens.domain.DomainStub
import org.junit.jupiter.api.Test

class TestingStubTest {
    @Test
    fun exposesModuleNameAndSeesDomain() {
        assertThat(TestingStub.NAME).isEqualTo("testing")
        assertThat(DomainStub.NAME).isEqualTo("domain")
    }
}
