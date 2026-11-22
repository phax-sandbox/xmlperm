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
package com.helger.xmlperm.schematron;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A Schematron rule that fired for a document: a failed assertion or a successful report of the SVRL.
 *
 * @param id
 *        The ID of the assertion or report, <code>null</code> if it has none.
 * @param report
 *        <code>true</code> for a successful report, <code>false</code> for a failed assertion.
 * @param flag
 *        The flag (e.g. <code>error</code>, <code>warning</code>), <code>null</code> if none.
 * @param location
 *        The XPath of the node the rule fired for.
 * @param test
 *        The test expression.
 * @param text
 *        The message text.
 * @author Philip Helger
 */
public record SchematronFiredRule (@Nullable String id,
                                   boolean report,
                                   @Nullable String flag,
                                   @NonNull String location,
                                   @NonNull String test,
                                   @NonNull String text)
{
  /**
   * @return The key by which fired rules are compared: the ID, or for a rule without ID its test in
   *         parentheses. Never <code>null</code>.
   */
  @NonNull
  public String getKey ()
  {
    return id != null ? id : "(test " + test + ")";
  }
}
