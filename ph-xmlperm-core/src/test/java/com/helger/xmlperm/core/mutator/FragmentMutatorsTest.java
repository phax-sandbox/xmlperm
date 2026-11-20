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
 * Test class for {@link RenameMutator}, {@link InsertMutator}, {@link ReplaceMutator},
 * {@link WrapMutator}, {@link UnwrapMutator} and {@link AlternativeMutator}.
 *
 * @author Philip Helger
 */
public final class FragmentMutatorsTest
{
  @Test
  public void testRenameElement ()
  {
    // Unprefixed names are in the default namespace in scope
    assertResults ("<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><?xmute mutator=\"rename\" name=\"b,p:c\"?><a>x</a></r>",
                   "<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><b>x</b></r>",
                   "<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><p:c>x</p:c></r>");
    assertResults ("<r xmlns=\"urn:d\"><?xmute mutator=\"rename\" namespace=\"urn:x\" no-namespace?><a><b/></a></r>",
                   "<r xmlns=\"urn:d\"><a xmlns=\"urn:x\"><b xmlns=\"urn:d\"/></a></r>",
                   "<r xmlns=\"urn:d\"><a xmlns=\"\"><b xmlns=\"urn:d\"/></a></r>");
    // The root element can be renamed
    assertResults ("<?xmute mutator=\"rename\" name=\"s\"?><r><a/></r>", "<s><a/></s>");
    assertSingleError ("<r><?xmute mutator=\"rename\" name=\"q:b\"?><a/></r>", "prefix 'q' of name 'q:b' is not bound");
    assertSingleError ("<r><?xmute mutator=\"rename\" name=\"1b\"?><a/></r>", "is not a valid XML name");
    assertSingleError ("<r><?xmute mutator=\"rename\"?><a/></r>", "At least one of the keys");
  }

  @Test
  public void testRenameAttribute ()
  {
    assertResults ("<r><?xmute mutator=\"rename\" attribute=\"x\" name=\"y\" namespace=\"urn:x\"?><a x=\"1\"/></r>",
                   "<r><a y=\"1\"/></r>",
                   "<r><a xmlns:ns0=\"urn:x\" ns0:x=\"1\"/></r>");
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"rename\" attribute=\"p:x\" no-namespace?><a p:x=\"1\"/></r>",
                   "<r xmlns:p=\"urn:p\"><a x=\"1\"/></r>");
    assertSingleError ("<r><?xmute mutator=\"rename\" attribute=\"x\" name=\"y\"?><a x=\"1\" y=\"2\"/></r>",
                       "because that attribute already exists");
  }

  @Test
  public void testInsertElement ()
  {
    assertResults ("<r>\n  <?xmute mutator=\"insert\" xml=\"<n>1</n>\" position=\"after,before\"?>\n  <a/>\n</r>",
                   "<r>\n  <a/>\n  <n>1</n>\n</r>",
                   "<r>\n  <n>1</n>\n  <a/>\n</r>");
    assertResults ("<r><?xmute mutator=\"insert\" xml=\"<n/>\" position=\"first-child,last-child\"?><a>x</a></r>",
                   "<r><a><n/>x</a></r>",
                   "<r><a>x<n/></a></r>");
    // Fragments use the namespaces in scope at the declaration
    assertResults ("<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><?xmute mutator=\"add\" xml=\"<p:n/>\" xml=\"<n/>\"?><a/></r>",
                   "<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><a/><p:n/></r>",
                   "<r xmlns=\"urn:d\" xmlns:p=\"urn:p\"><a/><n/></r>");
    // Any content is allowed in a fragment
    assertResults ("<r><?xmute mutator=\"insert\" xml=\"t<!--c--><![CDATA[<]]>\"?><a/></r>",
                   "<r><a/>t<!--c--><![CDATA[<]]></r>");
    // Relative to a comment
    assertResults ("<r><?xmute mutator=\"insert\" node=\"comment\" xml=\"<n/>\" position=\"before\"?><!--c--></r>",
                   "<r><n/><!--c--></r>");
    assertSingleError ("<r><?xmute mutator=\"insert\" xml=\"<n>\"?><a/></r>", "is not well-formed");
    assertSingleError ("<?xmute mutator=\"insert\" xml=\"<n/>\"?><r/>", "Nothing can be inserted 'after' the root element");
    assertSingleError ("<r><?xmute mutator=\"insert\" xml=\"<n/>\" position=\"first-child\" node=\"comment\"?><!--c--></r>",
                       "requires an element target");
    assertSingleError ("<r><?xmute mutator=\"insert\"?><a/></r>", "The key 'xml' is required");
  }

  @Test
  public void testInsertAttribute ()
  {
    assertResults ("<r><?xmute mutator=\"add\" attribute=\"x\" value=\"1\" value=\"a,b\"?><a/></r>",
                   "<r><a x=\"1\"/></r>",
                   "<r><a x=\"a,b\"/></r>");
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"add\" attribute=\"p:x\"?><a/></r>",
                   "<r xmlns:p=\"urn:p\"><a p:x=\"\"/></r>");
    assertSingleError ("<r><?xmute mutator=\"add\" attribute=\"x\"?><a x=\"1\"/></r>", "already exists");
    assertSingleError ("<r><?xmute mutator=\"add\" attribute=\"x\" xml=\"<a/>\"?><a/></r>", "cannot be used for attributes");
    assertSingleError ("<r><?xmute mutator=\"add\" value=\"1\" xml=\"<a/>\"?><a/></r>", "can only be used for attributes");
  }

  @Test
  public void testReplace ()
  {
    assertResults ("<r><?xmute mutator=\"replace\" xml=\"<b/>\" xml=\"text\"?><a/></r>", "<r><b/></r>", "<r>text</r>");
    assertResults ("<r><?xmute mutator=\"replace\" node=\"comment\" xml=\"<b/>\"?><!--c--></r>", "<r><b/></r>");
    // The root element can be replaced by a single element
    assertResults ("<!--top--><?xmute mutator=\"replace\" xml=\" <s><t/></s> \"?><r/>", "<!--top-->\n<s><t/></s>");
    assertSingleError ("<?xmute mutator=\"replace\" xml=\"<s/><t/>\"?><r/>", "can only be replaced by exactly one element");
  }

  @Test
  public void testWrapAndUnwrap ()
  {
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"wrap\" name=\"w, p:w\"?><a/></r>",
                   "<r xmlns:p=\"urn:p\"><w><a/></w></r>",
                   "<r xmlns:p=\"urn:p\"><p:w><a/></p:w></r>");
    assertResults ("<?xmute mutator=\"wrap\" name=\"w\"?><r/>", "<w><r/></w>");
    assertResults ("<r><?xmute mutator=\"unwrap\"?><a x=\"1\">t<b/></a></r>", "<r>t<b/></r>");
    assertSingleError ("<?xmute mutator=\"unwrap\"?><r><a/></r>", "root element cannot be unwrapped");
  }

  @Test
  public void testAlternative ()
  {
    assertResults ("<r>\n  <?xmute mutator=\"alternative\"?>\n  <a>\n    <!--<b/>-->\n    <!--<c>1</c>-->\n    x\n  </a>\n</r>",
                   "<r>\n  <b/>\n</r>",
                   "<r>\n  <c>1</c>\n</r>");
    assertSingleError ("<r><?xmute mutator=\"alternative\"?><a>x</a></r>", "contains no comment");
    assertSingleError ("<r><?xmute mutator=\"alternative\"?><a><!--<b>--></a></r>", "is not well-formed");
  }
}
