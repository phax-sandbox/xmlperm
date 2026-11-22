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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * The result of the Schematron coverage.
 *
 * @param document
 *        The input with the declarations of the XML Schema coverage and the Schematron claims.
 *        <code>null</code> if the input or the Schematron could not be processed.
 * @param asserts
 *        The coverage of every assertion and report, in the order of the Schematrons.
 * @param errors
 *        Errors and warnings.
 * @author Philip Helger
 */
public record XmlPermSchematronCoverageResult (@Nullable Document document,
                                               @NonNull ICommonsList <SchematronAssertCoverage> asserts,
                                               @NonNull ErrorList errors)
{
  /**
   * @param eStatus
   *        The status. May not be <code>null</code>.
   * @return The number of assertions with that status.
   */
  public int getCount (@NonNull final ESchematronCoverageStatus eStatus)
  {
    return asserts.getCount (x -> x.status () == eStatus);
  }
}
