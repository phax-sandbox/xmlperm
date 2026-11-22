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

import java.nio.file.Path;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.spi.ServiceLoaderHelper;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.xmlperm.api.ICodeListLoaderSpi;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Mutator <code>enumeration</code> (alias <code>codelist</code>): replaces the character content
 * with codes of a code list (<code>valid</code>) and with values derived from the codes that are not
 * in the list (<code>invalid</code>: other case, one character changed, truncated, extended, empty,
 * a placeholder). The codes come from the key <code>codes</code>, from a genericode file (key
 * <code>genericode</code>, read with ph-xmlperm-genericode) or from the enumeration of the schema
 * type of the target. Invalid values are known to be invalid for string based types, whose
 * enumerations compare the characters exactly.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class EnumerationMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "enumeration";

  /** The key <code>codes</code> */
  public static final String PARAM_CODES = "codes";
  /** The key <code>separator</code> */
  public static final String PARAM_SEPARATOR = "separator";
  private static final String PARAM_MODE = "mode";
  private static final String PARAM_MAX = "max";
  private static final String PARAM_GENERICODE = "genericode";
  private static final String PARAM_COLUMN = "column";

  private static final String MODE_VALID = "valid";
  private static final String MODE_INVALID = "invalid";

  private static final int DEFAULT_MAX = 10;

  /** All code list loaders found via ServiceLoader */
  private static final ICommonsList <ICodeListLoaderSpi> CODE_LIST_LOADERS = new CommonsArrayList <> (ServiceLoaderHelper.getAllSPIImplementations (ICodeListLoaderSpi.class));
  private static final String PLACEHOLDER = "XXX-INVALID";

  /** Built-in types whose values are compared character by character (after whitespace handling) */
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
  public EnumerationMutator ()
  {
    super (NAME,
           new CommonsArrayList <> ("codelist"),
           "Replaces the character content with codes of a code list and with derived codes that are not in it",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_CODES,
                                                                     "The codes, separated by the separator (default: the enumeration of the schema type)"),
                                    MutatorParam.optional (PARAM_GENERICODE,
                                                           "A genericode 1.0 file with the codes, relative to the folder of the input (needs ph-xmlperm-genericode)"),
                                    MutatorParam.optional (PARAM_COLUMN,
                                                           "The column of the genericode file with the codes (default: the first key column)"),
                                    MutatorParam.optional (PARAM_SEPARATOR,
                                                           "The separator of the codes. Default is '" +
                                                                            ValuesMutator.DEFAULT_SEPARATOR +
                                                                            "'"),
                                    MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated variant kinds: valid, invalid (default: both)"),
                                    MutatorParam.optional (PARAM_MAX,
                                                           "The maximum number of valid codes (default " +
                                                                      DEFAULT_MAX +
                                                                      "); the first and the last code are always included, the others are chosen randomly")));
  }

  @Nullable
  private static ICodeListLoaderSpi _getLoader (@NonNull final String sFormat)
  {
    for (final ICodeListLoaderSpi aLoader : CODE_LIST_LOADERS)
      if (aLoader.getFormat ().equals (sFormat))
        return aLoader;
    return null;
  }

  /** @return The codes of the code list file of the key, or <code>null</code> after an error. */
  @Nullable
  private static ICommonsList <String> _loadCodeList (@NonNull final IMutationContext aCtx, @NonNull final String sFormat)
  {
    final ICodeListLoaderSpi aLoader = _getLoader (sFormat);
    if (aLoader == null)
    {
      aCtx.error ("No loader for '" + sFormat + "' code lists is available - add ph-xmlperm-" + sFormat + " to the class path");
      return null;
    }
    final String sFile = aCtx.getParameters ().getFirst (sFormat);
    if (sFile == null || sFile.isEmpty ())
    {
      aCtx.error ("The key '" + sFormat + "' requires a file name");
      return null;
    }
    final Path aFile = aCtx.resolveResource (sFile);
    if (aFile == null)
      return null;
    final ICommonsList <String> ret = aLoader.loadCodes (aFile, aCtx.getParameters ().getFirst (PARAM_COLUMN), aCtx::error);
    if (ret != null && ret.isEmpty ())
      aCtx.error ("The code list '" + sFile + "' contains no codes");
    return ret == null || ret.isEmpty () ? null : ret;
  }

  /** @return The code with the last character replaced by the next letter or digit. */
  @NonNull
  private static String _changeLastChar (@NonNull final String sCode)
  {
    final char c = sCode.charAt (sCode.length () - 1);
    final char cNew;
    if (c == 'z')
      cNew = 'a';
    else
      if (c == 'Z')
        cNew = 'A';
      else
        if (c == '9')
          cNew = '0';
        else
          if (Character.isLetterOrDigit (c))
            cNew = (char) (c + 1);
          else
            cNew = 'X';
    return sCode.substring (0, sCode.length () - 1) + cNew;
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aModes = getKeywords (aCtx,
                                                      PARAM_MODE,
                                                      new CommonsArrayList <> (MODE_VALID, MODE_INVALID),
                                                      new CommonsArrayList <> (MODE_VALID, MODE_INVALID));
    final Integer aMax = getInteger (aCtx, PARAM_MAX, DEFAULT_MAX, 1);
    if (aModes == null || aMax == null)
      return null;

    // The code list: parameter or schema enumeration
    final ICommonsOrderedSet <String> aCodes = new CommonsLinkedHashSet <> ();
    boolean bExact = true;
    if (aCtx.getParameters ().has (PARAM_CODES))
    {
      final String sSeparator = aCtx.getParameters ().getFirst (PARAM_SEPARATOR);
      if (aCtx.getParameters ().has (PARAM_SEPARATOR) && (sSeparator == null || sSeparator.isEmpty ()))
      {
        aCtx.error ("The key '" + PARAM_SEPARATOR + "' may not be empty");
        return null;
      }
      aCodes.addAll (aCtx.getParameters ()
                         .getAllSplit (PARAM_CODES, sSeparator != null ? sSeparator : ValuesMutator.DEFAULT_SEPARATOR, true));
    }
    else
      if (aCtx.getParameters ().has (PARAM_GENERICODE))
      {
        final ICommonsList <String> aLoaded = _loadCodeList (aCtx, PARAM_GENERICODE);
        if (aLoaded == null)
          return null;
        aCodes.addAll (aLoaded);
      }
      else
      {
        final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
        if (aSchema != null)
        {
          aCodes.addAll (aSchema.enumeration ());
          bExact = STRING_TYPES.contains (aSchema.builtinType ());
        }
      }
    if (aCodes.isEmpty ())
    {
      aCtx.error ("The key '" + PARAM_CODES + "' or '" + PARAM_GENERICODE + "', or a schema type with an enumeration, is required");
      return null;
    }

    // Stated codes are compared as strings - unless the schema type of the target compares by value
    if (aCtx.getParameters ().has (PARAM_CODES) || aCtx.getParameters ().has (PARAM_GENERICODE))
    {
      final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
      if (aSchema != null && !STRING_TYPES.contains (aSchema.builtinType ()))
      {
        aCtx.warn ("The schema type '" + aSchema.typeName () + "' of " + aTarget.getDisplayName () +
                   " is not string based (it is based on 'xs:" + aSchema.builtinType () +
                   "'), so the values outside the code list are not known to be invalid");
        bExact = false;
      }
    }

    final ICommonsList <NewValue> aAll = new CommonsArrayList <> ();
    if (aModes.contains (MODE_VALID))
    {
      final ICommonsList <String> aCandidates = new CommonsArrayList <> (aCodes);
      aCandidates.remove (sCurrentValue);
      final ICommonsOrderedSet <String> aChosen = new CommonsLinkedHashSet <> ();
      if (aCandidates.size () <= aMax.intValue ())
        aChosen.addAll (aCandidates);
      else
      {
        // The first and the last code, the rest at random
        aChosen.add (aCandidates.getFirstOrNull ());
        if (aMax.intValue () > 1)
          aChosen.add (aCandidates.getLastOrNull ());
        while (aChosen.size () < aMax.intValue ())
          aChosen.add (aCandidates.get (aCtx.getRandom ().nextInt (aCandidates.size ())));
      }
      for (final String sCode : aChosen)
        aAll.add (new NewValue ("code '" + getDisplayValue (sCode) + "'", sCode));
    }
    if (aModes.contains (MODE_INVALID))
    {
      // Derived from the first code that has letters or digits, so that the values look plausible
      final String sBase = aCodes.findFirst (x -> !x.isEmpty ());
      final ICommonsList <NewValue> aCandidates = new CommonsArrayList <> ();
      if (sBase != null)
      {
        aCandidates.add (new NewValue ("lower case", sBase.toLowerCase (Locale.ROOT)));
        aCandidates.add (new NewValue ("upper case", sBase.toUpperCase (Locale.ROOT)));
        aCandidates.add (new NewValue ("changed character", _changeLastChar (sBase)));
        if (sBase.length () > 1)
          aCandidates.add (new NewValue ("truncated", sBase.substring (0, sBase.length () - 1)));
        aCandidates.add (new NewValue ("extended", sBase + "X"));
      }
      aCandidates.add (new NewValue ("empty", ""));
      aCandidates.add (new NewValue ("placeholder", PLACEHOLDER));
      for (final NewValue aCandidate : aCandidates)
      {
        final String sValue = aCandidate.value ();
        // Not in the list, also not after whitespace normalisation
        if (!aCodes.contains (sValue) && !aCodes.contains (XmlWhitespace.collapseXmlWhitespace (sValue)))
          aAll.add (new NewValue ("invalid " + aCandidate.name () + " '" + getDisplayValue (sValue) + "'",
                                  sValue,
                                  bExact));
      }
    }

    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    aSeen.add (sCurrentValue);
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final NewValue aNewValue : aAll)
      if (aSeen.add (aNewValue.value ()))
        ret.add (aNewValue);
    return ret;
  }
}
