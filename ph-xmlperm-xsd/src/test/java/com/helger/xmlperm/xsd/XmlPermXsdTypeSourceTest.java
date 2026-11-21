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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSchemaSource;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSettings;

/**
 * Test class for class {@link XmlPermXsdTypeSource}.
 *
 * @author Philip Helger
 */
public final class XmlPermXsdTypeSourceTest
{
  private static final String SCHEMA = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:t='urn:t'" +
                                       " targetNamespace='urn:t' elementFormDefault='qualified'>" +
                                       "<xs:simpleType name='Amount'><xs:restriction base='xs:decimal'>" +
                                       "<xs:minInclusive value='0'/><xs:maxExclusive value='1000'/>" +
                                       "<xs:fractionDigits value='2'/></xs:restriction></xs:simpleType>" +
                                       "<xs:complexType name='AmountQty'><xs:simpleContent><xs:extension base='t:Amount'>" +
                                       "<xs:attribute name='qty' type='xs:byte'/></xs:extension></xs:simpleContent>" +
                                       "</xs:complexType>" +
                                       "<xs:element name='doc'><xs:complexType><xs:sequence>" +
                                       "<xs:element name='a1' type='t:Amount'/>" +
                                       "<xs:element name='a2' type='t:AmountQty'/>" +
                                       "<xs:element name='a3' type='t:Amount'/>" +
                                       "<xs:element name='note' type='xs:string'/>" +
                                       "</xs:sequence></xs:complexType></xs:element></xs:schema>";

  @NonNull
  private static ICommonsList <String> _values (@NonNull final ICommonsList <String> aDocs,
                                                final int nFrom,
                                                final int nTo,
                                                @NonNull final String sRegEx)
  {
    final Pattern aPattern = Pattern.compile (sRegEx);
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (int i = nFrom; i < nTo; ++i)
    {
      final Matcher aMatcher = aPattern.matcher (aDocs.get (i));
      assertTrue (aDocs.get (i), aMatcher.find ());
      ret.add (aMatcher.group (1));
    }
    return ret;
  }

  @Test
  public void testNumberFromSchema ()
  {
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (SCHEMA, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final String sXML = "<doc xmlns='urn:t'>\n" +
                        "  <?xmute mutator=\"number\" mode=\"boundary\"?>\n" +
                        "  <a1>12.50</a1>\n" +
                        "  <?xmute mutator=\"number\" mode=\"boundary\" attribute=\"qty\"?>\n" +
                        "  <a2 qty=\"5\">1</a2>\n" +
                        "  <?xmute mutator=\"number\" mode=\"boundary\" max-inclusive=\"10\"?>\n" +
                        "  <a3>3</a3>\n" +
                        "  <?xmute mutator=\"number\" mode=\"invalid\"?>\n" +
                        "  <note>x</note>\n" +
                        "</doc>";
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());

    // A string type is reported, its facets are not used
    final ICommonsList <String> aWarnings = new CommonsArrayList <> ();
    for (final IError aError : aAnalysis.getErrorList ())
      aWarnings.add (aError.getErrorText (Locale.ROOT));
    assertEquals (aWarnings.toString (), 1, aWarnings.size ());
    assertTrue (aWarnings.getFirstOrNull (), aWarnings.getFirstOrNull ().contains ("is based on 'xs:string'"));

    final ICommonsList <String> aDocs = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> aDocs.add (new String (x.getAsBytes (), StandardCharsets.UTF_8)));
    assertEquals (4 + 4 + 4 + 13, aDocs.size ());

