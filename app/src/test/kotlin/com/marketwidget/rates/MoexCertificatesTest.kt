package com.marketwidget.rates

import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoexCertificatesTest {
    private fun certificate(id: Int): X509Certificate =
        RuntimeEnvironment.getApplication().resources.openRawResource(id).use {
            CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
        }

    private fun fingerprint(cert: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString("") { "%02X".format(Locale.ROOT, it.toInt() and 0xff) }

    @Test fun bundledCertificatesHaveExpectedFingerprintsAndChain() {
        val root = certificate(R.raw.russian_trusted_root_ca)
        val sub = certificate(R.raw.russian_trusted_sub_ca)
        val sub2024 = certificate(R.raw.russian_trusted_sub_ca_2024)
        assertEquals("D26D2D0231B7C39F92CC738512BA54103519E4405D68B5BD703E9788CA8ECF31", fingerprint(root))
        assertEquals("BBBDE2103E790B999EC62BD03CF625A5A2E7C316E10AFE6A490EEDEAD8B3FD9B", fingerprint(sub))
        assertEquals("2155785036C900DBB5F1BB2A1569C80C55595BD6BF94867A29BBDDBC7D88A3F2", fingerprint(sub2024))
        for (cert in listOf(root, sub, sub2024)) {
            assertTrue(cert.basicConstraints >= 0)
            cert.verify(root.publicKey)
        }
    }
}
