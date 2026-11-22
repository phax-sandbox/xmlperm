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
package com.helger.xmlperm.coverage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsSet;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdCompileOptions;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSchemaSource;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.MutationDeclaration;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;
import com.helger.xmlperm.xsd.XsdCheckResult;

/**
 * Test class for class {@link XmlPermCoverageGenerator}.
 *
 * @author Philip Helger
 */
public final class XmlPermCoverageGeneratorTest
{
  private static final String SCHEMA = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:i='urn:inv' targetNamespace='urn:inv'" +
                                       " elementFormDefault='qualified'>" +
                                       "<xs:simpleType name='Currency'><xs:restriction base='xs:token'>" +
                                       "<xs:enumeration value='EUR'/><xs:enumeration value='USD'/></xs:restriction></xs:simpleType>" +
                                       "<xs:complexType name='Party'><xs:sequence><xs:element name='Name' type='xs:string'/></xs:sequence></xs:complexType>" +
                                       "<xs:complexType name='TaxParty'><xs:complexContent><xs:extension base='i:Party'><xs:sequence>" +
                                       "<xs:element name='TaxID' type='xs:string'/></xs:sequence></xs:extension></xs:complexContent></xs:complexType>" +
                                       "<xs:complexType name='AbstractParty' abstract='true'><xs:complexContent><xs:extension base='i:Party'/>" +
                                       "</xs:complexContent></xs:complexType>" +
                                       "<xs:element name='Invoice'><xs:complexType><xs:sequence>" +
                                       "<xs:element name='Seller' type='i:Party'/>" +
                                       "<xs:element name='ID'><xs:simpleType><xs:restriction base='xs:token'>" +
                                       "<xs:pattern value='[A-Z]{2}[0-9]+'/></xs:restriction></xs:simpleType></xs:element>" +
                                       "<xs:element name='IssueDate' type='xs:date'/>" +
                                       "<xs:element name='Line' maxOccurs='unbounded'><xs:complexType><xs:sequence>" +
                                       "<xs:element name='Amount'><xs:simpleType><xs:restriction base='xs:decimal'>" +
                                       "<xs:minInclusive value='0'/><xs:fractionDigits value='2'/></xs:restriction></xs:simpleType></xs:element>" +
                                       "<xs:element name='Paid' type='xs:boolean'/>" +
                                       "<xs:element name='Note' minOccurs='0' nillable='true'><xs:simpleType><xs:restriction base='xs:string'>" +
                                       "<xs:minLength value='1'/><xs:maxLength value='10'/></xs:restriction></xs:simpleType></xs:element>" +
                                       "</xs:sequence>" +
                                       "<xs:attribute name='currency' type='i:Currency' use='required'/>" +
                                       "<xs:attribute name='unit' type='xs:string' default='EA'/>" +
                                       "</xs:complexType></xs:element>" +
                                       "</xs:sequence></xs:complexType></xs:element></xs:schema>";

  private static final String INSTANCE = "<Invoice xmlns='urn:inv'>\n" +
                                         "  <Seller><Name>ACME</Name></Seller>\n" +
                                         "  <ID>AB123</ID>\n" +
                                         "  <IssueDate>2024-01-31</IssueDate>\n" +
                                         "  <Line currency='EUR'>\n" +
                                         "    <Amount>10.50</Amount>\n" +
                                         "    <Paid>true</Paid>\n" +
                                         "    <Note>first</Note>\n" +
                                         "  </Line>\n" +
                                         "  <Line currency='USD'>\n" +
                                         "    <Amount>3</Amount>\n" +
                                         "    <Paid>false</Paid>\n" +
                                         "  </Line>\n" +
                                         "</Invoice>";

