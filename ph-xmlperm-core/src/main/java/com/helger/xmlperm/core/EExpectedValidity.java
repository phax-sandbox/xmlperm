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
package com.helger.xmlperm.core;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;

/**
 * The expected outcome of a validation of a generated document, as declared with the flags
 * <code>schema-valid</code> and <code>schema-invalid</code>.
 *
 * @author Philip Helger
 */
public enum EExpectedValidity implements IHasID <String>
{
  /** The document is expected to be valid */
  VALID ("valid"),
  /** The document is expected to be invalid */
  INVALID ("invalid"),
  /** Nothing is expected; any validation result is accepted */
  UNSPECIFIED ("unspecified");

  private final String m_sID;

  EExpectedValidity (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  /**
   * @return The ID as used in the manifest. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * Check if an actual validation result meets this expectation.
   *
   * @param bValid
   *        <code>true</code> if the document is valid.
   * @return <code>true</code> if the result is the expected one, always <code>true</code> for
   *         {@link #UNSPECIFIED}.
   */
  public boolean isMetBy (final boolean bValid)
  {
    return switch (this)
    {
      case VALID -> bValid;
      case INVALID -> !bValid;
      case UNSPECIFIED -> true;
    };
  }
}