    // Bounds and unit (fraction digits) from the named simple type
    assertEquals (new CommonsArrayList <> ("0", "-0.01", "1000", "999.99"), _values (aDocs, 0, 4, "<a1>([^<]*)</a1>"));
    // The attribute of a complex type with simple content: the built-in bounds of xs:byte
    assertEquals (new CommonsArrayList <> ("-128", "-129", "127", "128"), _values (aDocs, 4, 8, "qty=\"([^\"]*)\""));
    // A parameter replaces the schema bound of its side only
    assertEquals (new CommonsArrayList <> ("0", "-0.01", "10", "10.01"), _values (aDocs, 8, 12, "<a3>([^<]*)</a3>"));
  }

  @Test
  public void testEnumerationFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:simpleType name='Currency'><xs:restriction base='xs:token'>" +
                           "<xs:enumeration value='EUR'/><xs:enumeration value='USD'/><xs:enumeration value='GBP'/>" +
                           "</xs:restriction></xs:simpleType>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence><xs:element name='c' type='Currency'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze ("<r><?xmute mutator=\"enumeration\"?><c>EUR</c></r>".getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    // lower case, changed character, truncated, extended, empty, placeholder
    assertEquals (aDerived.toString (), 6, aDerived.size ());
  }

  @Test
  public void testOccurrenceFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='a' type='xs:string' maxOccurs='3'/>" +
                           "<xs:element name='b' type='xs:string' minOccurs='0' maxOccurs='unbounded'/>" +
                           "<xs:choice><xs:element name='x' type='xs:string'/><xs:element name='y' type='xs:string'/></xs:choice>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));

    // a: 1..3 with 2 present -> 0 (invalid), 1, 3, 4 (invalid); b: 0..unbounded with 1 present -> 0
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><?xmute mutator=\"occurrence\"?><a/><a/>" +
                                                        "<?xmute mutator=\"occurrence\"?><b/><x/></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    assertEquals (4, aAnalysis.getAllDeclarations ().get (0).getVariantCount ());
    assertEquals (1, aAnalysis.getAllDeclarations ().get (1).getVariantCount ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    assertEquals (new CommonsArrayList <> ("count 0", "count 4"), aDerived);

    // In a choice the occurrence is ambiguous: no schema information
    final XmlPermAnalysis aChoice = aEngine.analyze ("<r><a/><?xmute mutator=\"occurrence\"?><x/></r>".getBytes (StandardCharsets.UTF_8),
                                                     "test.xml");
    assertTrue (aChoice.hasErrors ());
  }

  @Test
  public void testNilFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='n' type='xs:string' nillable='true'/>" +
                           "<xs:element name='m' type='xs:string'/>" +
                           "<xs:element name='f' type='xs:string' nillable='true' fixed='F'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><?xmute mutator=\"nil\"?><n>a</n>" +
                                                        "<?xmute mutator=\"nil\"?><m>b</m>" +
                                                        "<?xmute mutator=\"nil\"?><f>F</f></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().declaration ().getIndex () +
                      " " +
                      x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    // n: only nil with content; m: everything; f: nil (fixed) and nil with content
    assertEquals (new CommonsArrayList <> ("1 nil with content",
                                           "2 nil",
                                           "2 nil with content",
                                           "2 nil false",
                                           "3 nil",
                                           "3 nil with content"),
                  aDerived);
  }

  @Test
  public void testFixedDefaultFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='e' type='xs:string' fixed='E'/>" +
                           "</xs:sequence>" +
                           "<xs:attribute name='v' type='xs:string' fixed='1.0'/>" +
                           "<xs:attribute name='d' type='xs:token' default='dd'/>" +
                           "</xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<?xmute mutator=\"fixed-default\" xpath=\"/r/@v\"?>" +
                                                        "<?xmute mutator=\"fixed-default\" xpath=\"/r\" attribute=\"d\"?>" +
                                                        "<r v=\"1.0\"><?xmute mutator=\"fixed-default\"?><e>E</e></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().declaration ().getIndex () +
                      " " +
                      x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    assertEquals (new CommonsArrayList <> ("1 other than fixed value", "3 other than fixed value"), aDerived);
    // v: other, left out; d (absent): default value; e: other, empty
    assertEquals (2 + 1 + 2, aAnalysis.getTotalVariantCount ());
  }

  @Test
  public void testDateTimeFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='d'><xs:simpleType><xs:restriction base='xs:date'>" +
                           "<xs:minInclusive value='2024-01-01'/><xs:maxExclusive value='2025-01-01'/>" +
                           "</xs:restriction></xs:simpleType></xs:element>" +
                           "<xs:element name='dt' type='xs:dateTime'/>" +
                           "<xs:element name='t' type='xs:time'/>" +
                           "<xs:element name='y' type='xs:gYear'/>" +
                           "<xs:element name='ym' type='xs:gYearMonth'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><?xmute mutator=\"datetime\"?><d>2024-06-01</d>" +
                                                        "<?xmute mutator=\"datetime\"?><dt>2024-03-01T00:00:00Z</dt>" +
                                                        "<?xmute mutator=\"datetime\"?><t>12:30:00.5</t>" +
                                                        "<?xmute mutator=\"datetime\"?><y>2024</y>" +
                                                        "<?xmute mutator=\"datetime\"?><ym>2024-02</ym></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      final String sName = x.getAllAppliedMutations ().getFirstOrNull ().declaration ().getIndex () +
                           " " +
                           x.getAllAppliedMutations ().getFirstOrNull ().variantName ();
      if (!aCheck.isExpectationMet ())
        aNotMet.add (sName + ": " + aCheck.errors ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (sName);
      // Without bounds, lexical and relative variants of valid values stay valid (with bounds a relative value may
      // leave the range, which is not claimed either way)
      if (!x.isSchemaExpectationDerived () &&
          x.getAllAppliedMutations ().getFirstOrNull ().declaration ().getIndex () > 1 &&
          aCheck.verdict () != EXsdVerdict.VALID)
        aNotMet.add (sName + " is not valid: " + aCheck.errors ());
    });
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
    // d: 2 boundary + 16 invalid, dt: 12, t: 10, y: 7, ym: 7
    assertEquals (aDerived.toString (), 2 + 16 + 12 + 10 + 7 + 7, aDerived.size ());
  }

  @Test
  public void testExplicitTimezoneFromSchema ()
  {
    // XSD 1.1 facet explicitTimezone
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='req'><xs:simpleType><xs:restriction base='xs:dateTime'>" +
                           "<xs:explicitTimezone value='required'/></xs:restriction></xs:simpleType></xs:element>" +
                           "<xs:element name='pro'><xs:simpleType><xs:restriction base='xs:date'>" +
                           "<xs:explicitTimezone value='prohibited'/></xs:restriction></xs:simpleType></xs:element>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V11,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><?xmute mutator=\"datetime\" mode=\"timezone\"?><req>2024-01-01T12:00:00Z</req>" +
                                                        "<?xmute mutator=\"datetime\" mode=\"timezone\"?><pro>2024-01-01</pro></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    // Without the required timezone, and all five added timezones where they are prohibited
    assertEquals (1 + 5, aDerived.size ());
  }

  @Test
  public void testNamespaceVariantsKeepValidity ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:t='urn:t' targetNamespace='urn:t'" +
                           " elementFormDefault='qualified'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='a'><xs:complexType><xs:sequence><xs:element name='b' type='xs:string'/>" +
                           "</xs:sequence></xs:complexType></xs:element>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine ();
    final XmlPermAnalysis aAnalysis = aEngine.analyze ("<t:r xmlns:t='urn:t'><?xmute mutator=\"namespace\"?><t:a><t:b>x</t:b></t:a></t:r>".getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aVerdicts = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis,
                      x -> aVerdicts.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () +
                                          "=" +
                                          aValidator.check (x).verdict ().getID ()));
    // The way of writing does not matter, another namespace does
    assertEquals (new CommonsArrayList <> ("prefix 'ns1'=valid", "default namespace=valid", "other namespace 'urn:t/'=invalid"),
                  aVerdicts);
  }

  @Test
  public void testSplitTextKeepsValidity ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence><xs:element name='a' type='xs:decimal'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine ();
    final XmlPermAnalysis aAnalysis = aEngine.analyze ("<r><?xmute mutator=\"split-text\"?><a>12.5</a></r>".getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    final ICommonsList <String> aVerdicts = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> aVerdicts.add (aValidator.check (x).verdict ().getID ()));
    assertEquals (new CommonsArrayList <> ("valid", "valid", "valid"), aVerdicts);
  }

  @Test
  public void testXsiTypeFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:t='urn:t' targetNamespace='urn:t'>" +
                           "<xs:complexType name='Base'><xs:sequence/></xs:complexType>" +
                           "<xs:complexType name='Derived'><xs:complexContent><xs:extension base='t:Base'>" +
                           "<xs:attribute name='x' type='xs:string'/></xs:extension></xs:complexContent></xs:complexType>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence><xs:element name='a' type='t:Base' form='unqualified'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze ("<t:r xmlns:t='urn:t'><?xmute mutator=\"xsi-type\" types=\"t:Derived\"?><a/></t:r>".getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aVerdicts = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (aCheck.toString (), aCheck.isExpectationMet ());
      aVerdicts.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () + "=" + aCheck.verdict ().getID ());
    });
    assertEquals (new CommonsArrayList <> ("type 't:Derived'=valid", "unknown type=invalid"), aVerdicts);
  }

  @Test
  public void testIdRefFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='x' maxOccurs='unbounded'><xs:complexType>" +
                           "<xs:attribute name='id' type='xs:ID'/><xs:attribute name='ref' type='xs:IDREF'/>" +
                           "</xs:complexType></xs:element>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><x id='a1'/>" +
                                                        "<?xmute mutator=\"id-ref\" attribute=\"id\"?><x id='b2'/>" +
                                                        "<?xmute mutator=\"id-ref\" attribute=\"ref\"?><x ref='a1'/></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    // duplicate ID + 4 non-NCNames, dangling reference + 4 non-NCNames
    assertEquals (aDerived.toString (), 5 + 5, aDerived.size ());
  }

  @Test
  public void testLengthFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='s'><xs:simpleType><xs:restriction base='xs:string'>" +
                           "<xs:minLength value='2'/><xs:maxLength value='5'/></xs:restriction></xs:simpleType></xs:element>" +
                           "<xs:element name='t'><xs:simpleType><xs:restriction base='xs:token'>" +
                           "<xs:length value='3'/></xs:restriction></xs:simpleType></xs:element>" +
                           "<xs:element name='l'><xs:simpleType><xs:restriction><xs:simpleType><xs:list itemType='xs:string'/></xs:simpleType>" +
                           "<xs:length value='2'/></xs:restriction></xs:simpleType></xs:element>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<r><?xmute mutator=\"length\"?><s>abc</s>" +
                                                        "<?xmute mutator=\"length\"?><t>abc</t><l>a b</l></r>").getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    // s: 1 (invalid), 2, 5, 6 (invalid); t: 2 (invalid), 3, 4 (invalid)
    assertEquals (4, aAnalysis.getAllDeclarations ().get (0).getVariantCount ());
    assertEquals (3, aAnalysis.getAllDeclarations ().get (1).getVariantCount ());
    final ICommonsList <String> aDerived = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations ().toString () + ": " + aCheck, aCheck.isExpectationMet ());
      if (x.isSchemaExpectationDerived ())
        aDerived.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
    });
    assertEquals (new CommonsArrayList <> ("length 1", "length 6", "length 2", "length 4"), aDerived);

    // The length of a list counts items: not used
    assertTrue (aEngine.analyze ("<r><s>ab</s><t>abc</t><?xmute mutator=\"length\"?><l>a b</l></r>".getBytes (StandardCharsets.UTF_8),
                                 "test.xml")
                       .hasErrors ());
  }

  @Test
  public void testXsiTypeHierarchyFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:t='urn:t' targetNamespace='urn:t'>" +
                           "<xs:complexType name='Base'><xs:sequence/></xs:complexType>" +
                           "<xs:complexType name='Derived'><xs:complexContent><xs:extension base='t:Base'>" +
                           "<xs:attribute name='x' type='xs:string'/></xs:extension></xs:complexContent></xs:complexType>" +
                           "<xs:complexType name='AbstractDerived' abstract='true'><xs:complexContent><xs:extension base='t:Base'/>" +
                           "</xs:complexContent></xs:complexType>" +
                           "<xs:complexType name='Other'><xs:sequence/></xs:complexType>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence><xs:element name='a' type='t:Base' form='unqualified'/>" +
                           "<xs:element name='b' type='t:Derived' form='unqualified'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze ("<t:r xmlns:t='urn:t'><?xmute mutator=\"xsi-type\"?><a/><?xmute mutator=\"xsi-type\"?><b/></t:r>".getBytes (StandardCharsets.UTF_8),
                                                       "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aVerdicts = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      assertTrue (x.getAllAppliedMutations () + ": " + aCheck, aCheck.isExpectationMet ());
      aVerdicts.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () + "=" + aCheck.verdict ().getID ());
    });
    // Other is unrelated and not used; for b of type Derived, Base is a base type and therefore forbidden
    assertEquals (new CommonsArrayList <> ("derived type {urn:t}Derived=valid",
                                           "forbidden type {urn:t}AbstractDerived=invalid",
                                           "unknown type=invalid",
                                           "forbidden type {urn:t}Base=invalid",
                                           "unknown type=invalid"),
                  aVerdicts);
  }

  @Test
  public void testDerivedExpectationsAreMet ()
  {
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (SCHEMA, null)),
                                                 EXsdVersion.V10,
                                                 null);
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    // Every mode on a schema typed amount, and the invalid mode on a string (where nothing is known)
    final String sXML = "<doc xmlns='urn:t'>" +
                        "<?xmute mutator=\"number\"?><a1>12.5</a1>" +
                        "<?xmute mutator=\"number\" attribute=\"qty\"?><a2 qty=\"5\">1</a2>" +
                        "<a3>3</a3>" +
                        "<?xmute mutator=\"number\" mode=\"invalid\"?><note>x</note>" +
                        "</doc>";
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());

    final ICommonsList <String> aDerivedInvalid = new CommonsArrayList <> ();
    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      if (x.isSchemaExpectationDerived ())
        aDerivedInvalid.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName ());
      if (!aCheck.isExpectationMet ())
        aNotMet.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () + ": " + aCheck.verdict ());
    });
    // No derived expectation is wrong
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
    // Bounds, digits and lexically invalid values of both numeric targets are derived
    assertTrue (aDerivedInvalid.toString (), aDerivedInvalid.contains ("below min-inclusive"));
    assertTrue (aDerivedInvalid.toString (), aDerivedInvalid.contains ("max-exclusive"));
    assertTrue (aDerivedInvalid.toString (), aDerivedInvalid.contains ("fraction-digits 3"));
    assertTrue (aDerivedInvalid.toString (), aDerivedInvalid.contains ("above max-inclusive"));
    assertTrue (aDerivedInvalid.toString (), aDerivedInvalid.contains ("decimal point"));
    // 2 + 1 + 13 for a1 (boundary, precision, invalid), 2 + 14 for qty (boundary, invalid), none for the string
    assertEquals (aDerivedInvalid.toString (), 2 + 1 + 13 + 2 + 14, aDerivedInvalid.size ());
  }
}
