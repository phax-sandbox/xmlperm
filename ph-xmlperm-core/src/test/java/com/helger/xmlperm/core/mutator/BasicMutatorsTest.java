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

import static com.helger.xmlperm.core.XMLPermTestHelper.assertResults;
import static com.helger.xmlperm.core.XMLPermTestHelper.assertSingleError;

import org.junit.Test;

/**
 * Test class for {@link IdentityMutator}, {@link RemoveMutator} and {@link EmptyMutator}.
 *
 * @author Philip Helger
 */
public final class BasicMutatorsTest
{
  @Test
  public void testIdentity ()
  {
    assertResults ("<r>\n  <?xmute mutator=\"identity\"?>\n  <a>x</a>\n</r>", "<r>\n  <a>x</a>\n</r>");
    // Alias and XMLPerm specific processing instruction target
    assertResults ("<r><?xmlperm mutator=\"noop\"?><a/></r>", "<r><a/></r>");
    // Mutator names are case insensitive
    assertResults ("<r><?xmute mutator=\"IDENTITY\"?><a/></r>", "<r><a/></r>");
  }

  @Test
  public void testRemoveElement ()
  {
    // The whitespace before the removed element is removed as well
    assertResults ("<r>\n  <?xmute mutator=\"remove\"?>\n  <a>x</a>\n</r>", "<r>\n</r>");
    assertResults ("<r>\n  <a/>\n  <?xmute mutator=\"remove\"?>\n  <b/>\n  <c/>\n</r>", "<r>\n  <a/>\n  <c/>\n</r>");
    // The target is the next sibling element, skipping text and comments
    assertResults ("<r><?xmute mutator=\"remove\"?>text<!--c--><a/><b/></r>", "<r>text<!--c--><b/></r>");
    // Each node selected by an XPath is a separate target
    assertResults ("<r><?xmute mutator=\"remove\" xpath=\"b\"?><a/><b>1</b><b>2</b></r>",
                   "<r><a/><b>2</b></r>",
                   "<r><a/><b>1</b></r>");
    // XPath relative to the declaration
    assertResults ("<r><?xmute mutator=\"remove\" xpath=\"$pi/following-sibling::*[2]\"?><a/><b/><c/></r>",
                   "<r><a/><c/></r>");
    assertSingleError ("<?xmute mutator=\"remove\"?><r/>", "root element cannot be removed");
  }

  @Test
  public void testRemoveAttribute ()
  {
    assertResults ("<r><?xmute mutator=\"remove\" attribute=\"x\"?><a x=\"1\" y=\"2\"/></r>", "<r><a y=\"2\"/></r>");
    // One target per attribute
    assertResults ("<r><?xmute mutator=\"remove\" attribute=\"x\" attribute=\"y\"?><a x=\"1\" y=\"2\"/></r>",
                   "<r><a y=\"2\"/></r>",
                   "<r><a x=\"1\"/></r>");
    // Prefixed attribute name, resolved at the declaration
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"remove\" attribute=\"p:x\"?><a p:x=\"1\" x=\"2\"/></r>",
                   "<r xmlns:p=\"urn:p\"><a x=\"2\"/></r>");
    // An attribute selected via XPath
    assertResults ("<r><?xmute mutator=\"remove\" xpath=\"a/@x\"?><a x=\"1\"/></r>", "<r><a/></r>");
    assertSingleError ("<r><?xmute mutator=\"remove\" attribute=\"zz\"?><a/></r>", "does not exist");
  }

  @Test
  public void testRemoveOtherNodes ()
  {
    assertResults ("<r><a><?xmute mutator=\"remove\" node=\"text\"?>Hello<b/></a></r>", "<r><a><b/></a></r>");
    assertResults ("<r>\n  <?xmute mutator=\"remove\" node=\"comment\"?>\n  <!-- c -->\n  <a/>\n</r>",
                   "<r>\n  <a/>\n</r>");
    assertResults ("<r><a><?xmute mutator=\"remove\" node=\"cdata\"?><![CDATA[x]]></a></r>", "<r><a/></r>");
  }

  @Test
  public void testEmpty ()
  {
    assertResults ("<r><?xmute mutator=\"empty\"?><a x=\"1\">t<b/><!--c--></a></r>", "<r><a x=\"1\"/></r>");
    // Namespace declarations are kept
    assertResults ("<r><?xmute mutator=\"empty\" remove-attributes?><a xmlns:p=\"urn:p\" x=\"1\" p:y=\"2\">t</a></r>",
                   "<r><a xmlns:p=\"urn:p\"/></r>");
    assertResults ("<r><?xmute mutator=\"empty\" attribute=\"x\"?><a x=\"1\"/></r>", "<r><a x=\"\"/></r>");
    assertResults ("<r><?xmute mutator=\"empty\" node=\"comment\"?><!--c--></r>", "<r><!----></r>");
    assertResults ("<r><a><?xmute mutator=\"empty\" node=\"text\"?>Hello<b/></a></r>", "<r><a><b/></a></r>");
    // The JDK serialiser does not write an empty CDATA section
    assertResults ("<r><a><?xmute mutator=\"empty\" node=\"cdata\"?><![CDATA[x]]></a></r>", "<r><a/></r>");
    assertSingleError ("<r><?xmute mutator=\"empty\" attribute=\"x\" remove-attributes?><a x=\"1\"/></r>",
                       "can only be used for elements");
  }
}
