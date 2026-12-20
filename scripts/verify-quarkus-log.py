#!/usr/bin/env python3
"""Reject Maven, JVM and Quarkus startup problems, coverage failures and native DNS fallback."""

import argparse
import sys
from pathlib import Path


UNRECOGNIZED_CONFIGURATION = "Unrecognized configuration key"
SETTINGS_READER_PROBLEM = "Settings problem encountered"
DEPRECATED_CONFIGURATION = "config property is deprecated"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--reject-settings-problems",
        action="store_true",
        help="also reject Quarkus bootstrap Maven settings reader warnings",
    )
    parser.add_argument("logs", type=Path, nargs="+")
    args = parser.parse_args()

    failures = []
    for log in args.logs:
        if not log.is_file():
            failures.append(f"missing build log: {log}")
            continue
        lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
        if not any(line.strip() for line in lines):
            failures.append(f"empty build log: {log}")
            continue
        for line_number, line in enumerate(lines, 1):
            if "is deprecated" in line and ("The option -gs" in line or "--global-settings" in line):
                failures.append(f"{log}:{line_number}: deprecated Maven settings option")
            if "Unknown module:" in line and "specified to --add-opens" in line:
                failures.append(f"{log}:{line_number}: unknown module in JVM --add-opens")
            if "redisStreamMQClient" in line and "Consume MQ" in line and "JedisConnectionException" in line:
                failures.append(f"{log}:{line_number}: Redis Stream consumer failed")
            if "SQS ack operation failed" in line:
                failures.append(f"{log}:{line_number}: SQS acknowledgment failed")
            if "ARJUNA012129:" in line or "java.lang.StackOverflowError" in line:
                failures.append(f"{log}:{line_number}: transaction callback or stack failure")
            if "Error while instrumenting net/sf/jsqlparser/" in line or (
                "MethodTooLargeException" in line and "net/sf/jsqlparser/" in line
            ):
                failures.append(f"{log}:{line_number}: JaCoCo instrumentation failed for JSqlParser")
            if "Unable to load io.netty.resolver.dns.macos.MacOSDnsServerAddressStreamProvider" in line:
                failures.append(f"{log}:{line_number}: Netty macOS DNS provider failed to load")
            if UNRECOGNIZED_CONFIGURATION in line:
                failures.append(f"{log}:{line_number}: unrecognized Quarkus configuration")
            if DEPRECATED_CONFIGURATION in line:
                failures.append(f"{log}:{line_number}: deprecated Quarkus configuration")
            if args.reject_settings_problems and SETTINGS_READER_PROBLEM in line:
                failures.append(f"{log}:{line_number}: Maven settings reader problem")

    if failures:
        print("\n".join(failures), file=sys.stderr)
        return 1
    print(
        f"Quarkus log verified: files={len(args.logs)} "
        "unrecognized_configuration=0 deprecated_configuration=0 "
        "settings_reader_problems=0"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