  @NonNull
  private static XsdSchema _compile ()
  {
    return XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (SCHEMA, null)),
                              EXsdVersion.V10,
                              new XsdCompileOptions ().setKeepDocumentation (true));
  }

  /**
   * @return Per suggested file name the created document and its schema expectation, of all
   *         declarations that do not need the schema.
   */
  @NonNull
  private static ICommonsMap <String, String> _runRecursive (@NonNull final String sXml, @Nullable final XsdSchema aSchema)
  {
    final XmlPermSettings aSettings = new XmlPermSettings ();
    if (aSchema != null)
      aSettings.setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema));
    final XmlPermEngine aEngine = new XmlPermEngine (aSettings);
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sXml.getBytes (StandardCharsets.UTF_8), "generated.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsMap <String, String> ret = new CommonsLinkedHashMap <> ();
    aEngine.generate (aAnalysis, x -> {
      final MutationDeclaration aDecl = x.getAllAppliedMutations ().getFirstOrNull ().declaration ();
      if (aDecl.getDescription () == null || !aDecl.getDescription ().endsWith ("needs the schema"))
        ret.put (x.getSuggestedFilename ("x"), x.getSchemaExpectation () + "\n" + XmlPermSerializer.getAsString (x.getDocument ()));
    });
    return ret;
  }

  @Test
  public void testGenerateAndRun ()
  {
    final XsdSchema aSchema = _compile ();
    final XmlPermCoverageResult aCoverage = new XmlPermCoverageGenerator (aSchema).generate (INSTANCE.getBytes (StandardCharsets.UTF_8),
                                                                                             "invoice.xml");
    assertNotNull (aCoverage.errors ().toString (), aCoverage.document ());
    assertFalse (aCoverage.errors ().toString (), aCoverage.errors ().containsAtLeastOneError ());

    // Which mutators were planned where
    final ICommonsSet <String> aPlanned = new CommonsHashSet <> ();
    for (final CoverageDeclaration aDecl : aCoverage.declarations ())
      aPlanned.add (aDecl.element () + ":" + aDecl.mutator () + (aDecl.attribute () == null ? "" : "@" + aDecl.attribute ()));
    for (final String s : new String [] { "ID:pattern",
                                          "ID:occurrence",
                                          "IssueDate:datetime",
                                          "Seller:xsi-type",
                                          "Line:occurrence",
                                          "Line:enumeration@currency",
                                          "Line:remove@currency",
                                          "Line:fixed-default@unit",
                                          "Amount:number",
                                          "Paid:boolean",
                                          "Note:nil",
                                          "Note:length" })
      assertTrue (s + " in " + aPlanned, aPlanned.contains (s));
    // The occurrence of a group is covered once, before its first element
    assertEquals (1, aCoverage.declarations ().getCount (x -> x.element ().equals ("Line") && x.mutator ().equals ("occurrence")));

    // The generated document runs without errors, and every expectation is met
    final String sGenerated = XmlPermSerializer.getAsString (aCoverage.document ());
    assertTrue (sGenerated, sGenerated.contains ("\n  <?xmlperm mutator=\"pattern\" pattern=\"[A-Z]{2}[0-9]+\" description=\"schema type anonymous (xs:token)\" id=\"coverage-"));
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sGenerated.getBytes (StandardCharsets.UTF_8), "generated.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final XsdCheckResult aBaseCheck = aValidator.checkBaseDocument (aAnalysis);
    assertTrue (aBaseCheck.toString (), aBaseCheck.isExpectationMet ());

    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    final AtomicInteger aInvalidExpected = new AtomicInteger ();
    final long nDocuments = aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aValidator.check (x);
      if (!aCheck.isExpectationMet ())
        aNotMet.add (x.getAllAppliedMutations () + ": " + aCheck.errors ());
      if (aCheck.expected () == EExpectedValidity.INVALID)
        aInvalidExpected.incrementAndGet ();
    });
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
    // Many documents with a proven "invalid" expectation, all confirmed by the validator
    assertTrue (aInvalidExpected.get () + " of " + nDocuments, aInvalidExpected.get () > 50);
  }

  @Test
  public void testSchemaStatedInDeclarations ()
  {
    final XsdSchema aSchema = _compile ();
    final XmlPermCoverageResult aCoverage = new XmlPermCoverageGenerator (aSchema,
                                                                          new CommonsArrayList <> ("invoice.xsd",
                                                                                                   "common.xsd")).generate (INSTANCE.getBytes (StandardCharsets.UTF_8),
                                                                                                                            "invoice.xml");
    assertFalse (aCoverage.errors ().toString (), aCoverage.errors ().containsAtLeastOneError ());
    final String sGenerated = XmlPermSerializer.getAsString (aCoverage.document ());

    // The schema files are named in a new document declaration
    assertTrue (sGenerated, sGenerated.contains ("?>\n<?xmlperm generated-from=\"invoice.xsd, common.xsd\"?>\n<Invoice"));
    // What the schema says is written as parameters
    for (final String s : new String [] { "<?xmlperm mutator=\"occurrence\" min=\"1\" max=\"1\" id=",
                                          "<?xmlperm mutator=\"occurrence\" min=\"1\" max=\"unbounded\" id=",
                                          "<?xmlperm mutator=\"nil\" nillable=\"true\" id=",
                                          "<?xmlperm mutator=\"datetime\" type=\"date\" description=\"schema type date (xs:date)\" id=",
                                          "<?xmlperm mutator=\"number\" type=\"decimal\" min-inclusive=\"0\" fraction-digits=\"2\" description=",
                                          "<?xmlperm mutator=\"length\" min-length=\"1\" max-length=\"10\" description=",
                                          "<?xmlperm mutator=\"enumeration\" attribute=\"currency\" codes=\"EUR, USD\" description=\"Attribute currency: schema type Currency (xs:token)\" id=",
                                          "<?xmlperm mutator=\"fixed-default\" attribute=\"unit\" default=\"EA\" id=",
                                          "<?xmlperm mutator=\"remove\" attribute=\"currency\" schema-invalid description=\"Required attribute\" id=",
                                          "<?xmlperm mutator=\"xsi-type\" description=\"xsi:type candidates of type Party: 1 derived, 1 base or abstract; needs the schema\" id=" })
      assertTrue (s + " in " + sGenerated, sGenerated.contains (s));

    // Without the schema, all declarations that do not need it create the same documents with the same
    // expectations
    final ICommonsMap <String, String> aWith = _runRecursive (sGenerated, aSchema);
    final ICommonsMap <String, String> aWithout = _runRecursive (sGenerated, null);
    assertTrue (aWith.size () > 50);
    assertEquals (aWith, aWithout);

    // An existing document declaration is extended, and an old generated-from replaced
    final String sAgain = XmlPermSerializer.getAsString (new XmlPermCoverageGenerator (aSchema,
                                                                                       new CommonsArrayList <> ("other.xsd")).generate (("<?xmlperm seed=\"4\" generated-from='old.xsd'?>\n" +
                                                                                                                                         INSTANCE).getBytes (StandardCharsets.UTF_8),
                                                                                                                                        "invoice.xml")
                                                                                                                             .document ());
    assertTrue (sAgain, sAgain.contains ("<?xmlperm seed=\"4\" generated-from=\"other.xsd\"?>"));
    assertFalse (sAgain, sAgain.contains ("old.xsd"));
  }
}
