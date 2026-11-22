#!/bin/bash
#
# Runs the EN 16931 / UBL 2.1 use case: creates all documents of the annotated invoice, validates them
# with the UBL 2.1 XML Schema and the EN 16931 Schematron and compares the results with the declared
# expectations. See README.md in this folder.
#
# Usage: run.sh [check|generate] [extra CLI options...]
#   check     (default) validate in memory, write nothing
#   generate  write the documents and the report to target/usecase-en16931-ubl
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

CMD="${1:-check}"
[ $# -gt 0 ] && shift
OUT=()
if [ "$CMD" = "generate" ]; then
  OUT=(-o "target")
fi

xmlperm "$CMD" ${OUT[@]+"${OUT[@]}"} "${XSD_ARGS[@]}" "${SCH_ARGS[@]}" "$@" "$HERE/ubl-tc434-example4-annotated.xml"
