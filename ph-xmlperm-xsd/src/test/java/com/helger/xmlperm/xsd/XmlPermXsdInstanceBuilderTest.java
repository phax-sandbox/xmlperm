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

import java.util.List;

import org.junit.Test;
import org.w3c.dom.Document;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdCompileOptions;
import com.helger.phoxtrot.xsd.XsdComplexTypeView;
import com.helger.phoxtrot.xsd.XsdElementView;
import com.helger.phoxtrot.xsd.XsdName;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSchemaSource;
import com.helger.xml.sax.StringSAXInputSource;
import com.helger.xmlperm.core.XmlPermDomReader;

/**
 * Test class for class {@link XmlPermXsdInstanceBuilder}.
 *
 * @author Philip Helger
 */
public final class XmlPermXsdInstanceBuilderTest
{
  private static final String NS = "urn:t";
  private static final String SCHEMA = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:t' xmlns='urn:t' elementFormDefault='qualified'>\n" +
                                       "  <xs:element name='Root'>\n" +
                                       "    <xs:complexType>\n" +
                                       "      <xs:sequence>\n" +
                                       "        <xs:element name='ID' type='IdType'/>\n" +
                                       "        <xs:element name='Opt' type='xs:string' minOccurs='0'/>\n" +
                                       "        <xs:element name='Party' type='PartyType' minOccurs='0'/>\n" +
                                       "        <xs:choice>\n" +
                                       "          <xs:element name='A' type='xs:date'/>\n" +
                                       "          <xs:element name='B' type='xs:positiveInteger'/>\n" +
                                       "        </xs:choice>\n" +
                                       "        <xs:element ref='Head' minOccurs='0'/>\n" +
                                       "        <xs:element name='Ext' type='ExtType' minOccurs='0'/>\n" +
                                       "        <xs:element name='Strict' type='StrictType' minOccurs='0'/>\n" +
                                       "        <xs:element name='Ref' type='xs:IDREF' minOccurs='0'/>\n" +
                                       "        <xs:element name='Tree' type='TreeType' minOccurs='0'/>\n" +
                                       "      </xs:sequence>\n" +
                                       "      <xs:attribute name='version' type='xs:decimal' use='required'/>\n" +
                                       "    </xs:complexType>\n" +
                                       "  </xs:element>\n" +
                                       "  <xs:simpleType name='IdType'>\n" +
                                       "    <xs:restriction base='xs:string'><xs:pattern value='[A-Z]{2}-[0-9]{3}'/></xs:restriction>\n" +
                                       "  </xs:simpleType>\n" +
                                       "  <xs:complexType name='PartyType'>\n" +
                                       "    <xs:sequence>\n" +
                                       "      <xs:element name='Name' type='NameType'/>\n" +
                                       "      <xs:element name='Address' minOccurs='0'>\n" +
                                       "        <xs:complexType><xs:sequence>\n" +
                                       "          <xs:element name='Street' type='xs:string'/>\n" +
                                       "          <xs:element name='Country'>\n" +
                                       "            <xs:simpleType><xs:restriction base='xs:token'><xs:enumeration value='DE'/><xs:enumeration value='AT'/></xs:restriction></xs:simpleType>\n" +
                                       "          </xs:element>\n" +
                                       "        </xs:sequence></xs:complexType>\n" +
                                       "      </xs:element>\n" +
                                       "    </xs:sequence>\n" +
                                       "    <xs:attribute name='type' use='required'>\n" +
                                       "      <xs:simpleType><xs:restriction base='xs:string'><xs:enumeration value='X'/><xs:enumeration value='Y'/></xs:restriction></xs:simpleType>\n" +
                                       "    </xs:attribute>\n" +
                                       "  </xs:complexType>\n" +
                                       "  <xs:complexType name='NameType'>\n" +
                                       "    <xs:simpleContent>\n" +
                                       "      <xs:extension base='Name3'><xs:attribute name='scheme' type='xs:NCName'/></xs:extension>\n" +
                                       "    </xs:simpleContent>\n" +
                                       "  </xs:complexType>\n" +
                                       "  <xs:simpleType name='Name3'>\n" +
                                       "    <xs:restriction base='xs:string'><xs:minLength value='5'/></xs:restriction>\n" +
                                       "  </xs:simpleType>\n" +
                                       "  <xs:element name='Head' type='xs:string' abstract='true'/>\n" +
                                       "  <xs:element name='Member' type='xs:string' substitutionGroup='Head'/>\n" +
                                       "  <xs:complexType name='ExtType'>\n" +
                                       "    <xs:sequence><xs:any namespace='##other' processContents='lax'/></xs:sequence>\n" +
                                       "  </xs:complexType>\n" +
                                       "  <xs:complexType name='StrictType'>\n" +
                                       "    <xs:sequence><xs:any namespace='##other' processContents='strict'/></xs:sequence>\n" +
                                       "  </xs:complexType>\n" +
                                       "  <xs:complexType name='TreeType'>\n" +
                                       "    <xs:sequence><xs:element name='Tree' type='TreeType'/></xs:sequence>\n" +
                                       "  </xs:complexType>\n" +
                                       "</xs:schema>";

