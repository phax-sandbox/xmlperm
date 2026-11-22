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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>values</code> (aliases <code>code</code> and <code>text</code>): replaces the
 * character content with each of the given values, one variant per value.
 * <p>
 * Example: <code>&lt;?xmute mutator="values" values="EUR, USD, XXX"?&gt;</code> creates three
 * documents.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ValuesMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "values";
  /** The default separator of the values */
  public static final String DEFAULT_SEPARATOR = ",";

  /** The key <code>values</code> */
  public static final String PARAM_VALUES = "values";
  /** The key <code>separator</code> */
  public static final String PARAM_SEPARATOR = "separator";
  private static final String PARAM_TRIM = "trim";

  /**
   * Constructor
   */
  public ValuesMutator ()
  {
    super (NAME,
           new CommonsArrayList <> ("code", "text"),
           "Replaces the character content with each of the given values",
           new CommonsArrayList <> (MutatorParam.requiredRepeatable (PARAM_VALUES,
                                                                     "The values, separated by the separator"),
                                    MutatorParam.optional (PARAM_SEPARATOR,
                                                           "The separator of the values. Default is '" +
                                                                            DEFAULT_SEPARATOR +
                                                                            "'"),
                                    MutatorParam.optional (PARAM_TRIM,
                                                           "'true' (default) to trim each value, 'false' to keep surrounding whitespace")));
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final String sSeparator = aCtx.getParameters ().getFirst (PARAM_SEPARATOR);
    if (aCtx.getParameters ().has (PARAM_SEPARATOR) && (sSeparator == null || sSeparator.isEmpty ()))
    {
      aCtx.error ("The key '" + PARAM_SEPARATOR + "' may not be empty");
      return null;
    }
    final Boolean aTrim = getBoolean (aCtx, PARAM_TRIM, true);
    if (aTrim == null)
      return null;

    final ICommonsList <String> aValues = aCtx.getParameters ()
                                              .getAllSplit (PARAM_VALUES,
                                                            sSeparator != null ? sSeparator : DEFAULT_SEPARATOR,
                                                            aTrim.booleanValue ());
    if (aValues.isEmpty ())
    {
      aCtx.error ("The key '" + PARAM_VALUES + "' contains no value");
      return null;
    }
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final String sValue : aValues)
      ret.add (new NewValue ("value '" + getDisplayValue (sValue) + "'", sValue));
    return ret;
  }
}
