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
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSchemaSource;
import com.helger.xml.serialize.read.DOMReader;
import com.helger.xmlperm.api.SchemaElementInfo;

/**
 * Test class for class {@link XmlPermRepeatableElements}.
 *
 * @author Philip Helger
 */
public final class XmlPermRepeatableElementsTest
{
  private static final String SCHEMA = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' xmlns:t='urn:t'" +
                                       " targetNamespace='urn:t' elementFormDefault='qualified'>" +
                                       "<xs:element name='doc'><xs:complexType><xs:sequence>" +
                                       "<xs:element name='note' type='xs:string'/>" +
                                       "<xs:element name='line' maxOccurs='unbounded'><xs:complexType><xs:sequence>" +
                                       "<xs:element name='amount' type='xs:decimal'/>" +
                                       "<xs:element name='sub' type='xs:string' minOccurs='0' maxOccurs='150'/>" +
                                       "<xs:element name='tag' type='xs:string' minOccurs='0' maxOccurs='100'/>" +
                                       "</xs:sequence></xs:complexType></xs:element>" +
                                       "<xs:element name='end' type='xs:string'/>" +
                                       "</xs:sequence></xs:complexType></xs:element></xs:schema>";
  private static final String DOC = "<t:doc xmlns:t='urn:t'>\n" +
                                    "  <t:note>n</t:note>\n" +
                                    "  <t:line><t:amount>1</t:amount><t:sub>a</t:sub><t:sub>b</t:sub><t:tag>x</t:tag></t:line>\n" +
                                    "  <t:line><t:amount>2</t:amount></t:line>\n" +
                                    "  <t:end>e</t:end>\n" +
                                    "</t:doc>";

  @Test
  public void testRepeatable ()
  {
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (SCHEMA, null)), EXsdVersion.V10, null);
    final XmlPermXsdTypeSource aSource = new XmlPermXsdTypeSource (aSchema);
    final Document aDoc = DOMReader.readXMLDOM (DOC);
    assertNotNull (aDoc);

    final ICommonsList <String> aWarnings = new CommonsArrayList <> ();
    final ICommonsList <XmlPermRepeatableElements.Group> aGroups = XmlPermRepeatableElements.getAllRepeatable (aDoc,
                                                                                                              aSource,
                                                                                                              XmlPermRepeatableElements.DEFAULT_MIN_MAX_OCCURS,
                                                                                                              aWarnings::add);
    assertTrue (aWarnings.toString (), aWarnings.isEmpty ());
    // tag (maxOccurs 100) is not above the limit
    assertEquals (aGroups.toString (), 2, aGroups.size ());
    final XmlPermRepeatableElements.Group aLines = aGroups.get (0);
    assertEquals ("/t:doc/t:line", aLines.displayPath ());
    assertEquals (2, aLines.count ());
    assertEquals (SchemaElementInfo.UNBOUNDED, aLines.maxOccurs ());
    final XmlPermRepeatableElements.Group aSubs = aGroups.get (1);
    assertEquals ("/t:doc/t:line/t:sub", aSubs.displayPath ());
    assertEquals (2, aSubs.count ());
    assertEquals (150, aSubs.maxOccurs ());

    // 2 lines x 10, after the last line and before 'end'
    final Document aTen = XmlPermRepeatableElements.getRepeated (aDoc, aLines, 10);
    assertEquals (20, aTen.getDocumentElement ().getElementsByTagNameNS ("urn:t", "line").getLength ());
    assertEquals (20, XmlPermRepeatableElements.getCount (aTen, aLines));
    // The subs are copied with their lines
    assertEquals (20, XmlPermRepeatableElements.getCount (aTen, aSubs));
    assertEquals ("end", aTen.getDocumentElement ().getLastChild ().getPreviousSibling ().getLocalName ());
    // The copies alternate between the two lines
    assertEquals ("1", aTen.getDocumentElement ().getElementsByTagNameNS ("urn:t", "amount").item (2).getTextContent ());
    assertEquals ("2", aTen.getDocumentElement ().getElementsByTagNameNS ("urn:t", "amount").item (3).getTextContent ());
    // The original is unchanged
    assertEquals (2, aDoc.getDocumentElement ().getElementsByTagNameNS ("urn:t", "line").getLength ());

    // Capped by maxOccurs 150
    final Document aCapped = XmlPermRepeatableElements.getRepeated (aDoc, aSubs, 100);
    assertEquals (150, aCapped.getDocumentElement ().getElementsByTagNameNS ("urn:t", "sub").getLength ());
  }
}
