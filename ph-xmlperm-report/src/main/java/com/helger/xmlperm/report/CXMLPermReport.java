/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.report;

import com.helger.annotation.concurrent.Immutable;

/**
 * Constants of the XMLPerm report.
 *
 * @author Philip Helger
 */
@Immutable
public final class CXMLPermReport
{
  /** The namespace URI of the XML form, version 1 */
  public static final String NAMESPACE_URI = "urn:fdc:helger.com:2026:xmlperm:report:1";

  /** The class path of the XML Schema of the XML form */
  public static final String XSD_PATH = "schemas/xmlperm-report-1.xsd";

  /** The default file name of the JSON form */
  public static final String DEFAULT_FILENAME_JSON = "xmlperm-report.json";

  /** The default file name of the XML form */
  public static final String DEFAULT_FILENAME_XML = "xmlperm-report.xml";

  private CXMLPermReport ()
  {}
}
