import unittest

from verify_apk_certificate import certificate_digest

A = "a" * 64
B = "b" * 64


class CertificateParserTest(unittest.TestCase):
    def test_legacy(self):
        self.assertEqual(certificate_digest(f"Signer #1 certificate SHA-256 digest: {A.upper()}\n"), A)

    def test_scheme_labels(self):
        report = f"V2 Signer: certificate SHA-256 digest: {A}\nV3.0 Signer: certificate SHA-256 digest: {A}\n"
        self.assertEqual(certificate_digest(report), A)

    def test_sdk_range(self):
        self.assertEqual(certificate_digest(f"Signer (minSdkVersion=24, maxSdkVersion=32) certificate SHA-256 digest: {A}\n"), A)

    def test_missing_or_malformed(self):
        for report in ("", "DOES NOT VERIFY", "Signer #1 certificate SHA-256 digest: invalid"):
            with self.assertRaises(ValueError):
                certificate_digest(report)

    def test_distinct_certificates_rejected(self):
        report = f"Signer #1 certificate SHA-256 digest: {A}\nSigner #2 certificate SHA-256 digest: {B}\n"
        with self.assertRaises(ValueError):
            certificate_digest(report)

    def test_source_stamp_not_app_signer(self):
        with self.assertRaises(ValueError):
            certificate_digest(f"Source Stamp Signer certificate SHA-256 digest: {A}\n")


if __name__ == "__main__":
    unittest.main()
