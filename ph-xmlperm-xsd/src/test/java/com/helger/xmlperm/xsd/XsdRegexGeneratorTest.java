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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdPatternMatcher;

/**
 * Test class for class {@link XsdRegexGenerator}.
 *
 * @author Philip Helger
 */
public final class XsdRegexGeneratorTest
{
  @NonNull
  private static XsdRegexGenerator _gen (@NonNull final String sPattern)
  {
    return XsdRegexGenerator.parse (sPattern, new Random (0));
  }

  @NonNull
  private static ICommonsList <String> _violations (@NonNull final String sPattern)
  {
    final XsdRegexGenerator aGen = _gen (sPattern);
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final XsdRegexGenerator.Edit aEdit : aGen.getAllEdits ())
      ret.add (aGen.generate (XsdRegexGenerator.EMode.SHORTEST, aEdit));
    return ret;
  }

  @Test
  public void testBasic ()
  {
    final XsdRegexGenerator aGen = _gen ("[A-Z]{2}[0-9]+");
    assertEquals ("AA0", aGen.generate (XsdRegexGenerator.EMode.SHORTEST, null));
    // + is unbounded: minimum plus 10
    assertEquals ("AA00000000000", aGen.generate (XsdRegexGenerator.EMode.LONGEST, null));
    // Too few and too many of {2}, a lower case letter, no digit, a letter instead of a digit
    assertEquals (new CommonsArrayList <> ("A0", "AAA0", "aa0", "AA", "AAa"), _violations ("[A-Z]{2}[0-9]+"));
  }

  @Test
  public void testConstructs ()
  {
    assertEquals ("ab", _gen ("(ab|c)").generate (XsdRegexGenerator.EMode.LONGEST, null));
    assertEquals ("c", _gen ("(ab|c)").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    assertEquals ("", _gen ("a?").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    assertEquals ("aaa", _gen ("a{1,3}").generate (XsdRegexGenerator.EMode.LONGEST, null));
    // Escapes and class subtraction
    assertEquals ("a.b", _gen ("a\\.b").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    // The range ends are tried first: "a" is subtracted, "z" is not
    assertEquals ("z", _gen ("[a-z-[aeiou]]").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    // The first digit among the probes
    assertEquals ("0", _gen ("\\d").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    assertEquals ("-", _gen ("[-a]").generate (XsdRegexGenerator.EMode.SHORTEST, null));
    // The first probe outside the negated class
    assertEquals ("z", _gen ("[^a-wA-Z0-9]").generate (XsdRegexGenerator.EMode.SHORTEST, null));
  }

  @Test
  public void testAgainstMatcher ()
  {
    // Matching strings match, violations of an e-invoice like set of patterns do not
    for (final String sPattern : new String [] { "[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}",
                                                 "\\d{4}-\\d{2}-\\d{2}",
                                                 "[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}",
                                                 "(EUR|USD|GBP)",
                                                 "\\i\\c*",
                                                 "[\\p{Lu}][\\p{Ll}]*" })
    {
      final XsdPatternMatcher aMatcher = XsdPatternMatcher.compile (sPattern, EXsdVersion.V10);
      final XsdRegexGenerator aGen = _gen (sPattern);
      for (final XsdRegexGenerator.EMode eMode : XsdRegexGenerator.EMode.values ())
      {
        final String sValue = aGen.generate (eMode, null);
        assertNotNull (sPattern, sValue);
        assertTrue (sPattern + " / " + eMode + ": " + sValue, aMatcher.matches (sValue));
      }
      int nViolations = 0;
      for (final XsdRegexGenerator.Edit aEdit : aGen.getAllEdits ())
      {
        final String sValue = aGen.generate (XsdRegexGenerator.EMode.SHORTEST, aEdit);
        if (sValue != null && !aMatcher.matches (sValue))
          nViolations++;
      }
      assertTrue (sPattern, nViolations > 0);
    }
  }

  @Test (expected = IllegalArgumentException.class)
  public void testUnparsable ()
  {
    _gen ("(ab");
  }

  @Test
  public void testNoMemberFound ()
  {
    // No probe or hint is in the Cyrillic Supplement block
    assertNull (_gen ("\\p{IsCyrillicSupplement}").generate (XsdRegexGenerator.EMode.SHORTEST, null));
  }
}
