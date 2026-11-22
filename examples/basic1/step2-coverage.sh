#!/bin/bash
#
# Step 2 - Let XMLPerm write the tests: writes order-covered.xml (the sample with the declarations of the schema
# coverage and the Schematron claims), lists the coverage of every rule (-v), and checks the result.
set -euo pipefail
. "$(cd "$(dirname "$0")" && pwd)/common.sh"

xmlperm coverage --xsd "$HERE/order.xsd" --sch "$HERE/order.sch" -v -o "$HERE/order-covered.xml" "$HERE/order.xml"
xmlperm check --xsd "$HERE/order.xsd" --sch "$HERE/order.sch" "$HERE/order-covered.xml"
