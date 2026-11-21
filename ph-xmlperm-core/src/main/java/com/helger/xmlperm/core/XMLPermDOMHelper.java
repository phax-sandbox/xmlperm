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

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xml.namespace.MapBasedNamespaceContext;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationTarget;

/**
 * DOM helper methods shared by the engine and the mutators.
 * <p>
 * Several mutations move or copy an element together with its "unit". The unit of an element is
 * the element itself plus the directly preceding sibling nodes that are whitespace-only text,
 * comments or processing instructions. This keeps indentation, a describing comment and the
 * mutation declaration together with the element they belong to.
 *
 * @author Philip Helger
 */
@Immutable
public final class XMLPermDOMHelper
{
  private XMLPermDOMHelper ()
  {}

  /**
   * @param aNode
   *        The node to check. May be <code>null</code>.
   * @return <code>true</code> if the node is a text node (not a CDATA section) that consists only
   *         of XML whitespace.
   */
  public static boolean isWhitespaceText (@Nullable final Node aNode)
  {
    if (aNode == null || aNode.getNodeType () != Node.TEXT_NODE)
      return false;
    final String sData = ((Text) aNode).getData ();
    for (int i = 0; i < sData.length (); ++i)
    {
      final char c = sData.charAt (i);
      if (c != ' ' && c != '\t' && c != '\n' && c != '\r')
        return false;
    }
    return true;
  }

  /**
   * @param aNode
   *        The node to check. May be <code>null</code>.
   * @return <code>true</code> if the node is a mutation declaration processing instruction.
   */
  public static boolean isDeclarationPI (@Nullable final Node aNode)
  {
    return aNode instanceof final ProcessingInstruction aPI && CXMLPerm.isDeclarationPITarget (aPI.getTarget ());
  }

