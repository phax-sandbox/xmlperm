#!/bin/bash
#
# Runs the EN 16931 / UBL 2.1 use case: creates all documents of the hand annotated invoice, validates
# them with the UBL 2.1 XML Schema and the EN 16931 Schematron and compares the results with the
# declared expectations. The documents and the JSON report xmlperm-report.json are written to
# target/ubl-tc434-example4-annotated in this folder. See README.md in this folder.
#
# Usage: run.sh [extra options of "generate"...]
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

xmlperm generate -o "$HERE/target/ubl-tc434-example4-annotated" --report-format json "${XSD_ARGS[@]}" "${SCH_ARGS[@]}" "$@" \
  "$HERE/ubl-tc434-example4-annotated.xml"
