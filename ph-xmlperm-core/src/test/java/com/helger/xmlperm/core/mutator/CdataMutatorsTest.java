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

import org.junit.Test;

/**
 * Test class for {@link ToCdataMutator}, {@link ToTextMutator} and {@link SplitCdataMutator}.
 *
 * @author Philip Helger
 */
public final class CdataMutatorsTest
{
  @Test
  public void testToCdata ()
  {
    assertResults ("<r><?xmute mutator=\"to-cdata\"?><a>x &lt; y</a></r>", "<r><a><![CDATA[x < y]]></a></r>");
    // Text and CDATA children are merged into one CDATA section
    assertResults ("<r><?xmute mutator=\"to-cdata\"?><a>x<![CDATA[<y>]]>z</a></r>", "<r><a><![CDATA[x<y>z]]></a></r>");
    assertResults ("<r><a><?xmute mutator=\"to-cdata\" node=\"text\"?>t<b/></a></r>", "<r><a><![CDATA[t]]><b/></a></r>");
    // The serialiser splits a CDATA section that contains the end marker
    assertResults ("<r><?xmute mutator=\"to-cdata\"?><a>a]]&gt;b</a></r>", "<r><a><![CDATA[a]]]]><![CDATA[>b]]></a></r>");
    assertSingleError ("<r><?xmute mutator=\"to-cdata\"?><a><![CDATA[x]]></a></r>", "contains no text node");
    assertSingleError ("<r><?xmute mutator=\"to-cdata\"?><a>x<b/></a></r>", "without child elements");
    assertSingleError ("<r><?xmute mutator=\"to-cdata\" attribute=\"x\"?><a x=\"1\"/></r>", "cannot be applied to attribute");
  }

  @Test
  public void testToText ()
  {
    assertResults ("<r><?xmute mutator=\"to-text\"?><a><![CDATA[x < y]]></a></r>", "<r><a>x &lt; y</a></r>");
    assertResults ("<r><a><?xmute mutator=\"to-text\" node=\"cdata\"?><![CDATA[&]]><![CDATA[x]]></a></r>",
                   "<r><a>&amp;<![CDATA[x]]></a></r>");
    assertSingleError ("<r><?xmute mutator=\"to-text\"?><a>x</a></r>", "contains no CDATA section");
  }

  @Test
  public void testSplitCdata ()
  {
    assertResults ("<r><?xmute mutator=\"split-cdata\"?><a><![CDATA[abcd]]></a></r>",
                   "<r><a><![CDATA[ab]]><![CDATA[cd]]></a></r>");
    assertResults ("<r><a><?xmute mutator=\"split-cdata\" node=\"cdata\" at=\"1,3\"?><![CDATA[abcd]]></a></r>",
                   "<r><a><![CDATA[a]]><![CDATA[bcd]]></a></r>",
                   "<r><a><![CDATA[abc]]><![CDATA[d]]></a></r>");
    assertSingleError ("<r><?xmute mutator=\"split-cdata\" at=\"4\"?><a><![CDATA[abcd]]></a></r>",
                       "must be less than the CDATA length");
    assertSingleError ("<r><?xmute mutator=\"split-cdata\"?><a><![CDATA[a]]><![CDATA[b]]></a></r>",
                       "exactly one CDATA section");
    assertSingleError ("<r><?xmute mutator=\"split-cdata\"?><a><![CDATA[a]]></a></r>", "less than 2 characters");
  }

  @Test
  public void testSplitText ()
  {
    assertResults ("<r><?xmute mutator=\"split-text\"?><a>1234</a></r>",
                   "<r><a>12<!---->34</a></r>",
                   "<r><a>12<?split?>34</a></r>",
                   "<r><a>12<![CDATA[34]]></a></r>");
    assertResults ("<r><?xmute mutator=\"split-text\" at=\"1,3\" with=\"comment\"?><a>1234</a></r>",
                   "<r><a>1<!---->234</a></r>",
                   "<r><a>123<!---->4</a></r>");
    assertSingleError ("<r><?xmute mutator=\"split-text\"?><a>1</a></r>", "less than 2 characters");
    assertSingleError ("<r><?xmute mutator=\"split-text\"?><a><b/></a></r>", "contains no text node");
    assertSingleError ("<r><?xmute mutator=\"split-text\" at=\"4\"?><a>1234</a></r>", "must be less than the text length 4");
  }
}
