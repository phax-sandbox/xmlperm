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
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xml.namespace.MapBasedNamespaceContext;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.api.MutationParameters;

/**
 * Resolves the targets of a mutation declaration in the original document.
 * <p>
 * The rules are:
 * <ul>
 * <li>Without <code>xpath</code>, the target is the first following sibling of the declaration of
 * the kind given by <code>node</code>: <code>element</code> (the default), <code>text</code> (a
 * text node that is not whitespace-only), <code>cdata</code> or <code>comment</code>.</li>
 * <li>With <code>xpath</code>, the expression is evaluated with the parent of the declaration as
 * context node (the document for a declaration outside the root element) and the variable
 * <code>$pi</code> bound to the declaration itself: as XPath 1.0 with the JDK, or with a
 * {@link IXPathDocumentEvaluator} for another version. Prefixes are resolved with the namespace
 * declarations in scope at the declaration (XPath 3.1 also uses the default namespace for
 * unprefixed element names). Each selected node is a separate target; it
 * must be an element, attribute, text node, CDATA section or comment.</li>
 * <li>With <code>attribute</code>, the targets are the attributes of that name on the element(s)
 * selected by the rules above. The key may be repeated for several attributes. An unprefixed name
 * means an attribute without namespace.</li>
 * </ul>
 *
 * @author Philip Helger
 */
@Immutable
public final class TargetResolver
{
  /** The name of the XPath variable that refers to the declaration */
  public static final String XPATH_VARIABLE_PI = "pi";

  private TargetResolver ()
  {}

  private static boolean _isOfKind (@NonNull final Node aNode, @NonNull final EMutationTargetType eKind)
  {
    return switch (eKind)
    {
      case ELEMENT -> aNode instanceof Element;
      case TEXT -> aNode instanceof Text && !(aNode instanceof CDATASection) && !XmlPermDomHelper.isWhitespaceText (aNode);
      case CDATA -> aNode instanceof CDATASection;
      case COMMENT -> aNode instanceof Comment;
      case ATTRIBUTE -> false;
    };
  }

  @Nullable
  private static ICommonsList <Node> _evaluateXPath (@NonNull final ProcessingInstruction aPi,
                                                     @NonNull final String sXPath,
                                                     @NonNull final NamespaceContext aNsCtx,
                                                     @NonNull final Consumer <String> aErrorHandler)
  {
    final XPath aXPath = XPathFactory.newDefaultInstance ().newXPath ();
    aXPath.setNamespaceContext (aNsCtx);
    aXPath.setXPathVariableResolver (aVarName -> XMLConstants.NULL_NS_URI.equals (aVarName.getNamespaceURI ()) &&
                                                 XPATH_VARIABLE_PI.equals (aVarName.getLocalPart ()) ? aPi : null);
    try
    {
      final NodeList aNL = (NodeList) aXPath.evaluate (sXPath, aPi.getParentNode (), XPathConstants.NODESET);
      final ICommonsList <Node> ret = new CommonsArrayList <> (aNL.getLength ());
      for (int i = 0; i < aNL.getLength (); ++i)
      {
        final Node aNode = aNL.item (i);
        // The JDK returns null for some nodes that are not part of the XPath data model
        if (aNode != null)
          ret.add (aNode);
      }
      return ret;
    }
    catch (final XPathExpressionException ex)
    {
      final Throwable aCause = ex.getCause () != null ? ex.getCause () : ex;
      aErrorHandler.accept ("Failed to evaluate the XPath expression '" + sXPath + "': " + aCause.getMessage ());
      return null;
    }
  }

