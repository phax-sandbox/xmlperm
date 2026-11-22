#!/bin/bash
#
# Step 4 - Look at the documents: creates all documents of the generated and the hand written tests in target/ of
# this folder, validates them and writes the JSON report target/xmlperm-report.json (the mutation, the
# expectations and every fired rule per document).
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

xmlperm generate -o "$HERE/target" --xsd "$HERE/order.xsd" --sch "$HERE/order.sch" "$HERE/order-covered.xml" "$HERE/order-hand.xml"
