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
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;

/**
 * The XPath version of the <code>xpath</code> key, selected with the key
 * {@link CXmlPerm#KEY_XPATH_VERSION} of the document declaration.
 *
 * @author Philip Helger
 */
public enum EXPathVersion implements IHasID <String>
{
  /** XPath 1.0, evaluated with the JDK (default) */
  XPATH_10 ("1.0"),
  /** XPath 3.1, evaluated with a registered {@link com.helger.xmlperm.api.IXPathEvaluator} */
  XPATH_31 ("3.1");

  /** The default version */
  public static final EXPathVersion DEFAULT = XPATH_10;

  private final String m_sID;

  EXPathVersion (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  /**
   * @return The version as written, e.g. <code>3.1</code>. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * @param sID
   *        The version as written. May be <code>null</code>.
   * @return The version or <code>null</code> if unknown.
   */
  @Nullable
  public static EXPathVersion getFromIDOrNull (@Nullable final String sID)
  {
    return EnumHelper.getFromIDOrNull (EXPathVersion.class, sID);
  }
}