  /**
   * Resolve all targets of a declaration.
   *
   * @param aPi
   *        The declaration processing instruction. May not be <code>null</code>.
   * @param aParams
   *        The parsed declaration parameters. May not be <code>null</code>.
   * @param aNsCtx
   *        The namespace bindings in scope at the declaration. May not be <code>null</code>.
   * @param aXPathEvaluator
   *        Provides the evaluator for the <code>xpath</code> key if the document uses another
   *        version than XPath 1.0. May be <code>null</code> for XPath 1.0 with the JDK.
   * @param aErrorHandler
   *        Receives all resolution errors. May not be <code>null</code>.
   * @return The targets in document order, or <code>null</code> if an error occurred. Never empty.
   */
  @Nullable
  @ReturnsMutableCopy
  public static ICommonsList <MutationTarget> resolve (@NonNull final ProcessingInstruction aPi,
                                                       @NonNull final MutationParameters aParams,
                                                       @NonNull final MapBasedNamespaceContext aNsCtx,
                                                       @Nullable final Supplier <IXPathDocumentEvaluator> aXPathEvaluator,
                                                       @NonNull final Consumer <String> aErrorHandler)
  {
    final String sXPath = aParams.getFirst (CXmlPerm.KEY_XPATH);
    final String sNode = aParams.getFirst (CXmlPerm.KEY_NODE);
    final ICommonsList <String> aAttrNames = aParams.getAll (CXmlPerm.KEY_ATTRIBUTE);

    // Determine the kind of node to select
    EMutationTargetType eKind = EMutationTargetType.ELEMENT;
    if (sNode != null)
    {
      eKind = EMutationTargetType.getFromIDOrNull (sNode);
      if (eKind == null || eKind == EMutationTargetType.ATTRIBUTE)
      {
        aErrorHandler.accept ("Invalid value '" + sNode + "' of key '" + CXmlPerm.KEY_NODE +
                              "'. Allowed are 'element', 'text', 'cdata' and 'comment'");
        return null;
      }
      if (sXPath != null)
      {
        aErrorHandler.accept ("The keys '" + CXmlPerm.KEY_NODE + "' and '" + CXmlPerm.KEY_XPATH + "' cannot be combined");
        return null;
      }
      if (aAttrNames.isNotEmpty () && eKind != EMutationTargetType.ELEMENT)
      {
        aErrorHandler.accept ("The key '" + CXmlPerm.KEY_ATTRIBUTE + "' requires an element, but '" +
                              CXmlPerm.KEY_NODE + "' selects '" + sNode + "'");
        return null;
      }
    }

    // Select the base nodes
    final ICommonsList <Node> aBaseNodes;
    if (sXPath != null)
    {
      if (aXPathEvaluator != null)
      {
        final List <Node> aSelected = aXPathEvaluator.get ()
                                                     .selectNodes (sXPath,
                                                                   aPi.getParentNode (),
                                                                   aPi,
                                                                   aNsCtx.getPrefixToNamespaceURIMap (),
                                                                   aErrorHandler);
        if (aSelected == null)
          return null;
        aBaseNodes = new CommonsArrayList <> (aSelected);
      }
      else
      {
        aBaseNodes = _evaluateXPath (aPi, sXPath, aNsCtx, aErrorHandler);
        if (aBaseNodes == null)
          return null;
      }
      if (aBaseNodes.isEmpty ())
      {
        aErrorHandler.accept ("The XPath expression '" + sXPath + "' does not select any node");
        return null;
      }
    }
    else
    {
      aBaseNodes = new CommonsArrayList <> ();
      for (Node aSibling = aPi.getNextSibling (); aSibling != null; aSibling = aSibling.getNextSibling ())
        if (_isOfKind (aSibling, eKind))
        {
          aBaseNodes.add (aSibling);
          break;
        }
      if (aBaseNodes.isEmpty ())
      {
        aErrorHandler.accept ("The declaration is not followed by a sibling " + eKind.getID () + " node");
        return null;
      }
    }

    final ICommonsList <MutationTarget> ret = new CommonsArrayList <> ();
    if (aAttrNames.isNotEmpty ())
    {
      // Attributes of the selected elements
      final ICommonsList <XmlName> aNames = new CommonsArrayList <> ();
      for (final String sAttrName : aAttrNames)
      {
        final XmlName aName = XmlName.resolve (sAttrName, aNsCtx, false, aErrorHandler);
        if (aName == null)
          return null;
        if (XMLConstants.XMLNS_ATTRIBUTE.equals (aName.qname ()) ||
            aName.qname ().startsWith (XMLConstants.XMLNS_ATTRIBUTE + ":"))
        {
          aErrorHandler.accept ("Namespace declarations cannot be used as attribute targets");
          return null;
        }
        aNames.add (aName);
      }
      for (final Node aBaseNode : aBaseNodes)
      {
        if (!(aBaseNode instanceof final Element aElement))
        {
          aErrorHandler.accept ("The key '" + CXmlPerm.KEY_ATTRIBUTE + "' requires elements to be selected");
          return null;
        }
        for (final XmlName aName : aNames)
          ret.add (MutationTarget.createForAttribute (aElement, aName.namespaceUri (), aName.qname ()));
      }
    }
    else
    {
      for (final Node aBaseNode : aBaseNodes)
      {
        if (EMutationTargetType.getFromNodeOrNull (aBaseNode) == null)
        {
          aErrorHandler.accept ("The XPath expression '" + sXPath + "' selects an unsupported node of type " +
                                aBaseNode.getNodeType () +
                                ". Only elements, attributes, text nodes, CDATA sections and comments are supported");
          return null;
        }
        if (aBaseNode instanceof final Attr aAttr &&
            XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
        {
          aErrorHandler.accept ("Namespace declarations cannot be used as attribute targets");
          return null;
        }
        ret.add (MutationTarget.createForNode (aBaseNode));
      }
    }
    return ret;
  }
}
