#!/bin/bash
#
# Step 1 - A clean sample: the sample must be valid against the XML Schema and no rule of the Schematron may fire
# for it. A rule that fires would be reported as a warning.
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

xmlperm check --xsd "$HERE/order.xsd" --sch "$HERE/order.sch" "$HERE/order.xml"
