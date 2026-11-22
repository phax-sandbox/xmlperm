#!/bin/bash
#
# Shared settings of run.sh and annotate.sh - sourced, not executed.
# All schemas and Schematrons are in this folder. Only the CLI JAR is needed: build it with
# "mvn install" in the project root, or point CLI_JAR to another one.

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"

CLI_JAR="${CLI_JAR:-$ROOT/ph-xmlperm-cli/target/ph-xmlperm-cli-1.0.0-SNAPSHOT-shaded.jar}"
if [ ! -f "$CLI_JAR" ]; then
  echo "The CLI JAR '$CLI_JAR' does not exist - run 'mvn install' in '$ROOT' or set CLI_JAR" >&2
  exit 3
fi

# The UBL 2.1 schemas import CCTS, XML DSig and XAdES without schemaLocation - they are passed as
# additional entry documents, so the imports are resolved by namespace.
XSD_ARGS=(
  --xsd "$HERE/xsd/ubl21/maindoc/UBL-Invoice-2.1.xsd"
  --xsd "$HERE/xsd/imported/CCTS_CCT_SchemaModule.xsd"
  --xsd "$HERE/xsd/imported/xmldsig-core-schema.xsd"
  --xsd "$HERE/xsd/imported/XAdES01903v132-201601.xsd"
  --xsd "$HERE/xsd/imported/XAdES01903v141-201601.xsd"
)

# The ISO converter is used, because this EN 16931 release targets the ISO skeleton. SchXslt2 gives the same
# results since ph-schematron 11.1.0 (see F1 in README.md).
SCH_ARGS=(
  --sch "$HERE/schematron/EN16931-UBL-validation-preprocessed.sch"
  --sch-converter iso
)

xmlperm ()
{
  java -jar "$CLI_JAR" "$@"
}
