#!/bin/bash
#
# Shared settings of the step scripts - sourced, not executed.
# Only the CLI JAR is needed: build it with "mvn install" in the project root, or point CLI_JAR to another one.

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"

CLI_JAR="${CLI_JAR:-$ROOT/ph-xmlperm-cli/target/ph-xmlperm-cli-1.0.0-SNAPSHOT-shaded.jar}"
if [ ! -f "$CLI_JAR" ]; then
  echo "The CLI JAR '$CLI_JAR' does not exist - run 'mvn install' in '$ROOT' or set CLI_JAR" >&2
  exit 3
fi

xmlperm ()
{
  java -jar "$CLI_JAR" "$@"
}
