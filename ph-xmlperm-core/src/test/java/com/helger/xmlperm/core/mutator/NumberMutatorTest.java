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

import static com.helger.xmlperm.core.XmlPermTestHelper.assertResults;
import static com.helger.xmlperm.core.XmlPermTestHelper.assertSingleError;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.core.XmlPermTestHelper;

/**
 * Test class for class {@link NumberMutator}.
 *
 * @author Philip Helger
 */
public final class NumberMutatorTest
{
  private static final String PREFIX = "<r><a>";
  private static final String SUFFIX = "</a></r>";

  /**
   * Generate the variants of a declaration on <code>&lt;a&gt;</code> and return the new text
   * contents.
   */
  @NonNull
  private static ICommonsList <String> _values (@NonNull final String sParams, @NonNull final String sContent)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final String s : XmlPermTestHelper.generate ("<r><?xmute mutator=\"number\" " + sParams + "?><a>" + sContent + "</a></r>"))
      if (s.equals ("<r><a/></r>"))
        ret.add ("");
      else
      {
        assertEquals (s, PREFIX, s.substring (0, PREFIX.length ()));
        assertEquals (s, SUFFIX, s.substring (s.length () - SUFFIX.length ()));
        ret.add (s.substring (PREFIX.length (), s.length () - SUFFIX.length ()));
      }
    return ret;
  }

  private static void _assertValues (@NonNull final String sParams,
                                     @NonNull final String sContent,
                                     @NonNull final String... aExpected)
  {
    assertEquals (new CommonsArrayList <> (aExpected), _values (sParams, sContent));
  }

  @Test
  public void testBoundary ()
  {
    // Unit from fraction-digits
    _assertValues ("mode=\"boundary\" min-inclusive=\"0\" max-exclusive=\"100\" fraction-digits=\"2\"",
                   "5",
                   "0",
                   "-0.01",
                   "100",
                   "99.99");
    // Unit from the scale of the limit
    _assertValues ("mode=\"boundary\" min-exclusive=\"1.5\" max-inclusive=\"+20\"", "5", "1.5", "1.6", "20", "21");
    // The current value is not needed
    _assertValues ("mode=\"boundary\" max-inclusive=\"9\" type=\"integer\"", "abc", "9", "10");
    // Special values of double
    _assertValues ("mode=\"boundary\" min-exclusive=\"0\" type=\"double\"", "5", "0", "1", "-INF", "NaN");
    _assertValues ("mode=\"boundary\" max-inclusive=\"1E3\" type=\"double\"", "5", "1000", "1001", "INF", "NaN");
  }

  @Test
  public void testPrecision ()
  {
    _assertValues ("mode=\"precision\" fraction-digits=\"2\" total-digits=\"5\"",
                   "12.5",
                   "12.01",
                   "12.001",
                   "111.11",
                   "1111.11");
    _assertValues ("mode=\"precision\" fraction-digits=\"0\"", "-3.7", "-3", "-3.1");
    _assertValues ("mode=\"precision\" total-digits=\"3\"", "-3", "-111", "-1111");
    _assertValues ("mode=\"precision\" total-digits=\"2\" fraction-digits=\"2\"", "0.5", "0.01", "0.001", "0.11", "10.11");
    // No fraction variants for integers
    _assertValues ("mode=\"precision\" total-digits=\"3\" type=\"integer\"", "7", "111", "1111");
  }

  @Test
  public void testLexical ()
  {
    _assertValues ("mode=\"lexical\"", "12.5", "0012.5", "+12.5", "12.500");
    _assertValues ("mode=\"lexical\"", "0", "000", "+0", "-0", "0.00", "0.");
    _assertValues ("mode=\"lexical\"", "-0.25", "-000.25", "-0.2500", "-.25");
    _assertValues ("mode=\"lexical\" type=\"double\"",
                   "-0.25",
                   "-000.25",
                   "-0.2500",
                   "-.25",
                   "-2.5E-1",
                   "-25e-2");
    _assertValues ("mode=\"lexical\" type=\"double\"", "1200", "001200", "+1200", "1200.00", "1200.", "1.2E3", "12e2");
    _assertValues ("mode=\"lexical\" type=\"integer\"", "42", "0042", "+42");
    // Surrounding whitespace is ignored when parsing
    _assertValues ("mode=\"lexical\" type=\"integer\"", " 7 ", "007", "+7");
  }

  @Test
  public void testInvalid ()
  {
    final String [] aCommon = { "1,5",
                                "1,000",
                                "1 000",
                                "+-1",
                                "1+",
                                "1a",
                                "0x1A",
                                "١٢٣",
                                "１２３",
                                "" };
    final ICommonsList <String> aDecimal = new CommonsArrayList <> (aCommon);
    aDecimal.addAll ("1E3", "INF", "NaN");
    assertEquals (aDecimal, _values ("mode=\"invalid\"", "5"));

    // The current value is not needed
    final ICommonsList <String> aInteger = aDecimal.getClone ();
    aInteger.add ("1.0");
    assertEquals (aInteger, _values ("mode=\"invalid\" type=\"integer\"", "abc"));

    final ICommonsList <String> aDouble = new CommonsArrayList <> (aCommon);
    aDouble.addAll ("1E", "inf", "Infinity", "nan");
    assertEquals (aDouble, _values ("mode=\"invalid\" type=\"double\"", "5"));
  }

  @Test
  public void testRelative ()
  {
    _assertValues ("mode=\"relative\"", "12.50", "13.50", "11.50", "125.00", "-12.50", "0.00");
    // Values equal to the current value or an earlier variant are skipped
    _assertValues ("mode=\"relative\"", "0", "1", "-1");
    assertResults ("<r><?xmute mutator=\"number\" mode=\"relative\" attribute=\"c\"?><a c=\"1\"/></r>",
                   "<r><a c=\"2\"/></r>",
                   "<r><a c=\"0\"/></r>",
                   "<r><a c=\"10\"/></r>",
                   "<r><a c=\"-1\"/></r>");
  }

  @Test
  public void testDefaultModes ()
  {
    // Without limits and digits: lexical (4), invalid (13) and relative (5)
    final ICommonsList <String> aValues = _values ("", "5");
    assertEquals (aValues.toString (), 22, aValues.size ());
    assertEquals (new CommonsArrayList <> ("005", "+5", "5.00", "5."), aValues.subList (0, 4));
    assertEquals (new CommonsArrayList <> ("6", "4", "50", "-5", "0"), aValues.subList (17, 22));

    // With limits and digits all five modes are used
    assertEquals ("0", _values ("min-inclusive=\"0\" total-digits=\"3\"", "5").getFirstOrNull ());
  }

  @Test
  public void testSchemaTypeInfo ()
  {
    // Only the element at [0, 1] has a type: xs:int with a lower bound
    final XmlPermSettings aSettings = new XmlPermSettings ().setSchemaTypeSource ( (sDoc,
                                                                                    aWarn) -> (aPath,
                                                                                               aAttr) -> aPath.equals (List.of (Integer.valueOf (0),
                                                                                                                                Integer.valueOf (1))) &&
                                                                                                         aAttr == null ? new SchemaTypeInfo ("int",
                                                                                                                                             "anonymous",
                                                                                                                                             "1",
                                                                                                                                             "2147483647",
                                                                                                                                             null,
                                                                                                                                             null,
                                                                                                                                             null,
                                                                                                                                             Integer.valueOf (0),
                                                                                                                                             new CommonsArrayList <> (),
                                                                                                                                             null,
                                                                                                                                             new CommonsArrayList <> (),
                                                                                                                                             SchemaTypeInfo.VARIETY_ATOMIC,
                                                                                                                                             null,
                                                                                                                                             null,
                                                                                                                                             null)
                                                                                                                       : null);
    // A text node target uses the type of its parent element
    assertEquals (new CommonsArrayList <> ("<r><b/><a>1</a></r>",
                                           "<r><b/><a>0</a></r>",
                                           "<r><b/><a>2147483647</a></r>",
                                           "<r><b/><a>2147483648</a></r>"),
                  XmlPermTestHelper.generate ("<r><?xmute mutator=\"number\" mode=\"boundary\" xpath=\"a/text()\"?><b/><a>5</a></r>",
                                              aSettings));
    // The type is integer, so the integer specific invalid value is created
    assertTrue (XmlPermTestHelper.generate ("<r><b/><?xmute mutator=\"number\" mode=\"invalid\"?><a>5</a></r>", aSettings)
                                 .contains ("<r><b/><a>1.0</a></r>"));
    // No type for other nodes
    assertEquals (1,
                  XmlPermTestHelper.analyze ("<r><?xmute mutator=\"number\" mode=\"boundary\"?><b>1</b><a>5</a></r>",
                                             aSettings)
                                   .getErrorList ()
                                   .getErrorCount ());
  }

  @Test
  public void testErrors ()
  {
    assertSingleError ("<r><?xmute mutator=\"number\"?><a>abc</a></r>", "is not a finite decimal number");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"integer\"?><a>1.5</a></r>",
                       "is not a finite integer number");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"double\"?><a>INF</a></r>",
                       "is not a finite double number");
    assertSingleError ("<r><?xmute mutator=\"number\" mode=\"boundary\"?><a>1</a></r>",
                       "The mode 'boundary' requires");
    assertSingleError ("<r><?xmute mutator=\"number\" mode=\"precision\"?><a>1</a></r>",
                       "The mode 'precision' requires");
    assertSingleError ("<r><?xmute mutator=\"number\" mode=\"other\"?><a>1</a></r>", "Invalid value 'other'");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"float\"?><a>1</a></r>", "Invalid value 'float'");
    assertSingleError ("<r><?xmute mutator=\"number\" min-inclusive=\"abc\"?><a>1</a></r>",
                       "A finite decimal number is required");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"integer\" max-inclusive=\"1.5\"?><a>1</a></r>",
                       "A finite integer number is required");
    assertSingleError ("<r><?xmute mutator=\"number\" min-inclusive=\"5\" max-exclusive=\"4\"?><a>1</a></r>",
                       "The value of 'min-inclusive' is larger than the value of 'max-exclusive'");
    assertSingleError ("<r><?xmute mutator=\"number\" min-inclusive=\"1\" min-exclusive=\"0\"?><a>1</a></r>",
                       "Only one inclusive or exclusive limit per side");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"double\" total-digits=\"3\"?><a>1</a></r>",
                       "cannot be used with the type 'double'");
    assertSingleError ("<r><?xmute mutator=\"number\" type=\"integer\" fraction-digits=\"1\"?><a>1</a></r>",
                       "only allows the value 0");
    assertSingleError ("<r><?xmute mutator=\"number\" total-digits=\"2\" fraction-digits=\"3\"?><a>1</a></r>",
                       "The value of 'fraction-digits' is larger than the value of 'total-digits'");
    assertSingleError ("<r><?xmute mutator=\"number\" total-digits=\"0\"?><a>1</a></r>", "An integer >= 1 is required");
  }
}
