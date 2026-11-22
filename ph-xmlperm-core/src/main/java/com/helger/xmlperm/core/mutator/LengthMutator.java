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

import java.util.Random;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Mutator <code>length</code>: replaces the character content with random text of certain
 * lengths. The lengths are taken from <code>lengths</code>, plus the boundary values around
 * <code>min-length</code> (min - 1 and min) and <code>max-length</code> (max and max + 1). Duplicate
 * lengths create only one variant. The random text is reproducible via the seed. Without any of
 * these keys, the length facets of the schema type of the target are used (atomic string types
 * only).
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class LengthMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "length";

  private static final String PARAM_LENGTHS = "lengths";
  /** The key <code>min-length</code> */
  public static final String PARAM_MIN_LENGTH = "min-length";
  /** The key <code>max-length</code> */
  public static final String PARAM_MAX_LENGTH = "max-length";
  private static final String PARAM_CHARSET = "charset";

  private static final String CHARSET_ALPHA = "alpha";
  private static final String CHARSET_ALNUM = "alnum";
  private static final String CHARSET_NUMERIC = "numeric";

  private static final String CHARS_ALPHA = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
  private static final String CHARS_NUMERIC = "0123456789";

  /** Built-in types whose length facets count characters */
  private static final ICommonsSet <String> STRING_TYPES = new CommonsHashSet <> ("string",
                                                                                 "normalizedString",
                                                                                 "token",
                                                                                 "language",
                                                                                 "NMTOKEN",
                                                                                 "Name",
                                                                                 "NCName",
                                                                                 "ID",
                                                                                 "IDREF",
                                                                                 "ENTITY",
                                                                                 "anyURI");

  /**
   * Constructor
   */
  public LengthMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the character content with random text of certain lengths",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_LENGTHS,
                                                                     "Comma separated exact lengths"),
                                    MutatorParam.optional (PARAM_MIN_LENGTH,
                                                           "The minimum length: creates min - 1 (if >= 0) and min"),
                                    MutatorParam.optional (PARAM_MAX_LENGTH,
                                                           "The maximum length: creates max and max + 1"),
                                    MutatorParam.optional (PARAM_CHARSET,
                                                           "The characters to use: alpha, alnum (default) or numeric")));
  }

  @NonNull
  private static String _createRandomText (@NonNull final Random aRandom, @NonNull final String sChars, final int nLength)
  {
    final char [] ret = new char [nLength];
    for (int i = 0; i < nLength; ++i)
      ret[i] = sChars.charAt (aRandom.nextInt (sChars.length ()));
    return new String (ret);
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <Integer> aExplicit = getIntegers (aCtx, PARAM_LENGTHS, 0);
    boolean bHasMin = aCtx.getParameters ().has (PARAM_MIN_LENGTH);
    boolean bHasMax = aCtx.getParameters ().has (PARAM_MAX_LENGTH);
    Integer aMin = getInteger (aCtx, PARAM_MIN_LENGTH, 0, 0);
    Integer aMax = getInteger (aCtx, PARAM_MAX_LENGTH, 0, 0);
    if (aExplicit != null && aExplicit.isEmpty () && !bHasMin && !bHasMax)
    {
      // Without parameters the length facets of an atomic string schema type are used; for list types
      // they count items and for binary types octets, so those are not used
      final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
      if (aSchema != null && aSchema.isAtomic () && STRING_TYPES.contains (aSchema.builtinType ()))
      {
        if (aSchema.length () != null)
        {
          aMin = aSchema.length ();
          aMax = aSchema.length ();
          bHasMin = true;
          bHasMax = true;
        }
        else
        {
          if (aSchema.minLength () != null)
          {
            aMin = aSchema.minLength ();
            bHasMin = true;
          }
          if (aSchema.maxLength () != null)
          {
            aMax = aSchema.maxLength ();
            bHasMax = true;
          }
        }
      }
    }
    final ICommonsList <String> aCharset = getKeywords (aCtx,
                                                        PARAM_CHARSET,
                                                        new CommonsArrayList <> (CHARSET_ALPHA,
                                                                                 CHARSET_ALNUM,
                                                                                 CHARSET_NUMERIC),
                                                        new CommonsArrayList <> (CHARSET_ALNUM));
    if (aExplicit == null || aMin == null || aMax == null || aCharset == null)
      return null;
    if (aCharset.size () != 1)
    {
      aCtx.error ("The key '" + PARAM_CHARSET + "' requires exactly one value");
      return null;
    }
    if (aExplicit.isEmpty () && !bHasMin && !bHasMax)
    {
      aCtx.error ("At least one of the keys '" + PARAM_LENGTHS + "', '" + PARAM_MIN_LENGTH + "' and '" +
                  PARAM_MAX_LENGTH + "', or a string schema type with length facets, is required");
      return null;
    }
    if (bHasMin && bHasMax && aMin.intValue () > aMax.intValue ())
    {
      aCtx.error ("The value of '" + PARAM_MIN_LENGTH + "' is larger than the value of '" + PARAM_MAX_LENGTH + "'");
      return null;
    }

    final ICommonsOrderedSet <Integer> aLengths = new CommonsLinkedHashSet <> (aExplicit);
    if (bHasMin)
    {
      if (aMin.intValue () > 0)
        aLengths.add (Integer.valueOf (aMin.intValue () - 1));
      aLengths.add (aMin);
    }
    if (bHasMax)
    {
      aLengths.add (aMax);
      aLengths.add (Integer.valueOf (aMax.intValue () + 1));
    }
    // Lengths outside the stated minimum and maximum are known to be invalid
    final ICommonsSet <Integer> aInvalid = new CommonsHashSet <> ();
    if (bHasMin && aMin.intValue () > 0)
      aInvalid.add (Integer.valueOf (aMin.intValue () - 1));
    if (bHasMax)
      aInvalid.add (Integer.valueOf (aMax.intValue () + 1));

    final String sChars = switch (aCharset.getFirstOrNull ())
    {
      case CHARSET_ALPHA -> CHARS_ALPHA;
      case CHARSET_NUMERIC -> CHARS_NUMERIC;
      default -> CHARS_ALPHA + CHARS_NUMERIC;
    };
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final Integer aLength : aLengths)
      ret.add (new NewValue ("length " + aLength,
                             _createRandomText (aCtx.getRandom (), sChars, aLength.intValue ()),
                             aInvalid.contains (aLength)));
    return ret;
  }
}
