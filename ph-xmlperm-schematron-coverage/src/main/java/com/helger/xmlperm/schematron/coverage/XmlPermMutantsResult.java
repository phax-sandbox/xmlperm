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

import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * The result of {@link XmlPermSchematronMutantGenerator#generate(byte[], String)}.
 *
 * @param mutants
 *        The selected mutants: those that make Schematron rules fail first, then those that only
 *        change values. Never <code>null</code>; empty if the input could not be processed.
 * @param failingCount
 *        The number of distinct failing mutants before the selection.
 * @param otherCount
 *        The number of schema-valid mutants without Schematron expectation before the selection.
 * @param errors
 *        Errors and warnings of the coverage and the analysis.
 * @author Philip Helger
 */
public record XmlPermMutantsResult (@NonNull ICommonsList <XmlPermMutant> mutants,
                                    int failingCount,
                                    int otherCount,
                                    @NonNull ErrorList errors)
{
  public XmlPermMutantsResult
  {
    ValueEnforcer.notNull (mutants, "Mutants");
    ValueEnforcer.notNull (errors, "Errors");
  }
}
