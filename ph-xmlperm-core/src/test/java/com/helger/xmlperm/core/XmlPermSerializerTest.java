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
package com.helger.xmlperm.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Test class for class {@link XmlPermSerializer} and {@link XmlPermDomWriter}.
 *
 * @author Philip Helger
 */
public final class XmlPermSerializerTest
{
  private static final String XML_DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";

  @NonNull
  private static Document _parse (@NonNull final String sXML)
  {
    final XmlPermAnalysis aAnalysis = new XmlPermEngine ().analyze (sXML.getBytes (StandardCharsets.UTF_8), "test");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    return aAnalysis.getDocument ();
  }

  private static void _assertSerialised (@NonNull final String sExpected, @NonNull final Document aDoc)
  {
    assertEquals (XML_DECL + sExpected + "\n", XmlPermSerializer.getAsString (aDoc));
  }

  @Test
  public void testTopLevelNodes ()
  {
    _assertSerialised ("<!-- c -->\n<?pi data?>\n<r/>\n<!--after-->",
                       _parse ("<?xml version='1.0'?><!-- c --><?pi data?><r></r><!--after-->"));
  }

  @Test
  public void testTextEscaping ()
  {
    final Document aDoc = _parse ("<r/>");
    aDoc.getDocumentElement ().setTextContent ("a&b<c>d\re\u0085f\u007Fg😀h€ä]]>\t\n");
    _assertSerialised ("<r>a&amp;b&lt;c&gt;d&#13;e&#133;f&#127;g&#128512;h€ä]]&gt;\t\n</r>", aDoc);
  }

  @Test
  public void testAttributeEscaping ()
  {
    final Document aDoc = _parse ("<r/>");
    aDoc.getDocumentElement ().setAttribute ("a", "q\"\t\n\r<&>'\u0085😀");
    _assertSerialised ("<r a=\"q&quot;&#9;&#10;&#13;&lt;&amp;&gt;'&#133;&#128512;\"/>", aDoc);
  }

  @Test
  public void testCdataCommentPi ()
  {
    final Document aDoc = _parse ("<r><a/><b/><c/></r>");
    final Element eA = (Element) aDoc.getDocumentElement ().getFirstChild ();
    eA.appendChild (aDoc.createCDATASection ("x]]>y<&"));
    final Element eB = (Element) eA.getNextSibling ();
    // Empty CDATA sections and empty text nodes are not written
    eB.appendChild (aDoc.createCDATASection (""));
    eB.appendChild (aDoc.createTextNode (""));
    final Element eC = (Element) eB.getNextSibling ();
    eC.appendChild (aDoc.createComment (" <&> "));
    eC.appendChild (aDoc.createProcessingInstruction ("p", ""));
    eC.appendChild (aDoc.createProcessingInstruction ("q", "d <&>"));
    _assertSerialised ("<r><a><![CDATA[x]]]]><![CDATA[>y<&]]></a><b/><c><!-- <&> --><?p?><?q d <&>?></c></r>", aDoc);
  }

  @Test
  public void testNamespaceDeclarations ()
  {
    // Namespace declarations before attributes, the namespace of the document element first,
    // redundant declarations dropped
    _assertSerialised ("<b:r xmlns:b=\"urn:b\" xmlns=\"urn:d\" xmlns:a=\"urn:a\" a:x=\"1\" y=\"2\"><e/><a:e/></b:r>",
                       _parse ("<b:r y='2' a:x='1' xmlns:a='urn:a' xmlns='urn:d' xmlns:b='urn:b'><e xmlns='urn:d'/><a:e/></b:r>"));
  }

  @Test
  public void testNamespaceFixUp ()
  {
    final Document aDoc = _parse ("<r xmlns='urn:d' xmlns:a='urn:a'><x/></r>");
    final Element eRoot = aDoc.getDocumentElement ();

    // Undeclared prefix
    eRoot.appendChild (aDoc.createElementNS ("urn:q", "q:e"));
    // Element without namespace inside a default namespace
    eRoot.appendChild (aDoc.createElementNS (null, "n"));
    // Undeclared attribute namespace
    final Element eAttr = aDoc.createElementNS ("urn:d", "f");
    eAttr.setAttributeNS ("urn:z", "z:at", "1");
    eRoot.appendChild (eAttr);
    _assertSerialised ("<r xmlns=\"urn:d\" xmlns:a=\"urn:a\"><x/><q:e xmlns:q=\"urn:q\"/><n xmlns=\"\"/><f xmlns:z=\"urn:z\" z:at=\"1\"/></r>",
                       aDoc);
  }

  @Test
  public void testNamespaceConflicts ()
  {
    final Document aDoc = _parse ("<r xmlns:a='urn:a'>" +
                                  "<a:x xmlns:a='urn:old'><a:c/></a:x>" +
                                  "<a:y a:at='1'/>" +
                                  "<a:z xmlns:a='urn:old' a:at='1'/>" +
                                  "</r>");
    final Element eRoot = aDoc.getDocumentElement ();
    final Element eX = (Element) eRoot.getFirstChild ();
    final Element eY = (Element) eX.getNextSibling ();
    final Element eZ = (Element) eY.getNextSibling ();

    // The declaration on the element itself is changed, the child declares its namespace again
    aDoc.renameNode (eX, "urn:new", "a:x");
    // The attribute uses the inherited binding of the prefix, so the element needs a new prefix
    aDoc.renameNode (eY, "urn:new", "a:y");
    // The attribute uses the binding declared on the element, so the element needs a new prefix
    aDoc.renameNode (eZ, "urn:new", "a:z");
    _assertSerialised ("<r xmlns:a=\"urn:a\">" +
                       "<a:x xmlns:a=\"urn:new\"><a:c xmlns:a=\"urn:old\"/></a:x>" +
                       "<ns0:y a:at=\"1\" xmlns:ns0=\"urn:new\"/>" +
                       "<ns0:z xmlns:a=\"urn:old\" a:at=\"1\" xmlns:ns0=\"urn:new\"/>" +
                       "</r>",
                       aDoc);
  }

  @Test
  public void testLargeText ()
  {
    // Larger than the internal buffer
    final Document aDoc = _parse ("<r/>");
    final String sText = "0123456789&".repeat (5000);
    aDoc.getDocumentElement ().setTextContent (sText);
    _assertSerialised ("<r>" + sText.replace ("&", "&amp;") + "</r>", aDoc);
  }
}
