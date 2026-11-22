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

/**
 * The coverage of one Schematron assertion or report.
 *
 * @param id
 *        The ID of the assertion. May be <code>null</code>.
 * @param context
 *        The context of its rule.
 * @param test
 *        The test.
 * @param report
 *        <code>true</code> for a report, <code>false</code> for an assertion.
 * @param status
 *        How it is covered.
 * @param documents
 *        The number of generated documents that confirm a claim about it.
 * @param detail
 *        Why it is not covered, e.g. which part of the test is not supported. May be
 *        <code>null</code>.
 * @author Philip Helger
 */
public record SchematronAssertCoverage (@Nullable String id,
                                        @NonNull String context,
                                        @NonNull String test,
                                        boolean report,
                                        @NonNull ESchematronCoverageStatus status,
                                        int documents,
                                        @Nullable String detail)
{}
