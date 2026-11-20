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
package com.helger.xmlperm.core.mutator;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>case</code>: changes the character content to upper case and/or lower case. One
 * variant per mode, using locale independent case mapping.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class CaseMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "case";

  private static final String PARAM_MODE = "mode";
  private static final String MODE_UPPER = "upper";
  private static final String MODE_LOWER = "lower";

  /**
   * Constructor
   */
  public CaseMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Changes the character content to upper case and/or lower case",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated modes: upper, lower. Default is both")));
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aModes = getKeywords (aCtx,
                                                      PARAM_MODE,
                                                      new CommonsArrayList <> (MODE_UPPER, MODE_LOWER),
                                                      new CommonsArrayList <> (MODE_UPPER, MODE_LOWER));
    if (aModes == null)
      return null;
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final String sMode : aModes)
      ret.add (MODE_UPPER.equals (sMode) ? new NewValue ("upper case", sCurrentValue.toUpperCase (Locale.ROOT))
                                         : new NewValue ("lower case", sCurrentValue.toLowerCase (Locale.ROOT)));
    return ret;
  }
}
