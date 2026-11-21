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
 * Where the seed for the random values of a document comes from.
 *
 * @author Philip Helger
 */
public enum ESeedSource implements IHasID <String>
{
  /** Set explicitly by the caller ({@link XmlPermSettings#setSeed(long)}, CLI <code>--seed</code>) */
  PARAMETER ("parameter"),
  /** The <code>seed</code> of the document declaration */
  DOCUMENT ("document"),
  /** Neither: {@link XmlPermSettings#DEFAULT_SEED} */
  DEFAULT ("default");

  private final String m_sID;

  ESeedSource (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  /**
   * @return The ID as used in the report. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }
}
