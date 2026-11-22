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
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.core.XmlPermTestHelper;

/**
 * Test class for the character data mutators.
 *
 * @author Philip Helger
 */
public final class CharacterDataMutatorsTest
{
  @NonNull
  private static ICommonsList <Boolean> _getKnownInvalid (@NonNull final String sXml, @NonNull final XmlPermSettings aSettings)
  {
    return XmlPermTestHelper.analyze (sXml, aSettings)
                            .getAllDeclarations ()
                            .getFirstOrNull ()
                            .getAllTargets ()
                            .getFirstOrNull ()
                            .getAllVariants ()
                            .getAllMapped (IMutationVariant::isKnownInvalid)
                            .getAllMapped (Boolean::valueOf);
  }

  @Test
  public void testValues ()
  {
    assertResults ("<r><?xmute mutator=\"values\" values=\"A, B ,C\"?><a>x</a></r>",
                   "<r><a>A</a></r>",
                   "<r><a>B</a></r>",
                   "<r><a>C</a></r>");
    assertResults ("<r><?xmute mutator=\"values\" values=\"A|B,C\" separator=\"|\"?><a>x</a></r>",
                   "<r><a>A</a></r>",
                   "<r><a>B,C</a></r>");
    assertResults ("<r><?xmute mutator=\"values\" values=\" A,B\" trim=\"false\"?><a>x</a></r>",
                   "<r><a> A</a></r>",
                   "<r><a>B</a></r>");
    // Repeated key
    assertResults ("<r><?xmute mutator=\"values\" values=\"A\" values=\"B\"?><a/></r>",
                   "<r><a>A</a></r>",
                   "<r><a>B</a></r>");
    // Alias and attribute target
    assertResults ("<r><?xmute mutator=\"code\" attribute=\"c\" values=\"1,2\"?><a c=\"0\"/></r>",
                   "<r><a c=\"1\"/></r>",
                   "<r><a c=\"2\"/></r>");
    // Special characters are escaped
    assertResults ("<r><?xmute mutator=\"text\" values=\"<&>\"?><a>x</a></r>", "<r><a>&lt;&amp;&gt;</a></r>");
    // A CDATA content stays CDATA
    assertResults ("<r><?xmute mutator=\"values\" values=\"A\"?><a><![CDATA[x]]></a></r>",
                   "<r><a><![CDATA[A]]></a></r>");
    // Comments inside the element are kept, the text goes to the position of the first text node
    assertResults ("<r><?xmute mutator=\"values\" values=\"Z\"?><a>x<!--c-->y</a></r>", "<r><a>Z<!--c--></a></r>");
    // Comment target
    assertResults ("<r><?xmute mutator=\"values\" values=\"new\" node=\"comment\"?><!--old--></r>",
                   "<r><!--new--></r>");
    // Text node target in mixed content
    assertResults ("<r><p>A<?xmute mutator=\"values\" values=\"Z\" node=\"text\"?>B<b/>C</p></r>",
                   "<r><p>AZ<b/>C</p></r>");

    assertSingleError ("<r><?xmute mutator=\"values\" values=\"A\"?><a><b/></a></r>", "has child elements");
    assertSingleError ("<r><?xmute mutator=\"values\" values=\"a--b\" node=\"comment\"?><!--x--></r>",
                       "may not contain '--'");
    assertSingleError ("<r><?xmute mutator=\"values\"?><a/></r>", "requires the key 'values'");
    assertSingleError ("<r><?xmute mutator=\"values\" values=\",\"?><a/></r>", "contains no value");
  }

  @Test
  public void testWhitespace ()
  {
    assertResults ("<r><?xmute mutator=\"whitespace\"?><a>x</a></r>",
                   "<r><a> \t\n \tx</a></r>",
                   "<r><a>x \t\n \t</a></r>",
                   "<r><a> \t\n \t</a></r>");
    assertResults ("<r><?xmute mutator=\"whitespace\" position=\"suffix\" list=\"tab\" length=\"2\" attribute=\"c\"?><a c=\"v\"/></r>",
                   "<r><a c=\"v&#9;&#9;\"/></r>");
    assertResults ("<r><?xmute mutator=\"whitespace\" position=\"replace, prefix\" list=\"space\" length=\"1\"?><a>x</a></r>",
                   "<r><a> </a></r>",
                   "<r><a> x</a></r>");
    assertSingleError ("<r><?xmute mutator=\"whitespace\" position=\"middle\"?><a>x</a></r>", "Invalid value 'middle'");
    assertSingleError ("<r><?xmute mutator=\"whitespace\" length=\"0\"?><a>x</a></r>", "An integer >= 1 is required");
  }

