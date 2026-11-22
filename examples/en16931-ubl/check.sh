#!/bin/bash
#
# Checks covered example instances: creates all documents of each file in memory, validates them with the UBL 2.1
# XML Schema and - if they are schema-valid - with the EN 16931 Schematron, and compares the results with the
# declared expectations. No documents are written; the JSON report xmlperm-report.json of the run (all files in one)
# is written to the current folder. Without arguments all covered/*.xml are checked (see annotate.sh).
#
# Usage: check.sh [FILE...]
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

if [ $# -eq 0 ]; then
  set -- "$HERE"/covered/*.xml
fi
xmlperm check --report-dir "$PWD" "${XSD_ARGS[@]}" "${SCH_ARGS[@]}" "$@"
