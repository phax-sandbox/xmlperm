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

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;

/**
 * The outcome of an XML Schema validation.
 *
 * @author Philip Helger
 */
public enum EXsdVerdict implements IHasID <String>
{
  /** The document is valid */
  VALID ("valid"),
  /** The document is invalid */
  INVALID ("invalid"),
  /**
   * The validator could not decide, because the schema or the document uses a construct that is
   * not implemented
   */
  NO_VERDICT ("no-verdict");

  private final String m_sID;

  EXsdVerdict (@NonNull @Nonempty final String sID)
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
}
