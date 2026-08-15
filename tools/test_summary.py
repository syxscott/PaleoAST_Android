#!/usr/bin/env python3
"""Aggregate JUnit test results from app/build/test-results/"""
import re
import sys
from pathlib import Path
import xml.etree.ElementTree as ET

results_dir = Path('app/build/test-results/testDebugUnitTest')
if not results_dir.exists():
    print(f"Directory not found: {results_dir}")
    sys.exit(1)

total_tests = 0
total_failures = 0
total_errors = 0
total_skipped = 0
failed_tests = []

for xml_file in sorted(results_dir.glob('*.xml')):
    try:
        tree = ET.parse(xml_file)
        root = tree.getroot()
        # testsuite is the root
        tests = int(root.get('tests', 0))
        failures = int(root.get('failures', 0))
        errors = int(root.get('errors', 0))
        skipped = int(root.get('skipped', 0))
        total_tests += tests
        total_failures += failures
        total_errors += errors
        total_skipped += skipped
        if failures > 0 or errors > 0:
            # find failure/error elements
            for tc in root.iter('testcase'):
                for fail_or_err in tc.findall('failure') + tc.findall('error'):
                    failed_tests.append(f"{xml_file.stem}::{tc.get('name')}: {fail_or_err.get('message', '')[:200]}")
    except Exception as e:
        print(f"Error reading {xml_file}: {e}")

print(f"TOTAL: {total_tests} tests, {total_failures} failures, {total_errors} errors, {total_skipped} skipped")
print()
if failed_tests:
    print(f"FAILED TESTS ({len(failed_tests)}):")
    for t in failed_tests:
        print(f"  {t}")
