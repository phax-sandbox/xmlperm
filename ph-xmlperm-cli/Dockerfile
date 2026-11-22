#
# Copyright (C) 2026 Philip Helger (www.helger.com)
# philip[at]helger[dot]com
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#         http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

# Dockerfile for the XMLPerm command line client
# Build the module first ("mvn install"), so that target/ contains exactly one shaded JAR - or use docker/build.sh.

FROM eclipse-temurin:25-jre

LABEL maintainer="Philip Helger <philip@helger.com>"
LABEL org.opencontainers.image.title="XMLPerm"
LABEL org.opencontainers.image.description="Command line client of XMLPerm to create mutated variants of XML documents and validate them with XML Schema and Schematron"
LABEL org.opencontainers.image.url="https://github.com/phax/xmlperm"
LABEL org.opencontainers.image.licenses="Apache-2.0"

COPY target/ph-xmlperm-cli-*-shaded.jar /opt/xmlperm/ph-xmlperm-cli.jar

# Mount the files to work on here, e.g. "-v $PWD:/data"
WORKDIR /data

# Disable the HotSpot Base64 intrinsic as mitigation for CVE-2026-114938 ("Java2Shell")
ENTRYPOINT ["java", "-XX:-UseBASE64Intrinsics", "-jar", "/opt/xmlperm/ph-xmlperm-cli.jar"]
