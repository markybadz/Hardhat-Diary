"""Turns JUnit XML results into GitHub annotations, so failures are readable on the pull request itself."""
import glob
import sys
import xml.etree.ElementTree as ET


def clean(text, limit=1500):
    return text[:limit].replace("%", "%25").replace("\r", "").replace("\n", "%0A")


total = failed = 0
for path in glob.glob(sys.argv[1], recursive=True):
    for case in ET.parse(path).getroot().iter("testcase"):
        total += 1
        for bad in list(case.findall("failure")) + list(case.findall("error")):
            failed += 1
            name = f"{case.get('classname', '').split('.')[-1]}.{case.get('name')}"
            print(f"::error title={name}::{clean(bad.text or bad.get('message') or 'failed')}")
print(f"::notice title=Test results::{total} tests run, {failed} failed")
