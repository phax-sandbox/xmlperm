#!/bin/bash
#
# Step 3 - Hand declarations for the rest: order-hand.xml tests ORD-06, which the coverage cannot analyse.
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

xmlperm check --xsd "$HERE/order.xsd" --sch "$HERE/order.sch" "$HERE/order-hand.xml"
