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

import java.util.Random;
import java.util.function.IntPredicate;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * Generates strings for an XSD regular expression (XML Schema Part 2, Appendix F): strings that
 * match it and strings that most likely do not. It is a heuristic generator - Unicode categories
 * and blocks are approximated with the JDK, character classes are represented by probing a fixed
 * list of characters - so every generated string must be verified with a real matcher (see
 * {@link com.helger.phoxtrot.xsd.XsdPatternMatcher}) before it is used.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class XsdRegexGenerator
{
  /** A node of the parsed expression */
  sealed interface INode permits Sequence, Alternative, Repetition, CharSet
  {
    /** @return The source of the node, for messages. */
    @NonNull
    String source ();
  }

  /**
   * A sequence of nodes.
   *
   * @param source
   *        The source.
   * @param items
   *        The nodes in order.
   */
  record Sequence (@NonNull String source, @NonNull ICommonsList <INode> items) implements INode
  {}

  /**
   * Alternatives.
   *
   * @param source
   *        The source.
   * @param branches
   *        The branches.
   */
  record Alternative (@NonNull String source, @NonNull ICommonsList <INode> branches) implements INode
  {}

  /**
   * A quantified node.
   *
   * @param source
   *        The source.
   * @param node
   *        The repeated node.
   * @param min
   *        The minimum count.
   * @param max
   *        The maximum count, {@link #UNBOUNDED} for none.
   */
  record Repetition (@NonNull String source, @NonNull INode node, @Nonnegative int min, int max) implements INode
  {}

  /**
   * A set of characters (a single character, a class or an escape).
   *
   * @param source
   *        The source.
   * @param predicate
   *        Decides about membership of a code point.
   * @param hints
   *        Code points to try first as members (e.g. the start of a range).
   */
  record CharSet (@NonNull String source, @NonNull IntPredicate predicate, int @NonNull [] hints) implements INode
  {}

  /** How long the generated strings should be */
  enum EMode
  {
    /** Every repetition at its minimum, the shortest alternative */
    SHORTEST,
    /** Random counts close to the minimum, random alternatives and characters */
    TYPICAL,
    /** Every repetition at its maximum (or the minimum plus 10 if unbounded or large) */
    LONGEST
  }

  /** How a violation is created */
  enum EEditKind
  {
    /** One repetition less than the minimum */
    FEWER,
    /** One repetition more than the maximum */
    MORE,
    /** A character outside the character set */
    OUTSIDE
  }

  /**
   * A change of one node that probably makes a generated string not match.
   *
   * @param node
   *        The node (compared by identity).
   * @param kind
   *        The kind of change.
   */
  record Edit (@NonNull INode node, @NonNull EEditKind kind)
  {}

  /** No maximum of a repetition */
  static final int UNBOUNDED = -1;

  private static final int MAX_EXTRA_REPETITIONS = 10;
  private static final int MAX_TYPICAL_EXTRA = 3;

  /**
   * The characters probed for members and non-members of character sets, in order of preference:
   * letters and digits first, whitespace last.
   */
  private static final int [] PROBES = "aAzZmM0159bxXY_-.:@#/,;+*()[]{}!?=&%$'\"<>|~^`\\éÄßøñ€£©°αΩЖж中日٣ \t\n".codePoints ()
                                                                                                                                                                                          .toArray ();

  private final String m_sPattern;
  private final int [] m_aCps;
  private int m_nPos;
  private final Random m_aRandom;
  private INode m_aRoot;

  private XsdRegexGenerator (@NonNull final String sPattern, @NonNull final Random aRandom)
  {
    m_sPattern = sPattern;
    m_aCps = sPattern.codePoints ().toArray ();
    m_aRandom = aRandom;
  }

  private static boolean _isXmlChar (final int c)
  {
    return c == 0x9 ||
           c == 0xA ||
           c == 0xD ||
           c >= 0x20 && c <= 0xD7FF ||
           c >= 0xE000 && c <= 0xFFFD ||
           c >= 0x10000 && c <= 0x10FFFF;
  }

  private static boolean _isNameStartChar (final int c)
  {
    return Character.isLetter (c) || c == '_' || c == ':';
  }

  private static boolean _isNameChar (final int c)
  {
    return _isNameStartChar (c) ||
           Character.isDigit (c) ||
           c == '-' ||
           c == '.' ||
           c == 0xB7 ||
           Character.getType (c) == Character.NON_SPACING_MARK ||
           Character.getType (c) == Character.COMBINING_SPACING_MARK;
  }

  @NonNull
  private static IntPredicate _getCategory (@NonNull final String sName)
  {
    final int [] aTypes = switch (sName)
    {
      case "L" -> new int [] { Character.UPPERCASE_LETTER,
                               Character.LOWERCASE_LETTER,
                               Character.TITLECASE_LETTER,
                               Character.MODIFIER_LETTER,
                               Character.OTHER_LETTER };
      case "Lu" -> new int [] { Character.UPPERCASE_LETTER };
      case "Ll" -> new int [] { Character.LOWERCASE_LETTER };
      case "Lt" -> new int [] { Character.TITLECASE_LETTER };
      case "Lm" -> new int [] { Character.MODIFIER_LETTER };
      case "Lo" -> new int [] { Character.OTHER_LETTER };
      case "M" -> new int [] { Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK };
      case "Mn" -> new int [] { Character.NON_SPACING_MARK };
      case "Mc" -> new int [] { Character.COMBINING_SPACING_MARK };
      case "Me" -> new int [] { Character.ENCLOSING_MARK };
      case "N" -> new int [] { Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER };
      case "Nd" -> new int [] { Character.DECIMAL_DIGIT_NUMBER };
      case "Nl" -> new int [] { Character.LETTER_NUMBER };
      case "No" -> new int [] { Character.OTHER_NUMBER };
      case "P" -> new int [] { Character.CONNECTOR_PUNCTUATION,
                               Character.DASH_PUNCTUATION,
                               Character.START_PUNCTUATION,
                               Character.END_PUNCTUATION,
                               Character.INITIAL_QUOTE_PUNCTUATION,
                               Character.FINAL_QUOTE_PUNCTUATION,
                               Character.OTHER_PUNCTUATION };
      case "Pc" -> new int [] { Character.CONNECTOR_PUNCTUATION };
      case "Pd" -> new int [] { Character.DASH_PUNCTUATION };
      case "Ps" -> new int [] { Character.START_PUNCTUATION };
      case "Pe" -> new int [] { Character.END_PUNCTUATION };
      case "Pi" -> new int [] { Character.INITIAL_QUOTE_PUNCTUATION };
      case "Pf" -> new int [] { Character.FINAL_QUOTE_PUNCTUATION };
      case "Po" -> new int [] { Character.OTHER_PUNCTUATION };
      case "Z" -> new int [] { Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR };
      case "Zs" -> new int [] { Character.SPACE_SEPARATOR };
      case "Zl" -> new int [] { Character.LINE_SEPARATOR };
      case "Zp" -> new int [] { Character.PARAGRAPH_SEPARATOR };
      case "S" -> new int [] { Character.MATH_SYMBOL,
                               Character.CURRENCY_SYMBOL,
                               Character.MODIFIER_SYMBOL,
                               Character.OTHER_SYMBOL };
      case "Sm" -> new int [] { Character.MATH_SYMBOL };
      case "Sc" -> new int [] { Character.CURRENCY_SYMBOL };
      case "Sk" -> new int [] { Character.MODIFIER_SYMBOL };
      case "So" -> new int [] { Character.OTHER_SYMBOL };
      case "C" -> new int [] { Character.CONTROL, Character.FORMAT, Character.PRIVATE_USE, Character.UNASSIGNED };
      case "Cc" -> new int [] { Character.CONTROL };
      case "Cf" -> new int [] { Character.FORMAT };
      case "Co" -> new int [] { Character.PRIVATE_USE };
      case "Cn" -> new int [] { Character.UNASSIGNED };
      default -> null;
    };
    if (aTypes != null)
      return c -> {
        final int nType = Character.getType (c);
        for (final int n : aTypes)
          if (n == nType)
            return true;
        return false;
      };
    if (sName.startsWith ("Is"))
      try
      {
        final Character.UnicodeBlock aBlock = Character.UnicodeBlock.forName (sName.substring (2));
        return c -> Character.UnicodeBlock.of (c) == aBlock;
      }
      catch (final IllegalArgumentException ex)
      {
        // Unknown block: matches anything, as XSD 1.1 reads it
      }
    return c -> true;
  }

  private boolean _hasMore ()
  {
    return m_nPos < m_aCps.length;
  }

  private int _peek ()
  {
    return m_aCps[m_nPos];
  }

  private int _next ()
  {
    if (!_hasMore ())
      throw new IllegalArgumentException ("Unexpected end of the pattern '" + m_sPattern + "'");
    return m_aCps[m_nPos++];
  }

  @NonNull
  private String _source (final int nStart)
  {
    return new String (m_aCps, nStart, m_nPos - nStart);
  }

  /** The multi character escapes and category escapes, after the backslash. */
  @Nullable
  private IntPredicate _parseClassEscape (final int c)
  {
    return switch (c)
    {
      case 's' -> x -> x == ' ' || x == '\t' || x == '\n' || x == '\r';
      case 'S' -> x -> !(x == ' ' || x == '\t' || x == '\n' || x == '\r');
      case 'i' -> XsdRegexGenerator::_isNameStartChar;
      case 'I' -> x -> !_isNameStartChar (x);
      case 'c' -> XsdRegexGenerator::_isNameChar;
      case 'C' -> x -> !_isNameChar (x);
      case 'd' -> x -> Character.getType (x) == Character.DECIMAL_DIGIT_NUMBER;
      case 'D' -> x -> Character.getType (x) != Character.DECIMAL_DIGIT_NUMBER;
      case 'w' -> {
        final IntPredicate aNonWord = _getCategory ("P").or (_getCategory ("Z")).or (_getCategory ("C"));
        yield aNonWord.negate ();
      }
      case 'W' -> _getCategory ("P").or (_getCategory ("Z")).or (_getCategory ("C"));
      case 'p', 'P' -> {
        if (_next () != '{')
          throw new IllegalArgumentException ("Expected '{' after \\" + Character.toString (c));
        final StringBuilder aName = new StringBuilder ();
        int n;
        while ((n = _next ()) != '}')
          aName.appendCodePoint (n);
        final IntPredicate aCategory = _getCategory (aName.toString ());
        yield c == 'p' ? aCategory : aCategory.negate ();
      }
      default -> null;
    };
  }

  /** A single character escape, after the backslash */
  private static int _getSingleCharEscape (final int c)
  {
    return switch (c)
    {
      case 'n' -> '\n';
      case 'r' -> '\r';
      case 't' -> '\t';
      default -> c;
    };
  }

  @NonNull
  private CharSet _parseCharClassExpr (final int nStart)
  {
    // After '['
    boolean bNegated = false;
    if (_hasMore () && _peek () == '^')
    {
      bNegated = true;
      _next ();
    }
    IntPredicate aUnion = x -> false;
    final ICommonsList <Integer> aHints = new CommonsArrayList <> ();
    IntPredicate aSubtract = null;
    boolean bFirst = true;
    while (true)
    {
      final int c = _next ();
      if (c == ']' && !bFirst)
        break;
      if (c == '-' && _hasMore () && _peek () == '[')
      {
        _next ();
        aSubtract = _parseCharClassExpr (m_nPos - 2).predicate ();
        if (_next () != ']')
          throw new IllegalArgumentException ("Expected ']' after a class subtraction");
        break;
      }
      bFirst = false;
      final int nFrom;
      if (c == '\\')
      {
        final int e = _next ();
        final IntPredicate aEscape = _parseClassEscape (e);
        if (aEscape != null)
        {
          aUnion = aUnion.or (aEscape);
          continue;
        }
        nFrom = _getSingleCharEscape (e);
      }
      else
        nFrom = c;

      // A range, unless the '-' is the last character or starts a subtraction
      if (_hasMore () && _peek () == '-' && m_nPos + 1 < m_aCps.length && m_aCps[m_nPos + 1] != ']' && m_aCps[m_nPos + 1] != '[')
      {
        _next ();
        int nTo = _next ();
        if (nTo == '\\')
          nTo = _getSingleCharEscape (_next ());
        final int nLow = nFrom;
        final int nHigh = nTo;
        aUnion = aUnion.or (x -> x >= nLow && x <= nHigh);
        aHints.add (Integer.valueOf (nLow));
        aHints.add (Integer.valueOf (nHigh));
      }
      else
      {
        final int nChar = nFrom;
        aUnion = aUnion.or (x -> x == nChar);
        aHints.add (Integer.valueOf (nChar));
      }
    }
    IntPredicate ret = bNegated ? aUnion.negate () : aUnion;
    if (aSubtract != null)
      ret = ret.and (aSubtract.negate ());
    final int [] aHintArray = new int [aHints.size ()];
    for (int i = 0; i < aHintArray.length; ++i)
      aHintArray[i] = aHints.get (i).intValue ();
    return new CharSet (_source (nStart), ret, aHintArray);
  }

  @NonNull
  private INode _parseAtom ()
  {
    final int nStart = m_nPos;
    final int c = _next ();
    switch (c)
    {
      case '(':
      {
        final INode aInner = _parseRegExp ();
        if (_next () != ')')
          throw new IllegalArgumentException ("Expected ')' in the pattern '" + m_sPattern + "'");
        return aInner;
      }
      case '[':
        return _parseCharClassExpr (nStart);
      case '.':
        return new CharSet (".", x -> x != '\n' && x != '\r', new int [0]);
      case '\\':
      {
        final int e = _next ();
        final IntPredicate aEscape = _parseClassEscape (e);
        if (aEscape != null)
          return new CharSet (_source (nStart), aEscape, new int [0]);
        final int nChar = _getSingleCharEscape (e);
        return new CharSet (_source (nStart), x -> x == nChar, new int [] { nChar });
      }
      default:
        return new CharSet (_source (nStart), x -> x == c, new int [] { c });
    }
  }

  private int _parseNumber ()
  {
    int ret = 0;
    boolean bAny = false;
    while (_hasMore () && _peek () >= '0' && _peek () <= '9')
    {
      ret = ret * 10 + (_next () - '0');
      bAny = true;
    }
    if (!bAny)
      throw new IllegalArgumentException ("Expected a number in a quantifier of the pattern '" + m_sPattern + "'");
    return ret;
  }

  @NonNull
  private INode _parsePiece ()
  {
    final int nStart = m_nPos;
    final INode aAtom = _parseAtom ();
    if (!_hasMore ())
      return aAtom;
    final int c = _peek ();
    final int nMin;
    final int nMax;
    switch (c)
    {
      case '?':
        _next ();
        nMin = 0;
        nMax = 1;
        break;
      case '*':
        _next ();
        nMin = 0;
        nMax = UNBOUNDED;
        break;
      case '+':
        _next ();
        nMin = 1;
        nMax = UNBOUNDED;
        break;
      case '{':
        _next ();
        nMin = _parseNumber ();
        if (_peek () == ',')
        {
          _next ();
          nMax = _peek () == '}' ? UNBOUNDED : _parseNumber ();
        }
        else
          nMax = nMin;
        if (_next () != '}')
          throw new IllegalArgumentException ("Expected '}' in the pattern '" + m_sPattern + "'");
        break;
      default:
        return aAtom;
    }
    return new Repetition (_source (nStart), aAtom, nMin, nMax);
  }

  @NonNull
  private INode _parseBranch ()
  {
    final int nStart = m_nPos;
    final ICommonsList <INode> aItems = new CommonsArrayList <> ();
    while (_hasMore () && _peek () != '|' && _peek () != ')')
      aItems.add (_parsePiece ());
    return aItems.size () == 1 ? aItems.getFirstOrNull () : new Sequence (_source (nStart), aItems);
  }

  @NonNull
  private INode _parseRegExp ()
  {
    final int nStart = m_nPos;
    final ICommonsList <INode> aBranches = new CommonsArrayList <> ();
    aBranches.add (_parseBranch ());
    while (_hasMore () && _peek () == '|')
    {
      _next ();
      aBranches.add (_parseBranch ());
    }
    return aBranches.size () == 1 ? aBranches.getFirstOrNull () : new Alternative (_source (nStart), aBranches);
  }

  /**
   * Parse a pattern.
   *
   * @param sPattern
   *        The XSD regular expression. Should be valid.
   * @param aRandom
   *        The random generator for typical strings. May not be <code>null</code>.
   * @return The generator. Never <code>null</code>.
   * @throws IllegalArgumentException
   *         if the pattern cannot be parsed
   */
  @NonNull
  static XsdRegexGenerator parse (@NonNull final String sPattern, @NonNull final Random aRandom)
  {
    final XsdRegexGenerator ret = new XsdRegexGenerator (sPattern, aRandom);
    ret.m_aRoot = ret._parseRegExp ();
    if (ret._hasMore ())
      throw new IllegalArgumentException ("Unexpected '" + Character.toString (ret._peek ()) + "' in the pattern '" + sPattern + "'");
    return ret;
  }

  /** @return The parsed expression. Never <code>null</code>. */
  @NonNull
  INode getRoot ()
  {
    return m_aRoot;
  }

  private static boolean _containsRecursive (@NonNull final INode aNode, @NonNull final INode aTarget)
  {
    if (aNode == aTarget)
      return true;
    return switch (aNode)
    {
      case final Sequence aSeq -> aSeq.items ().containsAny (x -> _containsRecursive (x, aTarget));
      case final Alternative aAlt -> aAlt.branches ().containsAny (x -> _containsRecursive (x, aTarget));
      case final Repetition aRep -> _containsRecursive (aRep.node (), aTarget);
      case final CharSet aSet -> false;
    };
  }

  private static int _getMinLengthRecursive (@NonNull final INode aNode)
  {
    return switch (aNode)
    {
      case final Sequence aSeq -> {
        int n = 0;
        for (final INode aItem : aSeq.items ())
          n += _getMinLengthRecursive (aItem);
        yield n;
      }
      case final Alternative aAlt -> {
        int n = Integer.MAX_VALUE;
        for (final INode aBranch : aAlt.branches ())
          n = Math.min (n, _getMinLengthRecursive (aBranch));
        yield n;
      }
      case final Repetition aRep -> aRep.min () * _getMinLengthRecursive (aRep.node ());
      case final CharSet aSet -> 1;
    };
  }

  /**
   * @return A member of the set, or -1 if none was found among the hints and probes.
   */
  private int _getMember (@NonNull final CharSet aSet, @NonNull final EMode eMode)
  {
    final ICommonsList <Integer> aMembers = new CommonsArrayList <> ();
    for (final int c : aSet.hints ())
      if (_isXmlChar (c) && aSet.predicate ().test (c))
        aMembers.add (Integer.valueOf (c));
    for (final int c : PROBES)
      if (aSet.predicate ().test (c))
        aMembers.add (Integer.valueOf (c));
    if (aMembers.isEmpty ())
      return -1;
    if (eMode == EMode.TYPICAL)
      return aMembers.get (m_aRandom.nextInt (aMembers.size ())).intValue ();
    return aMembers.getFirstOrNull ().intValue ();
  }

  /** @return A character outside the set, or -1 if none was found among the probes. */
  private static int _getNonMember (@NonNull final CharSet aSet)
  {
    for (final int c : PROBES)
      if (!aSet.predicate ().test (c))
        return c;
    return -1;
  }

  /**
   * @return <code>false</code> if no character could be found for a set.
   */
  private boolean _generateRecursive (@NonNull final INode aNode,
                                      @NonNull final EMode eMode,
                                      @Nullable final Edit aEdit,
                                      @NonNull final StringBuilder aSB)
  {
    switch (aNode)
    {
      case final Sequence aSeq:
        for (final INode aItem : aSeq.items ())
          if (!_generateRecursive (aItem, eMode, aEdit, aSB))
            return false;
        return true;
      case final Alternative aAlt:
      {
        INode aChosen = null;
        if (aEdit != null)
          aChosen = aAlt.branches ().findFirst (x -> _containsRecursive (x, aEdit.node ()));
        if (aChosen == null)
          aChosen = switch (eMode)
          {
            case SHORTEST -> {
              INode aShortest = aAlt.branches ().getFirstOrNull ();
              for (final INode aBranch : aAlt.branches ())
                if (_getMinLengthRecursive (aBranch) < _getMinLengthRecursive (aShortest))
                  aShortest = aBranch;
              yield aShortest;
            }
            case TYPICAL -> aAlt.branches ().get (m_aRandom.nextInt (aAlt.branches ().size ()));
            case LONGEST -> aAlt.branches ().getFirstOrNull ();
          };
        return _generateRecursive (aChosen, eMode, aEdit, aSB);
      }
      case final Repetition aRep:
      {
        final boolean bEditHere = aEdit != null && aEdit.node () == aRep;
        final boolean bEditInside = aEdit != null && !bEditHere && _containsRecursive (aRep.node (), aEdit.node ());
        int nCount;
        if (bEditHere && aEdit.kind () == EEditKind.FEWER)
          nCount = aRep.min () - 1;
        else
          if (bEditHere && aEdit.kind () == EEditKind.MORE)
            nCount = aRep.max () + 1;
          else
            nCount = switch (eMode)
            {
              case SHORTEST -> aRep.min ();
              case TYPICAL -> {
                final int nRange = aRep.max () == UNBOUNDED ? MAX_TYPICAL_EXTRA
                                                            : Math.min (aRep.max () - aRep.min (), MAX_TYPICAL_EXTRA);
                yield aRep.min () + m_aRandom.nextInt (nRange + 1);
              }
              case LONGEST -> aRep.max () == UNBOUNDED || aRep.max () - aRep.min () > MAX_EXTRA_REPETITIONS ? aRep.min () +
                                                                                                             MAX_EXTRA_REPETITIONS
                                                                                                           : aRep.max ();
            };
        // An edit inside must appear at least once
        if (bEditInside && nCount == 0)
          nCount = 1;
        for (int i = 0; i < nCount; ++i)
          if (!_generateRecursive (aRep.node (), eMode, aEdit, aSB))
            return false;
        return true;
      }
      case final CharSet aSet:
      {
        final int c = aEdit != null && aEdit.node () == aSet && aEdit.kind () == EEditKind.OUTSIDE ? _getNonMember (aSet)
                                                                                                  : _getMember (aSet,
                                                                                                                eMode);
        if (c < 0)
          return false;
        aSB.appendCodePoint (c);
        return true;
      }
    }
  }

  /**
   * Generate a string.
   *
   * @param eMode
   *        The length mode. May not be <code>null</code>.
   * @param aEdit
   *        The change that should make the string not match, <code>null</code> for a matching
   *        string.
   * @return The string, or <code>null</code> if no character could be found for a set.
   */
  @Nullable
  String generate (@NonNull final EMode eMode, @Nullable final Edit aEdit)
  {
    final StringBuilder aSB = new StringBuilder ();
    return _generateRecursive (m_aRoot, eMode, aEdit, aSB) ? aSB.toString () : null;
  }

  private static void _collectEditsRecursive (@NonNull final INode aNode, @NonNull final ICommonsList <Edit> aTarget)
  {
    switch (aNode)
    {
      case final Sequence aSeq -> aSeq.items ().forEach (x -> _collectEditsRecursive (x, aTarget));
      case final Alternative aAlt -> aAlt.branches ().forEach (x -> _collectEditsRecursive (x, aTarget));
      case final Repetition aRep -> {
        if (aRep.min () > 0)
          aTarget.add (new Edit (aRep, EEditKind.FEWER));
        if (aRep.max () != UNBOUNDED)
          aTarget.add (new Edit (aRep, EEditKind.MORE));
        _collectEditsRecursive (aRep.node (), aTarget);
      }
      case final CharSet aSet -> aTarget.add (new Edit (aSet, EEditKind.OUTSIDE));
    }
  }

  /**
   * @return All changes that may make a string not match, in pattern order. Never
   *         <code>null</code>.
   */
  @NonNull
  ICommonsList <Edit> getAllEdits ()
  {
    final ICommonsList <Edit> ret = new CommonsArrayList <> ();
    _collectEditsRecursive (m_aRoot, ret);
    return ret;
  }
}
