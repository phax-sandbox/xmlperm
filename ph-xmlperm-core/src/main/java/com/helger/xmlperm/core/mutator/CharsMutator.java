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
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>chars</code>: adds special characters to the character content, or replaces the
 * content with them. One variant per character set and position. Only characters that are allowed
 * in XML 1.0 are used; the serialiser escapes them where needed.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class CharsMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "chars";

  private static final String PARAM_SET = "set";
  private static final String PARAM_POSITION = "position";

  private static final String POS_PREFIX = "prefix";
  private static final String POS_SUFFIX = "suffix";
  private static final String POS_REPLACE = "replace";

  /** All character sets by name, in documentation order */
  private static final ICommonsOrderedMap <String, String> SETS = new CommonsLinkedHashMap <> ();
  static
  {
    SETS.put ("amp", "&");
    SETS.put ("lt", "<");
    SETS.put ("gt", ">");
    SETS.put ("quot", "\"");
    SETS.put ("apos", "'");
    // No-break space
    SETS.put ("nbsp", " ");
    // Zero width space
    SETS.put ("zwsp", "​");
    // Byte order mark as zero width no-break space
    SETS.put ("bom", "﻿");
    // Right-to-left override
    SETS.put ("rtl", "‮");
    // 'e' with combining acute accent
    SETS.put ("combining", "é");
    // German umlauts and sharp s
    SETS.put ("latin1", "äöüß");
    // Chinese character
    SETS.put ("cjk", "中");
    // Grinning face - outside the Basic Multilingual Plane
    SETS.put ("emoji", "😀");
  }

  /**
   * Constructor
   */
  public CharsMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Adds special characters to the character content or replaces the content with them",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_SET,
                                                                     "Comma separated character sets: " +
                                                                                SETS.keySet () +
                                                                                ". Default is all"),
                                    MutatorParam.optionalRepeatable (PARAM_POSITION,
                                                                     "Comma separated positions: prefix, suffix (default), replace")));
  }

  /**
   * @return The names of all supported character sets in documentation order. Never
   *         <code>null</code>.
   */
  @NonNull
  public static ICommonsList <String> getAllSetNames ()
  {
    return new CommonsArrayList <> (SETS.keySet ());
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aSets = getKeywords (aCtx, PARAM_SET, getAllSetNames (), getAllSetNames ());
    final ICommonsList <String> aPositions = getKeywords (aCtx,
                                                          PARAM_POSITION,
                                                          new CommonsArrayList <> (POS_PREFIX, POS_SUFFIX, POS_REPLACE),
                                                          new CommonsArrayList <> (POS_SUFFIX));
    if (aSets == null || aPositions == null)
      return null;

    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final String sSet : aSets)
    {
      final String sChars = SETS.get (sSet);
      for (final String sPos : aPositions)
        ret.add (switch (sPos)
        {
          case POS_PREFIX -> new NewValue ("chars " + sSet + " prefix", sChars + sCurrentValue);
          case POS_SUFFIX -> new NewValue ("chars " + sSet + " suffix", sCurrentValue + sChars);
          default -> new NewValue ("chars " + sSet + " replace", sChars);
        });
    }
    return ret;
  }
}
