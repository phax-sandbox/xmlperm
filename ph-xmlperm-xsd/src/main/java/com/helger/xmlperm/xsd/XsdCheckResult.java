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
package com.helger.xmlperm.xsd;

import org.jspecify.annotations.NonNull;

import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xsd.XsdError;
import com.helger.xmlperm.core.EExpectedValidity;

/**
 * The result of validating one document against an XML Schema, together with the expectation of
 * its mutation declaration(s).
 *
 * @param expected
 *        The declared expectation. Never <code>null</code>.
 * @param verdict
 *        The validation outcome. Never <code>null</code>.
 * @param errors
 *        The validation errors in document order. Empty for a valid document; for
 *        {@link EXsdVerdict#NO_VERDICT} the reason. Never <code>null</code>.
 * @author Philip Helger
 */
public record XsdCheckResult (@NonNull EExpectedValidity expected,
                              @NonNull EXsdVerdict verdict,
                              @NonNull ICommonsList <XsdError> errors)
{
  /**
   * @return <code>true</code> if the verdict meets the expectation. Without a verdict only an
   *         unspecified expectation is met.
   */
  public boolean isExpectationMet ()
  {
    if (verdict == EXsdVerdict.NO_VERDICT)
      return expected == EExpectedValidity.UNSPECIFIED;
    return expected.isMetBy (verdict == EXsdVerdict.VALID);
  }
}
