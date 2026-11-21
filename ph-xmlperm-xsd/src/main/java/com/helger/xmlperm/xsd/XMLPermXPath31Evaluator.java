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

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xdm.IXdmItem;
import com.helger.phoxtrot.xdm.IXdmNode;
import com.helger.phoxtrot.xdm.XdmQName;
import com.helger.phoxtrot.xdm.bridge.DomNodeMapping;
import com.helger.phoxtrot.xdm.bridge.DomToXdm;
import com.helger.phoxtrot.xpath.CompiledXPath;
import com.helger.phoxtrot.xpath.XPathCompiler;
import com.helger.phoxtrot.xpath.XPathException;
import com.helger.phoxtrot.xpath.context.DynamicContext;
import com.helger.phoxtrot.xpath.context.StaticContext;
import com.helger.phoxtrot.xpath.value.XdmSequence;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.api.IXPathEvaluator;

/**
 * Evaluates the <code>xpath</code> key as XPath 3.1 with phoxtrot. The analysed DOM is converted
 * once per document into the XDM model, with a mapping back to the DOM nodes. The default
 * namespace in scope at the declaration is the default element namespace, so unprefixed element
 * names select elements in that namespace. <code>doc()</code>, <code>unparsed-text()</code> and
 * the like find no resources. Adjacent text and CDATA nodes are one text node in XDM; it maps back
 * to the first DOM node.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XMLPermXPath31Evaluator implements IXPathEvaluator
{
  private static final XdmQName VAR_PI = new XdmQName ("pi");

  /**
   * Constructor
   */
  public XMLPermXPath31Evaluator ()
  {}

  @NonNull
  private static Map <Node, IXdmNode> _createReverseMapping (@NonNull final DomNodeMapping aMapping)
  {
    // DOM nodes are compared by identity
    final Map <Node, IXdmNode> ret = new IdentityHashMap <> ();
    final Deque <IXdmNode> aStack = new ArrayDeque <> ();
    aStack.push (aMapping.getXdmNode ());
    while (!aStack.isEmpty ())
    {
      final IXdmNode aNode = aStack.pop ();
      final Node aDomNode = aMapping.getDomNode (aNode);
      if (aDomNode != null)
        ret.putIfAbsent (aDomNode, aNode);
      for (int i = 0; i < aNode.getAttributeCount (); ++i)
        aStack.push (aNode.getAttributeAtIndex (i));
      for (int i = 0; i < aNode.getChildCount (); ++i)
        aStack.push (aNode.getChildAtIndex (i));
    }
    return ret;
  }

  @Nullable
  private static List <Node> _selectNodes (@NonNull final DomNodeMapping aMapping,
                                           @NonNull final Map <Node, IXdmNode> aReverse,
                                           @NonNull final String sExpression,
                                           @NonNull final Node aContextNode,
                                           @NonNull final ProcessingInstruction aDeclaration,
                                           @NonNull final Map <String, String> aNamespaces,
                                           @NonNull final Consumer <String> aErrorHandler)
  {
    final StaticContext aStaticCtx = new StaticContext ();
    for (final Map.Entry <String, String> aEntry : aNamespaces.entrySet ())
      if (XMLConstants.DEFAULT_NS_PREFIX.equals (aEntry.getKey ()))
        aStaticCtx.setDefaultElementNamespace (aEntry.getValue ());
      else
        aStaticCtx.declareNamespace (aEntry.getKey (), aEntry.getValue ());
    aStaticCtx.declareVariable (VAR_PI);

    final IXdmNode aXdmContext = aReverse.get (aContextNode);
    final IXdmNode aXdmDeclaration = aReverse.get (aDeclaration);
    if (aXdmContext == null || aXdmDeclaration == null)
      throw new IllegalStateException ("The declaration is not part of the prepared document");

    final XdmSequence aResult;
    try
    {
      final CompiledXPath aXPath = XPathCompiler.compile (sExpression, aStaticCtx);
      aResult = aXPath.evaluate (new DynamicContext (aStaticCtx).withFocus (aXdmContext, 1, 1)
                                                                .withVariable (VAR_PI, XdmSequence.of (aXdmDeclaration)));
    }
    catch (final XPathException ex)
    {
      aErrorHandler.accept ("Failed to evaluate the XPath 3.1 expression '" + sExpression + "': " + ex.getMessage ());
      return null;
    }

    final ICommonsList <Node> ret = new CommonsArrayList <> ();
    final Set <Node> aSeen = Collections.newSetFromMap (new IdentityHashMap <> ());
    for (final IXdmItem aItem : aResult)
    {
      if (!(aItem instanceof final IXdmNode aNode))
      {
        aErrorHandler.accept ("The XPath 3.1 expression '" + sExpression + "' returns an item that is not a node");
        return null;
      }
      final Node aDomNode = aMapping.getDomNode (aNode);
      if (aDomNode == null)
      {
        aErrorHandler.accept ("The XPath 3.1 expression '" + sExpression + "' returns a node that is not part of the document");
        return null;
      }
      if (aSeen.add (aDomNode))
        ret.add (aDomNode);
    }
    return ret;
  }

  @NonNull
  public IXPathDocumentEvaluator createForDocument (@NonNull final Document aDoc)
  {
    final DomNodeMapping aMapping = DomToXdm.convertWithMapping (aDoc, null);
    final Map <Node, IXdmNode> aReverse = _createReverseMapping (aMapping);
    return (sExpression, aContextNode, aDeclaration, aNamespaces, aErrorHandler) -> _selectNodes (aMapping,
                                                                                                  aReverse,
                                                                                                  sExpression,
                                                                                                  aContextNode,
                                                                                                  aDeclaration,
                                                                                                  aNamespaces,
                                                                                                  aErrorHandler);
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).getToString ();
  }
}
