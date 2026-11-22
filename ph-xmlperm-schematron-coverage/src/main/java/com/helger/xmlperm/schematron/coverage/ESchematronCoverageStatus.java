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
package com.helger.xmlperm.schematron.coverage;

/**
 * How a Schematron assertion is covered by the generated declarations.
 *
 * @author Philip Helger
 */
public enum ESchematronCoverageStatus
{
  /** At least one generated document fires (or, for valid codes, does not fire) the assertion as claimed */
  COVERED,
  /** The assertion has no ID, so no declaration can refer to it */
  NO_ID,
  /** The assertion already fires for the input, so a claim would prove nothing */
  FIRES_ON_BASE,
  /** The context of its rule matches no node of the input (or an earlier rule of its pattern does) */
  NOT_REACHABLE,
  /** The test has a form the generator does not derive mutations for */
  UNSUPPORTED,
  /** All documents of the derived mutations are invalid against the XML Schema */
  SCHEMA_INVALID,
  /** The derived mutations did not fire the assertion as expected - a gap of the analysis or of the rule */
  NOT_CONFIRMED
}
