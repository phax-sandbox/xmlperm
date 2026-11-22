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
package com.helger.xmlperm.schematron.coverage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * An equation <code>p = expression</code> (or <code>xs:decimal(p) = expression</code>) found in a
 * Schematron test: in the test itself, or in one branch of a test of the form
 * <code>(guard and p = expression) or (...)</code>. <code>p</code> is a path of child element steps,
 * the result of the expression; the expression is any XPath without variables.
 *
 * @param path
 *        The path of the computed value, relative to the rule context.
 * @param expression
 *        The expression that computes it, relative to the rule context.
 * @author Philip Helger
 */
record SchematronEquation (@NonNull String path, @NonNull String expression)
{
  private static final String QNAME = "(?:[A-Za-z_][\\w.\\-]*:)?[A-Za-z_][\\w.\\-]*";
  private static final String CHILD_STEP = "(?:child::)?" + QNAME;
  private static final Pattern SIMPLE_PATH = Pattern.compile (CHILD_STEP + "(?:/" + CHILD_STEP + ")*");
  private static final Pattern DECIMAL_OF_PATH = Pattern.compile ("xs:decimal\\((" + CHILD_STEP + "(?:/" + CHILD_STEP + ")*)\\)");

  /**
   * Split a text at a keyword (with a space on each side) outside of parentheses and string
   * literals.
   */
  @NonNull
  private static ICommonsList <String> _splitTopLevel (@NonNull final String sText, @NonNull final String sKeyword)
  {
    final String sSeparator = " " + sKeyword + " ";
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    int nDepth = 0;
    char cQuote = 0;
    int nStart = 0;
    for (int i = 0; i < sText.length (); ++i)
    {
      final char c = sText.charAt (i);
      if (cQuote != 0)
      {
        if (c == cQuote)
          cQuote = 0;
      }
      else
        if (c == '\'' || c == '"')
          cQuote = c;
        else
          if (c == '(' || c == '[')
            nDepth++;
          else
            if (c == ')' || c == ']')
              nDepth--;
            else
              if (nDepth == 0 && sText.startsWith (sSeparator, i))
              {
                ret.add (sText.substring (nStart, i).trim ());
                nStart = i + sSeparator.length ();
                i = nStart - 1;
              }
    }
    ret.add (sText.substring (nStart).trim ());
    return ret;
  }

  @NonNull
  private static String _getWithoutEnclosingParentheses (@NonNull final String sText)
  {
    String ret = sText.trim ();
    while (ret.length () > 1 &&
           ret.charAt (0) == '(' &&
           ret.charAt (ret.length () - 1) == ')' &&
           SchematronTestShape.isBalanced (ret.substring (1, ret.length () - 1)))
      ret = ret.substring (1, ret.length () - 1).trim ();
    return ret;
  }

  /**
   * @return The position of the top-level general comparison <code>=</code> (not part of
   *         <code>!=</code>, <code>&lt;=</code> or <code>&gt;=</code>), or of <code> eq </code>, -1
   *         if there is none. The length of the operator is in the second element.
   */
  private static int @NonNull [] _findEquals (@NonNull final String sText)
  {
    int nDepth = 0;
    char cQuote = 0;
    for (int i = 0; i < sText.length (); ++i)
    {
      final char c = sText.charAt (i);
      if (cQuote != 0)
      {
        if (c == cQuote)
          cQuote = 0;
      }
      else
        if (c == '\'' || c == '"')
          cQuote = c;
        else
          if (c == '(' || c == '[')
            nDepth++;
          else
            if (c == ')' || c == ']')
              nDepth--;
            else
              if (nDepth == 0)
              {
                if (c == '=' && i > 0 && "!<>".indexOf (sText.charAt (i - 1)) < 0)
                  return new int [] { i, 1 };
                if (sText.startsWith (" eq ", i))
                  return new int [] { i, 4 };
              }
    }
    return new int [] { -1, 0 };
  }

  /**
   * @return The path of the left side - a simple path, optionally in <code>xs:decimal(...)</code> -
   *         without <code>child::</code>, or <code>null</code> if it is something else.
   */
  @Nullable
  private static String _getPath (@NonNull final String sLeft)
  {
    final String sText = _getWithoutEnclosingParentheses (sLeft);
    final Matcher aMatcher = DECIMAL_OF_PATH.matcher (sText);
    final String sPath;
    if (aMatcher.matches ())
      sPath = aMatcher.group (1);
    else
      if (SIMPLE_PATH.matcher (sText).matches ())
        sPath = sText;
      else
        return null;
    return sPath.replace ("child::", "");
  }

  @Nullable
  private static SchematronEquation _getEquation (@NonNull final String sConjunct)
  {
    final String sText = _getWithoutEnclosingParentheses (sConjunct);
    final int [] aEquals = _findEquals (sText);
    if (aEquals[0] < 0)
      return null;
    final String sPath = _getPath (sText.substring (0, aEquals[0]));
    final String sExpression = sText.substring (aEquals[0] + aEquals[1]).trim ();
    if (sPath == null || sExpression.isEmpty ())
      return null;
    return new SchematronEquation (sPath, sExpression);
  }

  /**
   * Find the equations of a test: the first equation of every branch (the parts of a top-level
   * <code>or</code>), whose other parts (joined with <code>and</code>) are its guards.
   *
   * @param sTest
   *        The test. May not be <code>null</code>.
   * @return The equations in the order of the branches. Empty if the test uses variables or has
   *         none. Never <code>null</code>.
   */
  @NonNull
  static ICommonsList <SchematronEquation> getAll (@NonNull final String sTest)
  {
    final ICommonsList <SchematronEquation> ret = new CommonsArrayList <> ();
    if (sTest.indexOf ('$') >= 0)
      return ret;
    for (final String sBranch : _splitTopLevel (SchematronTestShape.getNormalized (sTest), "or"))
      for (final String sConjunct : _splitTopLevel (_getWithoutEnclosingParentheses (sBranch), "and"))
      {
        final SchematronEquation aEquation = _getEquation (sConjunct);
        if (aEquation != null)
        {
          ret.add (aEquation);
          break;
        }
      }
    return ret;
  }
}