  @Test
  public void testLength ()
  {
    ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"length\" lengths=\"0,3\"?><a>x</a></r>");
    assertEquals (2, aResults.size ());
    assertEquals ("<r><a/></r>", aResults.get (0));
    assertTrue (aResults.get (1), aResults.get (1).matches ("<r><a>[A-Za-z0-9]{3}</a></r>"));

    aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"length\" min-length=\"2\" max-length=\"4\" charset=\"numeric\"?><a>x</a></r>");
    assertEquals (4, aResults.size ());
    assertTrue (aResults.get (0), aResults.get (0).matches ("<r><a>[0-9]{1}</a></r>"));
    assertTrue (aResults.get (1), aResults.get (1).matches ("<r><a>[0-9]{2}</a></r>"));
    assertTrue (aResults.get (2), aResults.get (2).matches ("<r><a>[0-9]{4}</a></r>"));
    assertTrue (aResults.get (3), aResults.get (3).matches ("<r><a>[0-9]{5}</a></r>"));

    // Minimum 0 creates no -1, duplicates are removed
    aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"length\" min-length=\"0\" lengths=\"0\" charset=\"alpha\" attribute=\"c\"?><a c=\"v\"/></r>");
    assertEquals (1, aResults.size ());
    assertEquals ("<r><a c=\"\"/></r>", aResults.get (0));

    // Reproducible with the same seed, different with another seed
    final String sXML = "<r><?xmute mutator=\"length\" lengths=\"20\"?><a>x</a></r>";
    assertEquals (XmlPermTestHelper.generate (sXML), XmlPermTestHelper.generate (sXML));
    assertNotEquals (XmlPermTestHelper.generate (sXML),
                     XmlPermTestHelper.generate (sXML, new XmlPermSettings ().setSeed (4711)));

    assertSingleError ("<r><?xmute mutator=\"length\"?><a>x</a></r>", "At least one of the keys");
    assertSingleError ("<r><?xmute mutator=\"length\" min-length=\"5\" max-length=\"4\"?><a>x</a></r>",
                       "is larger than");
  }

  @Test
  public void testRegex ()
  {
    // First match only, all matches, groups, one variant per expression
    assertResults ("<r><?xmute mutator=\"regex\" expression=\"/[0-9]+/X/\" expression=\"/[0-9]+/X/g\"?><a>a1b22c</a></r>",
                   "<r><a>aXb22c</a></r>",
                   "<r><a>aXbXc</a></r>");
    assertResults ("<r><?xmute mutator=\"regex\" expression=\"#(\\w+)-(\\w+)#$2-$1#\"?><a>ab-cd</a></r>",
                   "<r><a>cd-ab</a></r>");
    // Escaped delimiter, ignore case, attribute target
    assertResults ("<r><?xmute mutator=\"regex\" expression=\"/a\\/b/X/i\" attribute=\"c\"?><a c=\"A/B\"/></r>",
                   "<r><a c=\"X\"/></r>");
    // Other regex escapes stay as they are
    assertResults ("<r><?xmute mutator=\"regex\" expression=\"|\\.|,|g\"?><a>1.000.5</a></r>",
                   "<r><a>1,000,5</a></r>");
    // No match: no variant, but a warning
    final ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"regex\" expression=\"/z/X/\" expression=\"/a/X/\"?><a>a</a></r>");
    assertEquals (1, aResults.size ());

    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"x1x2x\"?><a>a</a></r>", "Invalid delimiter 'x'");
    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"/a/b\"?><a>a</a></r>", "with exactly three delimiters");
    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"/a/b/c/d\"?><a>a</a></r>", "with exactly three delimiters");
    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"/a/b/x\"?><a>a</a></r>", "Invalid flag 'x'");
    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"/(a/b/\"?><a>a</a></r>", "Invalid regular expression");
    assertSingleError ("<r><?xmute mutator=\"regex\" expression=\"/a/$3/\"?><a>a</a></r>", "Invalid replacement");
    assertSingleError ("<r><?xmute mutator=\"regex\"?><a>a</a></r>", "expression");
  }

  @Test
  public void testBoolean ()
  {
    assertResults ("<r><?xmute mutator=\"boolean\" mode=\"lexical,negated\"?><a>true</a></r>",
                   "<r><a>1</a></r>",
                   "<r><a>false</a></r>");
    // Whitespace is collapsed, the spelling is kept for negation
    assertResults ("<r><?xmute mutator=\"boolean\" mode=\"lexical,negated\"?><a> 0 </a></r>",
                   "<r><a>false</a></r>",
                   "<r><a>1</a></r>");
    final ICommonsList <String> aInvalid = XmlPermTestHelper.generate ("<r><?xmute mutator=\"boolean\" mode=\"invalid\"?><a>x</a></r>");
    assertEquals (14, aInvalid.size ());
    assertEquals ("<r><a>TRUE</a></r>", aInvalid.getFirstOrNull ());
    assertEquals ("<r><a/></r>", aInvalid.getLastOrNull ());

    assertSingleError ("<r><?xmute mutator=\"boolean\"?><a>x</a></r>", "is not an xs:boolean");
  }

  @Test
  public void testEnumeration ()
  {
    // Valid codes except the current one, then the invalid ones derived from the first code
    assertResults ("<r><?xmute mutator=\"enumeration\" codes=\"EUR,USD,GBP\"?><a>EUR</a></r>",
                   "<r><a>USD</a></r>",
                   "<r><a>GBP</a></r>",
                   "<r><a>eur</a></r>",
                   "<r><a>EUS</a></r>",
                   "<r><a>EU</a></r>",
                   "<r><a>EURX</a></r>",
                   "<r><a/></r>",
                   "<r><a>XXX-INVALID</a></r>");
    // Alias, a limited number of valid codes: the first, the last and random ones
    final ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"codelist\" codes=\"A|B|C|D|E|F\" separator=\"|\" mode=\"valid\" max=\"3\"?><a>x</a></r>");
    assertEquals (3, aResults.size ());
    assertEquals ("<r><a>A</a></r>", aResults.get (0));
    assertEquals ("<r><a>F</a></r>", aResults.get (1));

    // Stated codes are compared as strings: the values outside the list are known to be invalid ...
    final String sDecimal = "<r><?xmute mutator=\"enumeration\" codes=\"1.0, 2.5\" mode=\"invalid\"?><a>1.0</a></r>";
    assertTrue (_getKnownInvalid (sDecimal, new XmlPermSettings ()).containsOnly (Boolean.TRUE::equals));
    // ... unless the schema type compares by value ("1." equals "1.0" for xs:decimal), which is a warning
    final XmlPermSettings aDecimalSettings = new XmlPermSettings ().setSchemaTypeSource ( (sDoc,
                                                                                           aWarn) -> (aPath,
                                                                                                      aAttr) -> new SchemaTypeInfo ("decimal",
                                                                                                                                    "anonymous",
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    new CommonsArrayList <> ("1.0",
                                                                                                                                                             "2.5"),
                                                                                                                                    null,
                                                                                                                                    new CommonsArrayList <> (),
                                                                                                                                    SchemaTypeInfo.VARIETY_ATOMIC,
                                                                                                                                    null,
                                                                                                                                    null,
                                                                                                                                    null));
    assertTrue (_getKnownInvalid (sDecimal, aDecimalSettings).containsOnly (Boolean.FALSE::equals));
    assertTrue (XmlPermTestHelper.analyze (sDecimal, aDecimalSettings)
                                 .getErrorList ()
                                 .containsAny (x -> x.getErrorText (Locale.ROOT).contains ("is not string based")));

    assertSingleError ("<r><?xmute mutator=\"enumeration\"?><a>x</a></r>", "or a schema type with an enumeration, is required");
    // Core alone has no genericode loader
    assertSingleError ("<r><?xmute mutator=\"enumeration\" genericode=\"c.gc\"?><a>x</a></r>",
                       "No loader for 'genericode' code lists is available");
  }

  @Test
  public void testFixedDefault ()
  {
    // Fixed attribute value: present with another value
    assertResults ("<r><?xmute mutator=\"fixed-default\" attribute=\"v\" fixed=\"1.0\"?><a v=\"2\"/></r>",
                   "<r><a v=\"1.0\"/></r>",
                   "<r><a v=\"X1.0\"/></r>",
                   "<r><a/></r>");
    // Absent attribute: set, but nothing to leave out
    assertResults ("<r><?xmute mutator=\"fixed-default\" attribute=\"v\" default=\"d\"?><a/></r>", "<r><a v=\"d\"/></r>");
    // Element content with a default value equal to the current one
    assertResults ("<r><?xmute mutator=\"fixed-default\" default=\"d\"?><a>d</a></r>", "<r><a/></r>");

    assertSingleError ("<r><?xmute mutator=\"fixed-default\"?><a/></r>", "or a schema with a fixed or default value");
    assertSingleError ("<r><?xmute mutator=\"fixed-default\" fixed=\"x\"?><a><b/></a></r>", "has child elements");
  }

  @Test
  public void testIdRef ()
  {
    // Kind id: the value of another attribute of the same name, then the non-NCNames
    assertResults ("<r><x id=\"a1\"/><?xmute mutator=\"id-ref\" kind=\"id\" attribute=\"id\"?><y id=\"b2\"/></r>",
                   "<r><x id=\"a1\"/><y id=\"a1\"/></r>",
                   "<r><x id=\"a1\"/><y id=\"1abc\"/></r>",
                   "<r><x id=\"a1\"/><y id=\"a b\"/></r>",
                   "<r><x id=\"a1\"/><y id=\"a:b\"/></r>",
                   "<r><x id=\"a1\"/><y id=\"\"/></r>");
    // Kind idref: a dangling reference
    assertResults ("<r><?xmute mutator=\"id-ref\" kind=\"idref\" attribute=\"ref\"?><y ref=\"a1\"/></r>",
                   "<r><y ref=\"xmlperm-missing-id\"/></r>",
                   "<r><y ref=\"1abc\"/></r>",
                   "<r><y ref=\"a b\"/></r>",
                   "<r><y ref=\"a:b\"/></r>",
                   "<r><y ref=\"\"/></r>");
    assertSingleError ("<r><?xmute mutator=\"id-ref\" kind=\"key\"?><a>x</a></r>", "Invalid value 'key'");
  }

  @Test
  public void testUnicodeNormalization ()
  {
    // Composed e-acute and the ligature fi (already NFC): NFD decomposes the accent, NFKD and NFKC also the ligature
    assertResults ("<r><?xmute mutator=\"unicode-normalization\"?><a>\u00E9\uFB01</a></r>",
                   "<r><a>e\u0301\uFB01</a></r>",
                   "<r><a>e\u0301fi</a></r>",
                   "<r><a>\u00E9fi</a></r>");
    // ASCII only: no variant, a warning
    assertEquals (0, XmlPermTestHelper.generate ("<r><?xmute mutator=\"unicode-normalization\"?><a>abc</a></r>").size ());
  }

  @Test
  public void testCharRef ()
  {
    assertResults ("<r><?xmute mutator=\"char-ref\"?><a>A\u00E9\uD83D\uDE00</a></r>",
                   "<r><a>&#65;&#233;&#128512;</a></r>",
                   "<r><a>&#x41;&#xE9;&#x1F600;</a></r>");
    assertResults ("<r><?xmute mutator=\"char-ref\" attribute=\"v\"?><a v=\"&lt;1\" w=\"x\"/></r>",
                   "<r><a v=\"&#60;&#49;\" w=\"x\"/></r>",
                   "<r><a v=\"&#x3C;&#x31;\" w=\"x\"/></r>");
    assertSingleError ("<r><?xmute mutator=\"char-ref\"?><a><b/></a></r>", "contains no text node");
  }

  @Test
  public void testCase ()
  {
    assertResults ("<r><?xmute mutator=\"case\"?><a>Hello</a></r>", "<r><a>HELLO</a></r>", "<r><a>hello</a></r>");
    assertResults ("<r><?xmute mutator=\"case\" mode=\"lower\" attribute=\"c\"?><a c=\"AbC\"/></r>",
                   "<r><a c=\"abc\"/></r>");
  }

  @Test
  public void testChars ()
  {
    assertResults ("<r><?xmute mutator=\"chars\" set=\"amp,lt\"?><a>x</a></r>",
                   "<r><a>x&amp;</a></r>",
                   "<r><a>x&lt;</a></r>");
    assertResults ("<r><?xmute mutator=\"chars\" set=\"quot\" position=\"prefix,replace\" attribute=\"c\"?><a c=\"v\"/></r>",
                   "<r><a c=\"&quot;v\"/></r>",
                   "<r><a c=\"&quot;\"/></r>");
    assertResults ("<r><?xmute mutator=\"chars\" set=\"latin1,combining\"?><a>x</a></r>",
                   "<r><a>xäöüß</a></r>",
                   "<r><a>xé</a></r>");
    // The default creates one variant per set
    assertEquals (CharsMutator.getAllSetNames ().size (),
                  XmlPermTestHelper.generate ("<r><?xmute mutator=\"chars\"?><a>x</a></r>").size ());
    assertSingleError ("<r><?xmute mutator=\"chars\" set=\"klingon\"?><a>x</a></r>", "Invalid value 'klingon'");
  }

  @Test
  public void testCharsOutsideBmp ()
  {
    final ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"chars\" set=\"emoji\"?><a>x</a></r>");
    assertEquals (1, aResults.size ());
    // Either written directly or as character reference - both are the same character
    assertTrue (aResults.get (0),
                aResults.get (0).equals ("<r><a>x😀</a></r>") ||
                                  aResults.get (0).equals ("<r><a>x&#128512;</a></r>"));
  }
}
