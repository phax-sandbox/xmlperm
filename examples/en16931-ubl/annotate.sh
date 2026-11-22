#!/bin/bash
#
# Annotates the unchanged source invoices automatically: runs the schema coverage generator on every
# example/*.xml with the UBL 2.1 XML Schema and writes covered/<name>-covered.xml - the input with the
# declarations that cover the checks of the schema. Each result is then checked: all documents are
# created in memory and validated against the schema, and the derived expectations must be met.
#
# The Schematron is not used: the coverage declarations are derived from the XML Schema only, and most
# of their documents are schema-invalid, which the EN 16931 Schematron does not expect (see README.md).
#
# Usage: annotate.sh [extra CLI options of "check"...]
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

mkdir -p "$HERE/covered"
RC=0
for SRC in "$HERE"/xml/*.xml; do
  NAME="$(basename "$SRC" .xml)"
  DST="$HERE/covered/$NAME-covered.xml"
  xmlperm coverage "${XSD_ARGS[@]}" -o "$DST" "$SRC" || { RC=$?; continue; }
  xmlperm check "${XSD_ARGS[@]}" "$@" "$DST" | grep -v "^  Declaration " || RC=${PIPESTATUS[0]}
done
exit $RC
