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
package com.helger.xmlperm.api;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;

/**
 * Describes a single mutator specific parameter of a mutation declaration. It is used to check
 * declarations for unknown, missing or duplicate keys and to document the mutators.
 *
 * @param name
 *        The lower case key of the parameter. May neither be <code>null</code> nor empty.
 * @param description
 *        A short English description. May neither be <code>null</code> nor empty.
 * @param required
 *        <code>true</code> if the parameter must be present.
 * @param repeatable
 *        <code>true</code> if the key may occur more than once.
 * @author Philip Helger
 */
public record MutatorParam (@NonNull @Nonempty String name,
                            @NonNull @Nonempty String description,
                            boolean required,
                            boolean repeatable)
{
  /**
   * Create an optional parameter that may occur only once.
   *
   * @param sName
   *        Parameter name. May neither be <code>null</code> nor empty.
   * @param sDescription
   *        Parameter description. May neither be <code>null</code> nor empty.
   * @return The new parameter description and never <code>null</code>.
   */
  @NonNull
  public static MutatorParam optional (@NonNull @Nonempty final String sName,
                                       @NonNull @Nonempty final String sDescription)
  {
    return new MutatorParam (sName, sDescription, false, false);
  }

  /**
   * Create an optional parameter that may occur more than once.
   *
   * @param sName
   *        Parameter name. May neither be <code>null</code> nor empty.
   * @param sDescription
   *        Parameter description. May neither be <code>null</code> nor empty.
   * @return The new parameter description and never <code>null</code>.
   */
  @NonNull
  public static MutatorParam optionalRepeatable (@NonNull @Nonempty final String sName,
                                                 @NonNull @Nonempty final String sDescription)
  {
    return new MutatorParam (sName, sDescription, false, true);
  }

  /**
   * Create a required parameter that may occur more than once.
   *
   * @param sName
   *        Parameter name. May neither be <code>null</code> nor empty.
   * @param sDescription
   *        Parameter description. May neither be <code>null</code> nor empty.
   * @return The new parameter description and never <code>null</code>.
   */
  @NonNull
  public static MutatorParam requiredRepeatable (@NonNull @Nonempty final String sName,
                                                 @NonNull @Nonempty final String sDescription)
  {
    return new MutatorParam (sName, sDescription, true, true);
  }
}
