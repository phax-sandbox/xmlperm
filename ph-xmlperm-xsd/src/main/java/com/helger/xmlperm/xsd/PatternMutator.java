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

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdInvalidException;
import com.helger.phoxtrot.xsd.XsdPatternMatcher;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.mutator.AbstractCharacterDataMutator;

/**
 * Mutator <code>pattern</code>: replaces the character content with values generated from XSD
 * pattern facets - values that match (shortest, typical, longest) and values that violate a
 * pattern (too few or too many repetitions, a character outside a class, the empty value). The
 * patterns are taken from the key <code>pattern</code> (several keys are alternatives, like the
 * patterns of one XSD restriction step) or from the schema type of the target. Every value is
 * verified with the pattern matcher of phoxtrot; violating values are known to be invalid unless
 * whitespace normalisation could change them.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class PatternMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "pattern";

  /** The key <code>pattern</code> */
  public static final String PARAM_PATTERN = "pattern";
  private static final String PARAM_MODE = "mode";

  private static final String MODE_MATCH = "match";
  private static final String MODE_VIOLATE = "violate";

  private static final int MAX_VIOLATIONS_PER_PATTERN = 20;

  /**
   * Constructor
   */
  public PatternMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the character content with values that match or violate XSD pattern facets",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_PATTERN,
                                                                     "An XSD regular expression; several keys are alternatives (default: the patterns of the schema type)"),
                                    MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated variant kinds: match, violate (default: both)")));
  }

  /**
   * A pattern with its matcher.
   *
   * @param source
   *        The XSD regular expression.
   * @param matcher
   *        The matcher.
   */
  private record CompiledPattern (@NonNull String source, @NonNull XsdPatternMatcher matcher)
  {}

  @NonNull
  private static XsdPatternMatcher _compile (@NonNull final String sPattern)
  {
    try
    {
      return XsdPatternMatcher.compile (sPattern, EXsdVersion.V10);
    }
    catch (final XsdInvalidException ex)
    {
      // Constructs only allowed in XSD 1.1
      return XsdPatternMatcher.compile (sPattern, EXsdVersion.V11);
    }
  }

  /**
   * @return {@link Boolean#TRUE} if one of the alternatives matches, {@link Boolean#FALSE} if none
   *         matches, <code>null</code> if the matcher cannot decide.
   */
  @Nullable
  private static Boolean _matchesStep (@NonNull final ICommonsList <CompiledPattern> aStep, @NonNull final String sValue)
  {
    try
    {
      for (final CompiledPattern aPattern : aStep)
        if (aPattern.matcher ().matches (sValue))
          return Boolean.TRUE;
      return Boolean.FALSE;
    }
    catch (final XsdUnsupportedException ex)
    {
      return null;
    }
  }

  private static boolean _matchesAll (@NonNull final ICommonsList <ICommonsList <CompiledPattern>> aSteps,
                                      @NonNull final String sValue)
  {
    for (final ICommonsList <CompiledPattern> aStep : aSteps)
      if (!Boolean.TRUE.equals (_matchesStep (aStep, sValue)))
        return false;
    return true;
  }

  @NonNull
  private static String _getEditDescription (final XsdRegexGenerator.@NonNull Edit aEdit)
  {
    final String sPrefix = switch (aEdit.kind ())
    {
      case FEWER -> "too few ";
      case MORE -> "too many ";
      case OUTSIDE -> "other character than ";
    };
    return sPrefix + aEdit.node ().source ();
  }

  private static void _addMatches (@NonNull final IMutationContext aCtx,
                                   @NonNull final ICommonsList <ICommonsList <CompiledPattern>> aSteps,
                                   @NonNull final ICommonsList <NewValue> aValues)
  {
    // The nearest step is the most specific one; its values are checked against all steps
    for (final CompiledPattern aPattern : aSteps.getFirstOrNull ())
    {
      final XsdRegexGenerator aGenerator;
      try
      {
        aGenerator = XsdRegexGenerator.parse (aPattern.source (), aCtx.getRandom ());
      }
      catch (final IllegalArgumentException ex)
      {
        aCtx.warn ("No values can be generated for the pattern '" + aPattern.source () + "': " + ex.getMessage ());
        continue;
      }
      for (final XsdRegexGenerator.EMode eMode : XsdRegexGenerator.EMode.values ())
      {
        final String sValue = aGenerator.generate (eMode, null);
        if (sValue != null && _matchesAll (aSteps, sValue))
          aValues.add (new NewValue ("match " + eMode.name ().toLowerCase (Locale.ROOT) + " '" + getDisplayValue (aPattern.source ()) + "'",
                                     sValue));
      }
    }
  }

  private static void _addViolations (@NonNull final IMutationContext aCtx,
                                      @NonNull final ICommonsList <ICommonsList <CompiledPattern>> aSteps,
                                      @NonNull final ICommonsList <NewValue> aValues)
  {
    for (final ICommonsList <CompiledPattern> aStep : aSteps)
    {
      if (Boolean.FALSE.equals (_matchesStep (aStep, "")))
        aValues.add (new NewValue ("violation empty", "", true));
      for (final CompiledPattern aPattern : aStep)
      {
        final XsdRegexGenerator aGenerator;
        try
        {
          aGenerator = XsdRegexGenerator.parse (aPattern.source (), aCtx.getRandom ());
        }
        catch (final IllegalArgumentException ex)
        {
          // Already reported for matching values if that mode is active
          continue;
        }
        int nCount = 0;
        for (final XsdRegexGenerator.Edit aEdit : aGenerator.getAllEdits ())
        {
          if (nCount >= MAX_VIOLATIONS_PER_PATTERN)
            break;
          final String sValue = aGenerator.generate (XsdRegexGenerator.EMode.SHORTEST, aEdit);
          // Only values that certainly do not match the step violate it
          if (sValue != null && Boolean.FALSE.equals (_matchesStep (aStep, sValue)))
          {
            // Whitespace normalisation of the type could make the value match after all
            final boolean bKnownInvalid = XmlWhitespace.collapseXmlWhitespace (sValue).equals (sValue);
            aValues.add (new NewValue ("violation " + getDisplayValue (_getEditDescription (aEdit)), sValue, bKnownInvalid));
            nCount++;
          }
        }
      }
    }
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aModes = getKeywords (aCtx,
                                                      PARAM_MODE,
                                                      new CommonsArrayList <> (MODE_MATCH, MODE_VIOLATE),
                                                      new CommonsArrayList <> (MODE_MATCH, MODE_VIOLATE));
    if (aModes == null)
      return null;

    // The patterns: one step from the parameters, or all steps of the schema type
    final ICommonsList <ICommonsList <String>> aSources = new CommonsArrayList <> ();
    if (aCtx.getParameters ().has (PARAM_PATTERN))
      aSources.add (aCtx.getParameters ().getAll (PARAM_PATTERN));
    else
    {
      final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
      if (aSchema != null)
        aSources.addAll (aSchema.patterns ());
    }
    if (aSources.isEmpty ())
    {
      aCtx.error ("The key '" + PARAM_PATTERN + "' or a schema type with pattern facets is required");
      return null;
    }

    final ICommonsList <ICommonsList <CompiledPattern>> aSteps = new CommonsArrayList <> ();
    for (final ICommonsList <String> aStepSources : aSources)
    {
      final ICommonsList <CompiledPattern> aStep = new CommonsArrayList <> ();
      for (final String sPattern : aStepSources)
      {
        if (sPattern == null)
        {
          aCtx.error ("The key '" + PARAM_PATTERN + "' requires a value");
          return null;
        }
        try
        {
          aStep.add (new CompiledPattern (sPattern, _compile (sPattern)));
        }
        catch (final XsdInvalidException | XsdUnsupportedException ex)
        {
          aCtx.error ("The pattern '" + sPattern + "' cannot be used: " + ex.getMessage ());
          return null;
        }
      }
      aSteps.add (aStep);
    }

    final ICommonsList <NewValue> aAll = new CommonsArrayList <> ();
    if (aModes.contains (MODE_MATCH))
      _addMatches (aCtx, aSteps, aAll);
    if (aModes.contains (MODE_VIOLATE))
      _addViolations (aCtx, aSteps, aAll);

    // The first variant of a value is kept; it is known to be invalid if any variant of the value is
    final ICommonsMap <String, Integer> aSeen = new CommonsHashMap <> ();
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final NewValue aNewValue : aAll)
      if (!aNewValue.value ().equals (sCurrentValue))
      {
        final Integer aIndex = aSeen.get (aNewValue.value ());
        if (aIndex == null)
        {
          aSeen.put (aNewValue.value (), Integer.valueOf (ret.size ()));
          ret.add (aNewValue);
        }
        else
          if (aNewValue.knownInvalid ())
          {
            final NewValue aFirst = ret.get (aIndex.intValue ());
            ret.set (aIndex.intValue (), new NewValue (aFirst.name (), aFirst.value (), true));
          }
      }
    return ret;
  }
}
