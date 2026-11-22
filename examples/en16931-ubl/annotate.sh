#!/bin/bash
#
# Annotates the unchanged source invoices automatically: runs the coverage generator on every
# xml/*.xml with the UBL 2.1 XML Schema and the EN 16931 Schematron and writes
# covered/<name>-covered.xml - the input with the declarations that cover the checks of the schema,
# with the IDs of the Schematron rules that the documents must fire (or must not fire). Each result is
# then run: all documents are created in target/<name>-covered in this folder, validated against the
# schema and - if they are schema-valid - against the Schematron, all expectations must be met, and the
# JSON report xmlperm-report.json is written there.
#
# Usage: annotate.sh [extra options of "generate"...]
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

mkdir -p "$HERE/covered"
RC=0
for SRC in "$HERE"/xml/*.xml; do
  NAME="$(basename "$SRC" .xml)"
  DST="$HERE/covered/$NAME-covered.xml"
  xmlperm coverage "${XSD_ARGS[@]}" "${SCH_ARGS[@]}" -o "$DST" "$SRC" || { RC=$?; continue; }
  xmlperm generate -o "$HERE/target/$NAME-covered" --report-format json "${XSD_ARGS[@]}" "${SCH_ARGS[@]}" "$@" "$DST" ||
    RC=$?
done
exit $RC
