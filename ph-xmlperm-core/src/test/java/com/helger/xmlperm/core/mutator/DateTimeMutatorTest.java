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

import static com.helger.xmlperm.core.XMLPermTestHelper.assertSingleError;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.core.XMLPermSettings;
import com.helger.xmlperm.core.XMLPermTestHelper;

/**
 * Test class for class {@link DateTimeMutator}.
 *
 * @author Philip Helger
 */
public final class DateTimeMutatorTest
{
  private static final String PREFIX = "<r><a>";
  private static final String SUFFIX = "</a></r>";

  @NonNull
  private static ICommonsList <String> _values (@NonNull final String sParams, @NonNull final String sContent)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final String s : XMLPermTestHelper.generate ("<r><?xmute mutator=\"datetime\" " + sParams + "?><a>" + sContent + "</a></r>"))
      ret.add (s.equals ("<r><a/></r>") ? "" : s.substring (PREFIX.length (), s.length () - SUFFIX.length ()));
    return ret;
  }

  @NonNull
  private static ICommonsList <Boolean> _knownInvalid (@NonNull final String sParams, @NonNull final String sContent)
  {
    return XMLPermTestHelper.analyze ("<r><?xmute mutator=\"datetime\" " + sParams + "?><a>" + sContent + "</a></r>",
                                      new XMLPermSettings ())
                            .getAllDeclarations ()
                            .getFirstOrNull ()
                            .getAllTargets ()
                            .getFirstOrNull ()
                            .getAllVariants ()
                            .getAllMapped (IMutationVariant::isKnownInvalid)
                            .getAllMapped (Boolean::valueOf);
  }

  @Test
  public void testBoundary ()
  {
    assertEquals (new CommonsArrayList <> ("2024-01-01", "2023-12-31", "2025-01-01", "2024-12-31"),
                  _values ("mode=\"boundary\" min-inclusive=\"2024-01-01\" max-exclusive=\"2025-01-01\"", "2024-06-01"));
    assertEquals ("[false, true, true, false]",
                  _knownInvalid ("mode=\"boundary\" min-inclusive=\"2024-01-01\" max-exclusive=\"2025-01-01\"", "2024-06-01").toString ());
    // One second for dateTime, the timezone of the limit is kept
    assertEquals (new CommonsArrayList <> ("2024-01-01T12:00:00Z", "2024-01-01T12:00:01Z"),
                  _values ("mode=\"boundary\" max-inclusive=\"2024-01-01T12:00:00Z\"", "2024-01-01T10:00:00Z"));
    // A time would leave its day: no value beyond 23:59:59
    assertEquals (new CommonsArrayList <> ("23:59:59"), _values ("mode=\"boundary\" max-inclusive=\"23:59:59\"", "12:00:00"));
    // Years and months
    assertEquals (new CommonsArrayList <> ("2000", "1999"), _values ("mode=\"boundary\" min-inclusive=\"2000\" type=\"gYear\"", "2010"));
    assertEquals (new CommonsArrayList <> ("2024-12", "2025-01"),
                  _values ("mode=\"boundary\" max-inclusive=\"2024-12\" type=\"gYearMonth\"", "2024-01"));
  }

  @Test
  public void testLexical ()
  {
    assertEquals (new CommonsArrayList <> ("2024-03-01T00:00:00+00:00",
                                           "2024-03-01T00:00:00.0Z",
                                           "2024-03-01T00:00:00.000Z",
                                           "2024-02-29T24:00:00Z"),
                  _values ("mode=\"lexical\"", "2024-03-01T00:00:00Z"));
    // Fractional seconds get trailing zeros
    assertEquals (new CommonsArrayList <> ("12:00:00.5+00:00", "12:00:00.500Z"), _values ("mode=\"lexical\" type=\"time\"", "12:00:00.5Z"));
  }

  @Test
  public void testTimezone ()
  {
    assertEquals (new CommonsArrayList <> ("2024-01-01Z", "2024-01-01+01:00", "2024-01-01-05:00", "2024-01-01+14:00", "2024-01-01-14:00"),
                  _values ("mode=\"timezone\"", "2024-01-01"));
    assertEquals (new CommonsArrayList <> ("2024-01-01T12:00:00"), _values ("mode=\"timezone\"", "2024-01-01T12:00:00+02:00"));
    // explicitTimezone decides what is known invalid
    assertEquals ("[false, false, false, false, false]", _knownInvalid ("mode=\"timezone\"", "12:00:00").toString ());
    assertEquals ("[true, true, true, true, true]",
                  _knownInvalid ("mode=\"timezone\" explicit-timezone=\"prohibited\"", "12:00:00").toString ());
    assertEquals ("[true]", _knownInvalid ("mode=\"timezone\" explicit-timezone=\"required\"", "12:00:00Z").toString ());
    assertSingleError ("<r><?xmute mutator=\"datetime\" explicit-timezone=\"never\"?><a>2024-01-01</a></r>",
                       "Invalid value 'never' of key 'explicit-timezone'");
  }

  @Test
  public void testRelative ()
  {
    // plus one day, minus one day, plus one month (clamped), plus one year, end of month (= current, skipped), leap day
    assertEquals (new CommonsArrayList <> ("2023-02-01", "2023-01-30", "2023-02-28", "2024-01-31", "2024-02-29"),
                  _values ("mode=\"relative\"", "2023-01-31"));
    // A time wraps around midnight; midnight and the last second are equal to earlier values or the current one
    assertEquals (new CommonsArrayList <> ("00:00:00+01:00", "23:59:58+01:00"), _values ("mode=\"relative\" type=\"time\"", "23:59:59+01:00"));
  }

  @Test
  public void testInvalid ()
  {
    // Type guessed: nothing known; stated: all known invalid
    assertEquals (16, _values ("mode=\"invalid\"", "2024-01-01").size ());
    assertTrue (_knownInvalid ("mode=\"invalid\"", "2024-01-01").containsOnly (Boolean.FALSE::equals));
    final ICommonsList <Boolean> aStated = _knownInvalid ("mode=\"invalid\" type=\"date\"", "x");
    assertEquals (16, aStated.size ());
    assertTrue (aStated.containsOnly (Boolean.TRUE::equals));
  }

  @Test
  public void testErrors ()
  {
    assertSingleError ("<r><?xmute mutator=\"datetime\"?><a>abc</a></r>", "the type cannot be guessed");
    assertSingleError ("<r><?xmute mutator=\"datetime\" type=\"week\"?><a>x</a></r>", "Invalid value 'week'");
    assertSingleError ("<r><?xmute mutator=\"datetime\" type=\"date\"?><a>abc</a></r>", "is not a computable date");
    assertSingleError ("<r><?xmute mutator=\"datetime\" type=\"date\" min-inclusive=\"2024-02-30\"?><a>2024-01-01</a></r>",
                       "A computable date is required");
    assertSingleError ("<r><?xmute mutator=\"datetime\" mode=\"boundary\"?><a>2024-01-01</a></r>", "requires a limit");
  }
}
