#!/usr/bin/env python3
"""Verify both APKs with Android apksigner and require one identical signer digest."""
import re
import subprocess
import sys

# Older Build Tools print "Signer #1"; newer ones may include a scheme
# or an SDK range. Repeated lines for the same signer are expected.
DIGEST = re.compile(
    r"^(?:Signer (?:#\d+|\([^)]*\))|V\d+(?:\.\d+)? Signer(?: #[0-9]+|\s+\([^)]*\))?:?)"
    r"\s+certificate SHA-256 digest:\s*([0-9a-fA-F]{64})\s*$",
    re.MULTILINE,
)


def certificate_digest(report):
    digests = {match.lower() for match in DIGEST.findall(report)}
    if len(digests) != 1:
        raise ValueError(f"Expected one unique APK signing certificate, got {len(digests)}")
    return digests.pop()


def verified_digest(apksigner, apk):
    print(f"Verifying {apk}", flush=True)
    result = subprocess.run(
        [apksigner, "verify", "--verbose", "--print-certs", apk],
        capture_output=True, text=True, check=False,
    )
    # apksigner's verification report contains public certificate data only.
    print(result.stdout, end="", flush=True)
    if result.stderr:
        print(result.stderr, file=sys.stderr, end="", flush=True)
    if result.returncode:
        raise ValueError(f"apksigner verification failed for {apk}: exit {result.returncode}")
    return certificate_digest(result.stdout)


def main():
    if len(sys.argv) != 4:
        raise SystemExit("Usage: verify_apk_certificate.py APKSIGNER BASELINE.apk CANDIDATE.apk")
    try:
        baseline = verified_digest(sys.argv[1], sys.argv[2])
        candidate = verified_digest(sys.argv[1], sys.argv[3])
        if baseline != candidate:
            raise ValueError("Signing certificate differs from G•Widgets 2.0.0; distribution blocked")
    except (OSError, ValueError) as error:
        print(f"::error::{error}", file=sys.stderr)
        raise SystemExit(1)
    print(f"Matching certificate SHA-256: {candidate}")


if __name__ == "__main__":
    main()
