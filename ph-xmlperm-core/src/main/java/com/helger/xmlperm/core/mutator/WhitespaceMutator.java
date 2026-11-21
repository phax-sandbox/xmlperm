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
 * Mutator <code>whitespace</code>: adds whitespace before or after the character content, or
 * replaces the content with whitespace. One variant per position. The whitespace string has the
 * given length and cycles through the selected whitespace characters in order (e.g. space, tab,
 * newline, space, tab for length 5), so the result is reproducible.
 * <p>
 * Positions: <code>prefix</code>, <code>suffix</code>, <code>replace</code>, and <code>mix</code>
 * as shortcut for all three (the default).
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class WhitespaceMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "whitespace";
  /** The default length of the whitespace */
  public static final int DEFAULT_LENGTH = 5;

  private static final String PARAM_POSITION = "position";
  private static final String PARAM_LIST = "list";
  private static final String PARAM_LENGTH = "length";

  private static final String POS_PREFIX = "prefix";
  private static final String POS_SUFFIX = "suffix";
  private static final String POS_REPLACE = "replace";
  private static final String POS_MIX = "mix";

  /**
   * Constructor
   */
  public WhitespaceMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Adds whitespace as prefix or suffix of the character content, or replaces the content with whitespace",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_POSITION,
                                                                     "Comma separated positions: prefix, suffix, replace or mix (all three, the default)"),
                                    MutatorParam.optionalRepeatable (PARAM_LIST,
                                                                     "Comma separated whitespace characters to use: space, tab, newline. Default is all three"),
                                    MutatorParam.optional (PARAM_LENGTH,
                                                           "The number of whitespace characters. Default is " +
                                                                         DEFAULT_LENGTH)));
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aPositions = getKeywords (aCtx,
                                                          PARAM_POSITION,
                                                          new CommonsArrayList <> (POS_PREFIX,
                                                                                   POS_SUFFIX,
                                                                                   POS_REPLACE,
                                                                                   POS_MIX),
                                                          new CommonsArrayList <> (POS_MIX));
    final ICommonsList <String> aList = getKeywords (aCtx,
                                                     PARAM_LIST,
                                                     new CommonsArrayList <> ("space", "tab", "newline"),
                                                     new CommonsArrayList <> ("space", "tab", "newline"));
    final Integer aLength = getInteger (aCtx, PARAM_LENGTH, DEFAULT_LENGTH, 1);
    if (aPositions == null || aList == null || aLength == null)
      return null;

    // Build the whitespace string by cycling through the selected characters
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < aLength.intValue (); ++i)
      aSB.append (switch (aList.get (i % aList.size ()))
      {
        case "tab" -> '\t';
        case "newline" -> '\n';
        default -> ' ';
      });
    final String sWS = aSB.toString ();

    // "mix" expands to all positions; keep the first occurrence of each
    final ICommonsList <String> aRealPositions = new CommonsArrayList <> ();
    for (final String sPos : aPositions)
      if (POS_MIX.equals (sPos))
      {
        for (final String sMixPos : new String [] { POS_PREFIX, POS_SUFFIX, POS_REPLACE })
          if (!aRealPositions.contains (sMixPos))
            aRealPositions.add (sMixPos);
      }
      else
        if (!aRealPositions.contains (sPos))
          aRealPositions.add (sPos);

    final String sDisplayWs = getDisplayValue (sWS);
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final String sPos : aRealPositions)
      ret.add (switch (sPos)
      {
        case POS_PREFIX -> new NewValue ("whitespace prefix '" + sDisplayWs + "'", sWS + sCurrentValue);
        case POS_SUFFIX -> new NewValue ("whitespace suffix '" + sDisplayWs + "'", sCurrentValue + sWS);
        default -> new NewValue ("whitespace replace '" + sDisplayWs + "'", sWS);
      });
    return ret;
  }
}
