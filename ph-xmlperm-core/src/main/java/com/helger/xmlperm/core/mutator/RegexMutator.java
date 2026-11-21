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

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>regex</code>: replaces matches of a regular expression in the character content.
 * Each expression is written like in sed, <code>/pattern/replacement/flags</code>: the first
 * character is the delimiter (any character that is neither a letter, a digit, whitespace nor a
 * backslash), a delimiter inside the pattern or replacement is escaped with a backslash. The
 * pattern and replacement use the Java syntax (<code>$1</code> refers to a group). Flags:
 * <code>g</code> replaces all matches (default: the first one only), <code>i</code> ignores the
 * case, <code>m</code> lets <code>^</code> and <code>$</code> match at line breaks, <code>s</code>
 * lets <code>.</code> match line breaks. Each expression creates one variant; an expression that
 * does not match the current content creates none and a warning.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class RegexMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "regex";

  private static final String PARAM_EXPRESSION = "expression";

  /**
   * Constructor
   */
  public RegexMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces matches of regular expressions (sed style /pattern/replacement/flags) in the character content",
           new CommonsArrayList <> (MutatorParam.requiredRepeatable (PARAM_EXPRESSION,
                                                                     "An expression /pattern/replacement/flags with the flags g (all matches), i (ignore case), m (multi-line) and s (dot matches line breaks); one variant per expression")));
  }

  /**
   * A parsed expression.
   *
   * @param source
   *        The expression as written.
   * @param pattern
   *        The compiled pattern.
   * @param replacement
   *        The replacement in Java syntax.
   * @param global
   *        <code>true</code> to replace all matches.
   */
  private record Expression (@NonNull String source,
                             @NonNull Pattern pattern,
                             @NonNull String replacement,
                             boolean global)
  {}

  @Nullable
  private static Expression _parse (@NonNull final IMutationContext aCtx, @Nullable final String sExpression)
  {
    final String sForm = "An expression has the form /pattern/replacement/flags";
    if (sExpression == null || sExpression.isEmpty ())
    {
      aCtx.error ("The key '" + PARAM_EXPRESSION + "' requires a value. " + sForm);
      return null;
    }
    final char cDelimiter = sExpression.charAt (0);
    if (Character.isLetterOrDigit (cDelimiter) || Character.isWhitespace (cDelimiter) || cDelimiter == '\\')
    {
      aCtx.error ("Invalid delimiter '" + cDelimiter + "' in the expression '" + sExpression +
                  "'. The first character must be neither a letter, a digit, whitespace nor a backslash");
      return null;
    }

    // Split at the unescaped delimiters; a backslash before the delimiter is removed, all other
    // backslashes are kept for the regular expression
    final ICommonsList <String> aParts = new CommonsArrayList <> ();
    StringBuilder aCur = new StringBuilder ();
    final int nLen = sExpression.length ();
    for (int i = 1; i < nLen; ++i)
    {
      final char c = sExpression.charAt (i);
      if (c == '\\' && i + 1 < nLen && sExpression.charAt (i + 1) == cDelimiter)
      {
        aCur.append (cDelimiter);
        i++;
      }
      else
        if (c == cDelimiter)
        {
          aParts.add (aCur.toString ());
          aCur = new StringBuilder ();
        }
        else
          aCur.append (c);
    }
    if (aParts.size () != 2)
    {
      aCtx.error ("Invalid expression '" + sExpression + "'. " + sForm + " with exactly three delimiters");
      return null;
    }
    final String sFlags = aCur.toString ();

    boolean bGlobal = false;
    int nFlags = 0;
    for (final char c : sFlags.toCharArray ())
      switch (c)
      {
        case 'g' -> bGlobal = true;
        case 'i' -> nFlags |= Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        case 'm' -> nFlags |= Pattern.MULTILINE;
        case 's' -> nFlags |= Pattern.DOTALL;
        default -> {
          aCtx.error ("Invalid flag '" + c + "' in the expression '" + sExpression + "'. Allowed are g, i, m and s");
          return null;
        }
      }

    try
    {
      return new Expression (sExpression, Pattern.compile (aParts.get (0), nFlags), aParts.get (1), bGlobal);
    }
    catch (final PatternSyntaxException ex)
    {
      aCtx.error ("Invalid regular expression in '" + sExpression + "': " + ex.getDescription ());
      return null;
    }
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <Expression> aExpressions = new CommonsArrayList <> ();
    for (final String sExpression : aCtx.getParameters ().getAll (PARAM_EXPRESSION))
    {
      final Expression aExpression = _parse (aCtx, sExpression);
      if (aExpression == null)
        return null;
      aExpressions.add (aExpression);
    }

    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final Expression aExpression : aExpressions)
    {
      final Matcher aMatcher = aExpression.pattern ().matcher (sCurrentValue);
      if (!aMatcher.find ())
      {
        aCtx.warn ("The expression '" + aExpression.source () + "' does not match the content '" +
                   getDisplayValue (sCurrentValue) +
                   "' of " +
                   aTarget.getDisplayName ());
        continue;
      }
      aMatcher.reset ();
      final String sNewValue;
      try
      {
        sNewValue = aExpression.global () ? aMatcher.replaceAll (aExpression.replacement ())
                                          : aMatcher.replaceFirst (aExpression.replacement ());
      }
      catch (final IllegalArgumentException | IndexOutOfBoundsException ex)
      {
        // E.g. a reference to a group that does not exist
        aCtx.error ("Invalid replacement in the expression '" + aExpression.source () + "': " + ex.getMessage ());
        return null;
      }
      ret.add (new NewValue ("regex '" + getDisplayValue (aExpression.source ()) + "'", sNewValue));
    }
    return ret;
  }
}
