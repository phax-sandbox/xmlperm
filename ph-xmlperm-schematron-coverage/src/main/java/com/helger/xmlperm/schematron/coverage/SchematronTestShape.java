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

import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * A test of a Schematron assertion in one of the forms the coverage derives mutations for. The
 * forms are recognised in the test text (whitespace normalised); a recognised form only proposes a
 * mutation - every claim is confirmed by running the Schematron, so a test that looks like a form
 * but means something else creates no wrong claim.
 *
 * @param kind
 *        The form.
 * @param path
 *        The path the test is about, relative to the context node.
 * @param operator
 *        The comparison operator for {@link EKind#COUNT}, {@link EKind#DECIMALS} and
 *        {@link EKind#COMPARISON}, else <code>null</code>.
 * @param number
 *        The number compared with, else <code>null</code>.
 * @param codes
 *        The codes of {@link EKind#CODE_LIST}, else empty.
 * @author Philip Helger
 */
record SchematronTestShape (@NonNull EKind kind,
                            @NonNull String path,
                            @Nullable String operator,
                            @Nullable String number,
                            @NonNull ICommonsList <String> codes)
{
  /** The forms of tests. */
  enum EKind
  {
    /** <code>exists(p)</code> or <code>p</code> */
    @SuppressWarnings ("hiding")
    EXISTS,
    /** <code>normalize-space(p) != ''</code> */
    @SuppressWarnings ("hiding")
    NOT_EMPTY,
    /** <code>count(p) &lt;= n</code>, <code>&lt;</code> or <code>=</code> */
    @SuppressWarnings ("hiding")
    COUNT,
    /**
     * <code>contains(' A B ', concat(' ', normalize-space(p), ' '))</code>, optionally with a guard
     */
    @SuppressWarnings ("hiding")
    CODE_LIST,
    /** <code>string-length(substring-after(p, '.')) &lt;= n</code> */
    @SuppressWarnings ("hiding")
    DECIMALS,
    /**
     * <code>p &gt;= n</code>, <code>&gt;</code>, <code>&lt;=</code>, <code>&lt;</code>, also as
     * <code>xs:decimal(p) &gt;= n</code>
     */
    @SuppressWarnings ("hiding")
    COMPARISON,
    /**
     * <code>not(p)</code> with a path of child element steps (the first one may start with
     * <code>//</code>, a step may be a union <code>(a|b)</code>), optionally ending with an
     * attribute
     */
    @SuppressWarnings ("hiding")
    ABSENT
  }

  private static final String NAME = "(?:@?(?:[A-Za-z_][\\w.\\-]*:)?(?:[A-Za-z_][\\w.\\-]*|\\*)|\\.\\.|\\.)";
  private static final String STEP = NAME + "(?:\\[[^\\[\\]]*\\])*";
  private static final String PATH = STEP + "(?:/" + STEP + ")*";
  private static final String NUMBER = "(-?\\d+(?:\\.\\d+)?)";

  private static final String QNAME = "(?:[A-Za-z_][\\w.\\-]*:)?[A-Za-z_][\\w.\\-]*";
  private static final String UNION_STEP = "(?:" + QNAME + "|\\(" + QNAME + "(?:\\|" + QNAME + ")+\\))";
  private static final Pattern ABSENT = Pattern.compile ("not\\(((?://)?" +
                                                         UNION_STEP +
                                                         "(?:/" +
                                                         UNION_STEP +
                                                         ")*(?:/@" +
                                                         QNAME +
                                                         ")?|@" +
                                                         QNAME +
                                                         ")\\)");
  private static final Pattern EXISTS = Pattern.compile ("(?:exists\\()?\\(?(" + PATH + ")\\)?\\)?");
  private static final Pattern NOT_EMPTY = Pattern.compile ("normalize-space\\((" + PATH + ")\\) ?!= ?''");
  private static final Pattern COUNT = Pattern.compile ("count\\((" + PATH + ")\\) ?(<=|<|=|le|lt|eq) ?(\\d+)");
  private static final Pattern DECIMALS = Pattern.compile ("string-length\\(substring-after\\((" +
                                                           PATH +
                                                           "), ?'\\.'\\)\\) ?(<=|<|le|lt) ?(\\d+)");
  private static final Pattern COMPARISON = Pattern.compile ("(?:xs:decimal\\()?\\(?(" +
                                                             PATH +
                                                             ")\\)?\\)? ?(>=|>|<=|<|ge|gt|le|lt) ?" +
                                                             NUMBER);
  private static final Pattern CODE_LIST = Pattern.compile ("contains\\(' ((?:[^' ]+ )+)', ?concat\\(' ', ?normalize-space\\((" +
                                                            PATH +
                                                            ")\\), ?' '\\)\\)");

  static boolean isBalanced (@NonNull final String sText)
  {
    int nDepth = 0;
    boolean bInString = false;
    char cQuote = 0;
    for (final char cChar : sText.toCharArray ())
      if (bInString)
      {
        if (cChar == cQuote)
          bInString = false;
      }
      else
        if (cChar == '\'' || cChar == '"')
        {
          bInString = true;
          cQuote = cChar;
        }
        else
          if (cChar == '(')
            nDepth++;
          else
            if (cChar == ')')
            {
              nDepth--;
              if (nDepth < 0)
                return false;
            }
    return nDepth == 0 && !bInString;
  }

  /**
   * @return The test with whitespace collapsed, and without whitespace next to parentheses and
   *         commas - except in string literals.
   */
  @NonNull
  private static String _getWithoutOptionalSpaces (@NonNull final String sTest)
  {
    final String sCollapsed = sTest.replaceAll ("\\s+", " ").trim ();
    final StringBuilder aSB = new StringBuilder ();
    char cQuote = 0;
    for (int i = 0; i < sCollapsed.length (); ++i)
    {
      final char cChar = sCollapsed.charAt (i);
      if (cQuote != 0)
      {
        if (cChar == cQuote)
          cQuote = 0;
        aSB.append (cChar);
      }
      else
        if (cChar == '\'' || cChar == '"')
        {
          cQuote = cChar;
          aSB.append (cChar);
        }
        else
          if (cChar == ' ')
          {
            final char cPrev = aSB.isEmpty () ? 0 : aSB.charAt (aSB.length () - 1);
            final char cNext = i + 1 < sCollapsed.length () ? sCollapsed.charAt (i + 1) : 0;
            if (cPrev != '(' && cPrev != ',' && cNext != ')' && cNext != ',')
              aSB.append (cChar);
          }
          else
            aSB.append (cChar);
    }
    return aSB.toString ();
  }

  @NonNull
  static String getNormalized (@NonNull final String sTest)
  {
    String ret = _getWithoutOptionalSpaces (sTest);
    // Remove enclosing parentheses that belong together
    while (ret.length () > 1 &&
           ret.charAt (0) == '(' &&
           ret.charAt (ret.length () - 1) == ')' &&
           isBalanced (ret.substring (1, ret.length () - 1)))
      ret = ret.substring (1, ret.length () - 1).trim ();
    return ret;
  }

  @NonNull
  private static String _getOperator (@NonNull final String sOperator)
  {
    return switch (sOperator)
    {
      case "le" -> "<=";
      case "lt" -> "<";
      case "eq" -> "=";
      case "ge" -> ">=";
      case "gt" -> ">";
      default -> sOperator;
    };
  }

  /**
   * @return The code list form, if the test is the code list check (optionally with the guard that
   *         the value contains no space) and nothing else.
   */
  @Nullable
  private static SchematronTestShape _getCodeList (@NonNull final String sTest)
  {
    final Matcher aMatcher = CODE_LIST.matcher (sTest);
    if (!aMatcher.find ())
      return null;
    final String sPath = aMatcher.group (2);
    final String sCodes = aMatcher.group (1);
    String sRest = sTest.substring (0, aMatcher.start ()) + sTest.substring (aMatcher.end ());
    sRest = sRest.replace ("not(contains(normalize-space(" + sPath + "),' '))", "")
                 .replace ("and", "")
                 .replace ("(", "")
                 .replace (")", "")
                 .trim ();
    if (!sRest.isEmpty ())
      return null;
    final ICommonsList <String> aCodes = new CommonsArrayList <> ();
    for (final String sCode : StringHelper.getExploded (' ', sCodes.trim ()))
      if (!sCode.isEmpty ())
        aCodes.add (sCode);
    return new SchematronTestShape (EKind.CODE_LIST, sPath, null, null, aCodes);
  }

  /**
   * Split a text at a keyword (with a space on each side) outside of parentheses and string
   * literals.
   */
  @NonNull
  static ICommonsList <String> splitTopLevel (@NonNull final String sText, @NonNull final String sKeyword)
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

  /**
   * @return The text without enclosing parentheses that belong together.
   */
  @NonNull
  static String getWithoutEnclosingParentheses (@NonNull final String sText)
  {
    String ret = sText.trim ();
    while (ret.length () > 1 &&
           ret.charAt (0) == '(' &&
           ret.charAt (ret.length () - 1) == ')' &&
           isBalanced (ret.substring (1, ret.length () - 1)))
      ret = ret.substring (1, ret.length () - 1).trim ();
    return ret;
  }

  private static void _addConjunctsRecursive (@NonNull final String sText,
                                              @NonNull final ICommonsList <String> aConjuncts)
  {
    final String sStripped = getWithoutEnclosingParentheses (sText);
    final ICommonsList <String> aParts = splitTopLevel (sStripped, "and");
    if (aParts.size () == 1)
      aConjuncts.add (sStripped);
    else
      for (final String sPart : aParts)
        _addConjunctsRecursive (sPart, aConjuncts);
  }

  /**
   * Split a test into its branches (the parts of a top-level <code>or</code>), and each branch into
   * its conjuncts (the parts of <code>and</code>, also of nested parentheses).
   *
   * @param sTest
   *        The test. May not be <code>null</code>.
   * @return The branches with their conjuncts, normalised. Never <code>null</code>.
   */
  @NonNull
  static ICommonsList <ICommonsList <String>> getBranches (@NonNull final String sTest)
  {
    final ICommonsList <ICommonsList <String>> ret = new CommonsArrayList <> ();
    for (final String sBranch : splitTopLevel (getNormalized (sTest), "or"))
    {
      final ICommonsList <String> aConjuncts = new CommonsArrayList <> ();
      _addConjunctsRecursive (sBranch, aConjuncts);
      ret.add (aConjuncts);
    }
    return ret;
  }

  /**
   * Recognise the form of a test.
   *
   * @param sTest
   *        The test of an assertion. May not be <code>null</code>.
   * @return The form, or <code>null</code> if the test has none of the supported forms.
   */
  @Nullable
  static SchematronTestShape of (@NonNull final String sTest)
  {
    final String sNormalized = getNormalized (sTest);
    Matcher aMatcher = NOT_EMPTY.matcher (sNormalized);
    if (aMatcher.matches ())
      return new SchematronTestShape (EKind.NOT_EMPTY, aMatcher.group (1), null, null, new CommonsArrayList <> ());
    aMatcher = COUNT.matcher (sNormalized);
    if (aMatcher.matches ())
      return new SchematronTestShape (EKind.COUNT,
                                      aMatcher.group (1),
                                      _getOperator (aMatcher.group (2)),
                                      aMatcher.group (3),
                                      new CommonsArrayList <> ());
    aMatcher = DECIMALS.matcher (sNormalized);
    if (aMatcher.matches ())
      return new SchematronTestShape (EKind.DECIMALS,
                                      aMatcher.group (1),
                                      _getOperator (aMatcher.group (2)),
                                      aMatcher.group (3),
                                      new CommonsArrayList <> ());
    aMatcher = COMPARISON.matcher (sNormalized);
    if (aMatcher.matches ())
      return new SchematronTestShape (EKind.COMPARISON,
                                      aMatcher.group (1),
                                      _getOperator (aMatcher.group (2)),
                                      aMatcher.group (3),
                                      new CommonsArrayList <> ());
    aMatcher = ABSENT.matcher (sNormalized);
    if (aMatcher.matches ())
      return new SchematronTestShape (EKind.ABSENT, aMatcher.group (1), null, null, new CommonsArrayList <> ());
    final SchematronTestShape aCodeList = _getCodeList (sNormalized);
    if (aCodeList != null)
      return aCodeList;
    aMatcher = EXISTS.matcher (sNormalized);
    if (aMatcher.matches () && isBalanced (sNormalized))
      return new SchematronTestShape (EKind.EXISTS, aMatcher.group (1), null, null, new CommonsArrayList <> ());
    return null;
  }
}