  /**
   * Get the position of an element as 0-based indices among the element children, from the
   * document node down. The document element is <code>[0]</code>. Other node kinds do not count, so
   * the path is the same in every parse of the same document.
   *
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return The path. Never <code>null</code> nor empty.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <Integer> getElementPath (@NonNull final Element aElement)
  {
    final ICommonsList <Integer> ret = new CommonsArrayList <> ();
    for (Node aCur = aElement; aCur instanceof Element; aCur = aCur.getParentNode ())
    {
      int nIndex = 0;
      for (Node aSibling = aCur.getPreviousSibling (); aSibling != null; aSibling = aSibling.getPreviousSibling ())
        if (aSibling.getNodeType () == Node.ELEMENT_NODE)
          nIndex++;
      ret.add (0, Integer.valueOf (nIndex));
    }
    return ret;
  }

  /**
   * Get a prefix bound to a namespace at an element, declaring one on the element if none is bound.
   *
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @param sNamespaceURI
   *        The namespace URI. May neither be <code>null</code> nor empty.
   * @param sPreferredPrefix
   *        The prefix to declare: if it is bound to another namespace, a number is appended. May
   *        neither be <code>null</code> nor empty.
   * @return The prefix. Never <code>null</code> nor empty.
   */
  @NonNull
  public static String getOrDeclarePrefix (@NonNull final Element aElement,
                                           @NonNull final String sNamespaceURI,
                                           @NonNull final String sPreferredPrefix)
  {
    final String sBound = aElement.lookupPrefix (sNamespaceURI);
    if (sBound != null)
      return sBound;
    String ret = sPreferredPrefix;
    int nIndex = 1;
    while (aElement.lookupNamespaceURI (ret) != null)
      ret = sPreferredPrefix + nIndex++;
    aElement.setAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, XMLConstants.XMLNS_ATTRIBUTE + ":" + ret, sNamespaceURI);
    return ret;
  }

  /**
   * Get the whitespace-only text node directly preceding the passed node.
   *
   * @param aNode
   *        The node to start from. May not be <code>null</code>.
   * @return <code>null</code> if the previous sibling is not a whitespace-only text node.
   */
  @Nullable
  public static Text getPrecedingWhitespace (@NonNull final Node aNode)
  {
    final Node aPrev = aNode.getPreviousSibling ();
    return isWhitespaceText (aPrev) ? (Text) aPrev : null;
  }

  /**
   * Remove a node from its parent together with the directly preceding whitespace-only text node,
   * so that no empty line remains.
   *
   * @param aNode
   *        The node to remove. May not be <code>null</code>.
   */
  public static void removeWithPrecedingWhitespace (@NonNull final Node aNode)
  {
    final Node aParent = aNode.getParentNode ();
    if (aParent != null)
    {
      final Text aWS = getPrecedingWhitespace (aNode);
      if (aWS != null)
        aParent.removeChild (aWS);
      aParent.removeChild (aNode);
    }
  }

  /**
   * Get the unit of an element: the directly preceding whitespace-only text nodes, comments and
   * processing instructions, followed by the element itself.
   *
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return The nodes of the unit in document order. The last node is always the element.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <Node> getUnit (@NonNull final Element aElement)
  {
    final ICommonsList <Node> ret = new CommonsArrayList <> ();
    Node aPrev = aElement.getPreviousSibling ();
    while (aPrev != null &&
           (isWhitespaceText (aPrev) ||
            aPrev.getNodeType () == Node.COMMENT_NODE ||
            aPrev.getNodeType () == Node.PROCESSING_INSTRUCTION_NODE))
    {
      ret.add (0, aPrev);
      aPrev = aPrev.getPreviousSibling ();
    }
    ret.add (aElement);
    return ret;
  }

  /**
   * @param aParent
   *        The parent node. May not be <code>null</code>.
   * @return All direct child elements in document order. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <Element> getChildElements (@NonNull final Node aParent)
  {
    final ICommonsList <Element> ret = new CommonsArrayList <> ();
    for (Node aChild = aParent.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Element aElement)
        ret.add (aElement);
    return ret;
  }

  /**
   * @param aParent
   *        The parent node. May not be <code>null</code>.
   * @return <code>true</code> if the node has at least one child element.
   */
  public static boolean hasChildElements (@NonNull final Node aParent)
  {
    for (Node aChild = aParent.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild.getNodeType () == Node.ELEMENT_NODE)
        return true;
    return false;
  }

  /**
   * Build the namespace context in scope at a node, from the namespace declarations of the node's
   * ancestor elements. Inner declarations override outer ones. The default namespace is bound to
   * the empty prefix, an undeclaration (<code>xmlns=""</code>) removes it.
   *
   * @param aNode
   *        The node whose scope is relevant. May not be <code>null</code>.
   * @return A new namespace context. Never <code>null</code>.
   */
  @NonNull
  public static MapBasedNamespaceContext getInScopeNamespaceContext (@NonNull final Node aNode)
  {
    // Collect the ancestor elements, innermost first
    final ICommonsList <Element> aElements = new CommonsArrayList <> ();
    Node aCur = aNode.getNodeType () == Node.ELEMENT_NODE ? aNode : aNode.getParentNode ();
    while (aCur instanceof final Element aElement)
    {
      aElements.add (aElement);
      aCur = aElement.getParentNode ();
    }

    // Apply outermost first, so that inner declarations win
    final MapBasedNamespaceContext ret = new MapBasedNamespaceContext ();
    for (int i = aElements.size () - 1; i >= 0; --i)
    {
      final NamedNodeMap aAttrs = aElements.get (i).getAttributes ();
      for (int j = 0; j < aAttrs.getLength (); ++j)
      {
        final Attr aAttr = (Attr) aAttrs.item (j);
        if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
        {
          if (XMLConstants.XMLNS_ATTRIBUTE.equals (aAttr.getPrefix ()))
          {
            // xmlns:p="..."
            ret.setMapping (aAttr.getLocalName (), aAttr.getValue ());
          }
          else
          {
            // xmlns="..." - an empty value undeclares the default namespace
            if (aAttr.getValue ().isEmpty ())
              ret.removeMapping (XMLConstants.DEFAULT_NS_PREFIX);
            else
              ret.setDefaultNamespaceURI (aAttr.getValue ());
          }
        }
      }
    }
    return ret;
  }

  /**
   * Get the character content of a target: the text content of an element without child elements
   * (text and CDATA children concatenated), the value of an attribute, or the data of a text node,
   * CDATA section or comment.
   *
   * @param aTarget
   *        The target. May not be <code>null</code>. An attribute target must exist.
   * @return The character content. Never <code>null</code>.
   */
  @NonNull
  public static String getCharacterContent (@NonNull final IMutationTarget aTarget)
  {
    final Node aNode = aTarget.getNode ();
    return switch (aTarget.getType ())
    {
      case ELEMENT ->
      {
        final StringBuilder aSB = new StringBuilder ();
        for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
          if (aChild instanceof final Text aText)
            aSB.append (aText.getData ());
        yield aSB.toString ();
      }
      case ATTRIBUTE -> ((Attr) aNode).getValue ();
      case TEXT, CDATA -> ((Text) aNode).getData ();
      case COMMENT -> ((Comment) aNode).getData ();
    };
  }

  /**
   * Replace the character content of a target. For an element, all text and CDATA children are
   * replaced by a single new node at the position of the first of them; it is a CDATA section if
   * that first node was one. Comments and processing instructions inside the element are kept.
   * For an empty value no node is created for an element.
   *
   * @param aTarget
   *        The target. May not be <code>null</code>. An attribute target must exist.
   * @param sValue
   *        The new content. May not be <code>null</code>. For a comment it must be valid comment
   *        data (see {@link #getCommentDataError(String)}).
   */
  public static void setCharacterContent (@NonNull final IMutationTarget aTarget, @NonNull final String sValue)
  {
    final Node aNode = aTarget.getNode ();
    switch (aTarget.getType ())
    {
      case ELEMENT:
      {
        final ICommonsList <Node> aTexts = new CommonsArrayList <> ();
        for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
          if (aChild instanceof Text)
            aTexts.add (aChild);
        if (!sValue.isEmpty ())
        {
          // The new node takes the place and the kind of the first existing one
          final Node aFirst = aTexts.getFirstOrNull ();
          final Document aDoc = aNode.getOwnerDocument ();
          final Node aNew = aFirst instanceof CDATASection ? aDoc.createCDATASection (sValue) : aDoc.createTextNode (sValue);
          aNode.insertBefore (aNew, aFirst);
        }
        for (final Node aText : aTexts)
          aNode.removeChild (aText);
        break;
      }
      case ATTRIBUTE:
        ((Attr) aNode).setValue (sValue);
        break;
      case TEXT:
      case CDATA:
        ((Text) aNode).setData (sValue);
        break;
      case COMMENT:
        ((Comment) aNode).setData (sValue);
        break;
    }
  }

  /**
   * Check if a string is valid as comment data. XML forbids <code>--</code> inside a comment and a
   * <code>-</code> at its end.
   *
   * @param sData
   *        The data to check. May not be <code>null</code>.
   * @return <code>null</code> if the data is valid, an error text otherwise.
   */
  @Nullable
  public static String getCommentDataError (@NonNull final String sData)
  {
    if (sData.contains ("--"))
      return "Comment content may not contain '--'";
    if (sData.endsWith ("-"))
      return "Comment content may not end with '-'";
    return null;
  }

  /**
   * Check if a value can be used as the character content of a target of the passed type.
   *
   * @param eType
   *        The target type. May not be <code>null</code>.
   * @param sValue
   *        The value to check. May not be <code>null</code>.
   * @return <code>null</code> if the value is valid, an error text otherwise.
   */
  @Nullable
  public static String getCharacterContentError (@NonNull final EMutationTargetType eType, @NonNull final String sValue)
  {
    return eType == EMutationTargetType.COMMENT ? getCommentDataError (sValue) : null;
  }

}
