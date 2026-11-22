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
import com.helger.phoxtrot.xpath.ops.Atomizer;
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
public final class XmlPermXPath31Evaluator implements IXPathEvaluator
{
  private static final XdmQName VAR_PI = new XdmQName ("pi");

  /**
   * Constructor
   */
  public XmlPermXPath31Evaluator ()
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

  /**
   * @return The result of the expression, or <code>null</code> if an error was reported.
   */
  @Nullable
  private static XdmSequence _evaluate (@NonNull final Map <Node, IXdmNode> aReverse,
                                        @NonNull final String sExpression,
                                        @NonNull final Node aContextNode,
                                        @Nullable final ProcessingInstruction aDeclaration,
                                        @NonNull final Map <String, String> aNamespaces,
                                        @NonNull final Consumer <String> aErrorHandler)
  {
    final StaticContext aStaticCtx = new StaticContext ();
    for (final Map.Entry <String, String> aEntry : aNamespaces.entrySet ())
      if (XMLConstants.DEFAULT_NS_PREFIX.equals (aEntry.getKey ()))
        aStaticCtx.setDefaultElementNamespace (aEntry.getValue ());
      else
        aStaticCtx.declareNamespace (aEntry.getKey (), aEntry.getValue ());
    if (aDeclaration != null)
      aStaticCtx.declareVariable (VAR_PI);

    final IXdmNode aXdmContext = aReverse.get (aContextNode);
    final IXdmNode aXdmDeclaration = aDeclaration == null ? null : aReverse.get (aDeclaration);
    if (aXdmContext == null || (aDeclaration != null && aXdmDeclaration == null))
      throw new IllegalStateException ("The context node or the declaration is not part of the prepared document");

    try
    {
      final CompiledXPath aXPath = XPathCompiler.compile (sExpression, aStaticCtx);
      DynamicContext aDynCtx = new DynamicContext (aStaticCtx).withFocus (aXdmContext, 1, 1);
      if (aXdmDeclaration != null)
        aDynCtx = aDynCtx.withVariable (VAR_PI, XdmSequence.of (aXdmDeclaration));
      return aXPath.evaluate (aDynCtx);
    }
    catch (final XPathException ex)
    {
      aErrorHandler.accept ("Failed to evaluate the XPath 3.1 expression '" + sExpression + "': " + ex.getMessage ());
      return null;
    }
  }

  @Nullable
  private static List <Node> _selectNodes (@NonNull final DomNodeMapping aMapping,
                                           @NonNull final Map <Node, IXdmNode> aReverse,
                                           @NonNull final String sExpression,
                                           @NonNull final Node aContextNode,
                                           @Nullable final ProcessingInstruction aDeclaration,
                                           @NonNull final Map <String, String> aNamespaces,
                                           @NonNull final Consumer <String> aErrorHandler)
  {
    final XdmSequence aResult = _evaluate (aReverse, sExpression, aContextNode, aDeclaration, aNamespaces, aErrorHandler);
    if (aResult == null)
      return null;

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

  @Nullable
  private static String _evaluateString (@NonNull final Map <Node, IXdmNode> aReverse,
                                         @NonNull final String sExpression,
                                         @NonNull final Node aContextNode,
                                         @Nullable final ProcessingInstruction aDeclaration,
                                         @NonNull final Map <String, String> aNamespaces,
                                         @NonNull final Consumer <String> aErrorHandler)
  {
    final XdmSequence aResult = _evaluate (aReverse, sExpression, aContextNode, aDeclaration, aNamespaces, aErrorHandler);
    if (aResult == null)
      return null;
    if (aResult.size () != 1)
    {
      aErrorHandler.accept ("The XPath 3.1 expression '" + sExpression + "' returns " + aResult.size () + " items instead of one");
      return null;
    }
    try
    {
      return Atomizer.getStringValue (aResult.getFirst ());
    }
    catch (final XPathException ex)
    {
      aErrorHandler.accept ("The result of the XPath 3.1 expression '" + sExpression + "' has no string value: " + ex.getMessage ());
      return null;
    }
  }

  @NonNull
  public IXPathDocumentEvaluator createForDocument (@NonNull final Document aDoc)
  {
    final DomNodeMapping aMapping = DomToXdm.convertWithMapping (aDoc, null);
    final Map <Node, IXdmNode> aReverse = _createReverseMapping (aMapping);
    return new IXPathDocumentEvaluator ()
    {
      @Nullable
      public List <Node> selectNodes (@NonNull final String sExpression,
                                      @NonNull final Node aContextNode,
                                      @Nullable final ProcessingInstruction aDeclaration,
                                      @NonNull final Map <String, String> aNamespaces,
                                      @NonNull final Consumer <String> aErrorHandler)
      {
        return _selectNodes (aMapping, aReverse, sExpression, aContextNode, aDeclaration, aNamespaces, aErrorHandler);
      }

      @Nullable
      public String evaluateString (@NonNull final String sExpression,
                                    @NonNull final Node aContextNode,
                                    @Nullable final ProcessingInstruction aDeclaration,
                                    @NonNull final Map <String, String> aNamespaces,
                                    @NonNull final Consumer <String> aErrorHandler)
      {
        return _evaluateString (aReverse, sExpression, aContextNode, aDeclaration, aNamespaces, aErrorHandler);
      }
    };
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).getToString ();
  }
}
