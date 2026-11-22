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

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xml.namespace.MapBasedNamespaceContext;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.api.IXPathEvaluator;

/**
 * The <code>recompute-xpath</code>/<code>recompute-value</code> pairs of a declaration. After the
 * variant was applied to a document copy, each value expression is evaluated on the mutated copy and
 * its string value written to the elements or attributes the xpath expression selects - pair by
 * pair, so a later pair sees the values of the earlier ones. Both expressions have the parent of the
 * declaration as context node, like <code>xpath</code>; the variable <code>$pi</code> is not
 * available, because the copy contains no declarations.
 *
 * @author Philip Helger
 */
final class XmlPermRecompute
{
  /** One pair of expressions. */
  record Pair (@NonNull String xpath, @NonNull String value)
  {}

  private final ICommonsList <Pair> m_aPairs;
  private final MapBasedNamespaceContext m_aNsCtx;
  private final Node m_aContext;
  private int [] m_aContextPath;

  XmlPermRecompute (@NonNull final List <Pair> aPairs, @NonNull final MapBasedNamespaceContext aNsCtx, @NonNull final Node aContext)
  {
    m_aPairs = new CommonsArrayList <> (aPairs);
    m_aNsCtx = aNsCtx;
    m_aContext = aContext;
  }

  /**
   * Remember the position of the context node. Called after the declarations were removed from the
   * analysed document.
   */
  void fixContextPath ()
  {
    m_aContextPath = TargetLocator.getPath (m_aContext);
  }

  /**
   * @return The context node in a copy of the analysed document. Must be called before a variant
   *         changes the copy.
   */
  @NonNull
  Node resolveContext (@NonNull final Document aCopy)
  {
    if (m_aContextPath == null)
      throw new IllegalStateException ("The context path was not fixed");
    return TargetLocator.resolvePath (aCopy, m_aContextPath);
  }

  @Nullable
  private static ICommonsList <Node> _selectWithJdk (@NonNull final XPath aXPath,
                                              @NonNull final String sExpression,
                                              @NonNull final Node aContext,
                                              @NonNull final Consumer <String> aErrorHandler)
  {
    try
    {
      final NodeList aNL = (NodeList) aXPath.evaluate (sExpression, aContext, XPathConstants.NODESET);
      final ICommonsList <Node> ret = new CommonsArrayList <> ();
      for (int i = 0; i < aNL.getLength (); ++i)
        if (aNL.item (i) != null)
          ret.add (aNL.item (i));
      return ret;
    }
    catch (final XPathExpressionException ex)
    {
      final Throwable aCause = ex.getCause () != null ? ex.getCause () : ex;
      aErrorHandler.accept ("Failed to evaluate the XPath expression '" + sExpression + "': " + aCause.getMessage ());
      return null;
    }
  }

  @Nullable
  private static String _evaluateWithJdk (@NonNull final XPath aXPath,
                                          @NonNull final String sExpression,
                                          @NonNull final Node aContext,
                                          @NonNull final Consumer <String> aErrorHandler)
  {
    try
    {
      return (String) aXPath.evaluate (sExpression, aContext, XPathConstants.STRING);
    }
    catch (final XPathExpressionException ex)
    {
      final Throwable aCause = ex.getCause () != null ? ex.getCause () : ex;
      aErrorHandler.accept ("Failed to evaluate the XPath expression '" + sExpression + "': " + aCause.getMessage ());
      return null;
    }
  }

  private static boolean _hasChildElement (@NonNull final Element aElement)
  {
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof Element)
        return true;
    return false;
  }

  /**
   * Apply all pairs to a mutated document copy.
   *
   * @param aContext
   *        The context node in the copy, from {@link #resolveContext(Document)}. May not be
   *        <code>null</code>.
   * @param aXPath31
   *        The evaluator for XPath 3.1, <code>null</code> for XPath 1.0 with the JDK.
   * @param aErrorHandler
   *        Receives the errors. May not be <code>null</code>.
   * @return One description per pair (<code>xpath = 'value'</code>), or <code>null</code> if an
   *         error was reported.
   */
  @Nullable
  ICommonsList <String> apply (@NonNull final Node aContext,
                               @Nullable final IXPathEvaluator aXPath31,
                               @NonNull final Consumer <String> aErrorHandler)
  {
    final Document aDoc = aContext instanceof final Document aContextDoc ? aContextDoc : aContext.getOwnerDocument ();
    final Map <String, String> aNamespaces = m_aNsCtx.getPrefixToNamespaceURIMap ();
    XPath aJdkXPath = null;
    if (aXPath31 == null)
    {
      aJdkXPath = XPathFactory.newDefaultInstance ().newXPath ();
      aJdkXPath.setNamespaceContext (m_aNsCtx);
    }

    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final Pair aPair : m_aPairs)
    {
      final List <Node> aTargets;
      final String sValue;
      if (aXPath31 != null)
      {
        // The XDM model is a snapshot - prepare it again, so that earlier pairs are visible
        final IXPathDocumentEvaluator aEvaluator = aXPath31.createForDocument (aDoc);
        aTargets = aEvaluator.selectNodes (aPair.xpath (), aContext, null, aNamespaces, aErrorHandler);
        sValue = aTargets == null ? null : aEvaluator.evaluateString (aPair.value (), aContext, null, aNamespaces, aErrorHandler);
      }
      else
      {
        aTargets = _selectWithJdk (aJdkXPath, aPair.xpath (), aContext, aErrorHandler);
        sValue = aTargets == null ? null : _evaluateWithJdk (aJdkXPath, aPair.value (), aContext, aErrorHandler);
      }
      if (aTargets == null || sValue == null)
        return null;
      if (aTargets.isEmpty ())
      {
        aErrorHandler.accept ("The expression '" + aPair.xpath () + "' of '" + CXmlPerm.KEY_RECOMPUTE_XPATH + "' selects no node");
        return null;
      }
      // All values are computed before anything is written
      for (final Node aTarget : aTargets)
        if (aTarget instanceof final Attr aAttr)
          aAttr.setValue (sValue);
        else
          if (aTarget instanceof final Element aElement)
          {
            if (_hasChildElement (aElement))
            {
              aErrorHandler.accept ("The element '" +
                                    aElement.getTagName () +
                                    "' selected by '" +
                                    aPair.xpath () +
                                    "' has child elements, so its value cannot be recomputed");
              return null;
            }
            aElement.setTextContent (sValue);
          }
          else
          {
            aErrorHandler.accept ("The expression '" +
                                  aPair.xpath () +
                                  "' of '" +
                                  CXmlPerm.KEY_RECOMPUTE_XPATH +
                                  "' selects a node that is neither an element nor an attribute");
            return null;
          }
      ret.add (aPair.xpath () + " = '" + sValue + "'");
    }
    return ret;
  }
}
