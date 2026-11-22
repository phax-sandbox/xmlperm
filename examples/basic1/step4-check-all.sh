#!/bin/bash
#
# Step 4 - Run the tests after every change: checks the generated and the hand written tests against a Schematron,
# by default order.sch. Pass order-changed.sch (ORD-08 changed by mistake from "> 0" to ">= 0") to see a failing
# test; the exit code is then 1.
#
# Usage: step4-check-all.sh [SCHEMATRON]
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

SCH="${1:-$HERE/order.sch}"
xmlperm check --xsd "$HERE/order.xsd" --sch "$SCH" "$HERE/order-covered.xml" "$HERE/order-hand.xml"