  private static XsdSchema _compile ()
  {
    return XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (SCHEMA, null)), EXsdVersion.V10,
                              new XsdCompileOptions ().setKeepDocumentation (true));
  }

  private static XsdName _name (final String sLocal)
  {
    return new XsdName (NS, sLocal);
  }

  private static List <XsdName> _path (final String... aLocals)
  {
    return new CommonsArrayList <> (aLocals, XmlPermXsdInstanceBuilderTest::_name);
  }

  /** Build the root element with a forced path and check that the document is schema-valid. */
  private static String _buildValid (final XsdSchema aSchema, final List <XsdName> aPath, final XsdName aAttr)
  {
    final XmlPermXsdInstanceBuilder aBuilder = new XmlPermXsdInstanceBuilder (aSchema, null);
    final String sXml = aBuilder.buildElement (aSchema.getView ().getElement (_name ("Root")), aPath, aAttr);
    assertNotNull (aBuilder.getError (), sXml);
    assertTrue (sXml + ": " + aSchema.validateText (sXml).errors (), aSchema.validateText (sXml).valid ());
    return sXml;
  }

  private static String _buildError (final XsdSchema aSchema, final List <XsdName> aPath, final XsdName aAttr)
  {
    final XmlPermXsdInstanceBuilder aBuilder = new XmlPermXsdInstanceBuilder (aSchema, null);
    assertNull (aBuilder.buildElement (aSchema.getView ().getElement (_name ("Root")), aPath, aAttr));
    assertNotNull (aBuilder.getError ());
    return aBuilder.getError ();
  }

  @Test
  public void testMinimal ()
  {
    final XsdSchema aSchema = _compile ();
    final String sXml = _buildValid (aSchema, List.of (), null);
    // The namespace is not in scope, so it is declared; the first choice alternative is a date
    assertTrue (sXml, sXml.startsWith ("<ns1:Root xmlns:ns1=\"urn:t\" version=\"1\"><ns1:ID>"));
    assertTrue (sXml, sXml.endsWith ("</ns1:ID><ns1:A>2026-01-01</ns1:A></ns1:Root>"));
  }

  @Test
  public void testForced ()
  {
    final XsdSchema aSchema = _compile ();
    // The required attribute and child of the party, the forced optional attribute of the name
    String sXml = _buildValid (aSchema, _path ("Party", "Name"), new XsdName ("", "scheme"));
    assertTrue (sXml, sXml.contains ("<ns1:Party type=\"X\"><ns1:Name scheme=\"x\">"));
    // Two levels of optional elements with required content and an enumeration
    sXml = _buildValid (aSchema, _path ("Party", "Address", "Country"), null);
    assertTrue (sXml, sXml.contains ("<ns1:Address><ns1:Street>1</ns1:Street><ns1:Country>DE</ns1:Country></ns1:Address>"));
    // The second choice alternative when it is forced
    sXml = _buildValid (aSchema, _path ("B"), null);
    assertTrue (sXml, sXml.contains ("<ns1:B>1</ns1:B>") && !sXml.contains ("<ns1:A>"));
    // The abstract element is replaced by a member of its substitution group
    sXml = _buildValid (aSchema, _path ("Head"), null);
    assertTrue (sXml, sXml.contains ("<ns1:Member>1</ns1:Member>"));
    // A required lax wildcard is filled with an element of another namespace
    sXml = _buildValid (aSchema, _path ("Ext"), null);
    assertTrue (sXml, sXml.contains ("<ns2:XmlPermWildcard/>") && sXml.contains ("xmlns:ns2=\"urn:xmlperm:wildcard\""));
  }

  @Test
  public void testUnsupported ()
  {
    final XsdSchema aSchema = _compile ();
    assertTrue (_buildError (aSchema, _path ("Strict"), null).contains ("processContents 'strict'"));
    assertTrue (_buildError (aSchema, _path ("Ref"), null).contains ("'IDREF'"));
    assertTrue (_buildError (aSchema, _path ("Tree"), null).contains ("deeper than"));
    assertTrue (_buildError (aSchema, _path ("Party", "Unknown"), null).contains ("'{urn:t}Unknown' is not declared in the content of '{urn:t}Party'"));
    assertTrue (_buildError (aSchema, _path ("Party"), new XsdName ("", "nope")).contains ("The attribute 'nope' is not declared"));
  }

  @Test
  public void testScopeAndOrder ()
  {
    final XsdSchema aSchema = _compile ();
    final Document aDoc = XmlPermDomReader.read (new StringSAXInputSource ("<Root xmlns='urn:t'/>"), new ErrorList ());
    final XmlPermXsdInstanceBuilder aBuilder = new XmlPermXsdInstanceBuilder (aSchema, aDoc.getDocumentElement ());
    final XsdComplexTypeView aRootType = (XsdComplexTypeView) aSchema.getView ().getElement (_name ("Root")).getType ();
    final XsdElementView aParty = XmlPermXsdInstanceBuilder.findChildDeclaration (aRootType, _name ("Party"));
    assertNotNull (aParty);
    // The default namespace in scope is used
    assertEquals ("<Party type=\"X\"><Name>xxxxx</Name></Party>", aBuilder.buildElement (aParty, List.of (), null));
    assertEquals (_path ("ID", "Opt", "Party", "A", "B", "Head", "Ext", "Strict", "Ref", "Tree"),
                  XmlPermXsdInstanceBuilder.getChildElementOrder (aRootType));
  }
}
