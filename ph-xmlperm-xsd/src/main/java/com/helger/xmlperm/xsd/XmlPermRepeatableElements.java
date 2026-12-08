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
import java.util.Deque;
import java.util.function.Consumer;

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.core.XmlPermDomHelper;
import com.helger.xmlperm.core.XmlPermSerializer;

/**
 * Finds the elements of a document that the XML Schema allows to repeat many times and creates
 * documents in which one of them is repeated, e.g. to measure how the cost of a validation grows
 * with the number of invoice lines. Elements are grouped by their name path from the document
 * element (<code>/Invoice/InvoiceLine</code>), so that all instances of a group are repeated
 * together, under every parent.
 * <p>
 * The copies are schema-valid as far as the occurrence goes (the count is capped by
 * <code>maxOccurs</code>, the copies are inserted after the last sibling of the same name), but
 * identity constraints and business rules (unique IDs, sums) are not maintained.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermRepeatableElements
{
  /** Elements whose maxOccurs is unbounded or larger than this are repeatable by default */
  public static final int DEFAULT_MIN_MAX_OCCURS = 100;

  /**
   * A group of elements with the same name path.
   *
   * @param namePath
   *        The names from the document element down to the element. Never <code>null</code>.
   * @param displayPath
   *        The path with the prefixes of the document, e.g. <code>/ubl:Invoice/cac:InvoiceLine</code>.
   *        Never <code>null</code>.
   * @param count
   *        The number of elements of the group in the document.
   * @param maxOccurs
   *        The smallest maxOccurs of the instances, {@link SchemaElementInfo#UNBOUNDED} for no limit.
   */
  public record Group (@NonNull ICommonsList <QName> namePath, @NonNull String displayPath, int count, int maxOccurs)
  {
    public Group
    {
      ValueEnforcer.notEmpty (namePath, "NamePath");
      ValueEnforcer.notNull (displayPath, "DisplayPath");
    }
  }

  private XmlPermRepeatableElements ()
  {}

  @NonNull
  private static QName _getName (@NonNull final Element aElement)
  {
    final String sNamespace = aElement.getNamespaceURI ();
    final String sLocalName = aElement.getLocalName ();
    return new QName (sNamespace == null ? "" : sNamespace, sLocalName == null ? aElement.getNodeName () : sLocalName);
  }

  @NonNull
  private static ICommonsList <QName> _getNamePath (@NonNull final Element aElement)
  {
    final ICommonsList <QName> ret = new CommonsArrayList <> ();
    for (Node aCur = aElement; aCur instanceof final Element aCurElement; aCur = aCur.getParentNode ())
      ret.add (0, _getName (aCurElement));
    return ret;
  }

  @NonNull
  private static String _getDisplayPath (@NonNull final Element aElement)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (Node aCur = aElement; aCur instanceof Element; aCur = aCur.getParentNode ())
      aSB.insert (0, "/" + aCur.getNodeName ());
    return aSB.toString ();
  }

  @NonNull
  @ReturnsMutableCopy
  private static ICommonsList <Element> _getAllElements (@NonNull final Document aDoc)
  {
    final ICommonsList <Element> ret = new CommonsArrayList <> ();
    final Deque <Element> aStack = new ArrayDeque <> ();
    aStack.push (aDoc.getDocumentElement ());
    while (!aStack.isEmpty ())
    {
      final Element aCur = aStack.pop ();
      ret.add (aCur);
      final ICommonsList <Element> aChildren = XmlPermDomHelper.getChildElements (aCur);
      for (int i = aChildren.size () - 1; i >= 0; --i)
        aStack.push (aChildren.get (i));
    }
    return ret;
  }

  /**
   * Find the repeatable element groups of a document.
   *
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @param aTypeSource
   *        The XML Schema of the document. May not be <code>null</code>.
   * @param nMinMaxOccurs
   *        An element is repeatable if its maxOccurs is unbounded or larger than this, &ge; 1.
   * @param aWarningHandler
   *        Receives problems of the schema assessment. May not be <code>null</code>.
   * @return The groups in document order of their first element. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static ICommonsList <Group> getAllRepeatable (@NonNull final Document aDoc,
                                                       @NonNull final XmlPermXsdTypeSource aTypeSource,
                                                       final int nMinMaxOccurs,
                                                       @NonNull final Consumer <String> aWarningHandler)
  {
    ValueEnforcer.notNull (aDoc, "Doc");
    ValueEnforcer.notNull (aTypeSource, "TypeSource");
    ValueEnforcer.isGT0 (nMinMaxOccurs, "MinMaxOccurs");
    ValueEnforcer.notNull (aWarningHandler, "WarningHandler");

    final ISchemaTypeLookup aLookup = aTypeSource.assess (XmlPermSerializer.getAsString (aDoc), aWarningHandler);
    final ICommonsOrderedMap <ICommonsList <QName>, Group> aGroups = new CommonsLinkedHashMap <> ();
    for (final Element aElement : _getAllElements (aDoc))
    {
      final SchemaElementInfo aInfo = aLookup.getElementInfo (XmlPermDomHelper.getElementPath (aElement));
      if (aInfo == null || aInfo.maxOccurs () == null)
        continue;
      final int nMax = aInfo.maxOccurs ().intValue ();
      if (nMax != SchemaElementInfo.UNBOUNDED && nMax <= nMinMaxOccurs)
        continue;
      final ICommonsList <QName> aNamePath = _getNamePath (aElement);
      final Group aOld = aGroups.get (aNamePath);
      if (aOld == null)
        aGroups.put (aNamePath, new Group (aNamePath, _getDisplayPath (aElement), 1, nMax));
      else
      {
        // The more restrictive bound of the instances
        final int nGroupMax = aOld.maxOccurs () == SchemaElementInfo.UNBOUNDED ? nMax
                                                                              : nMax == SchemaElementInfo.UNBOUNDED ? aOld.maxOccurs ()
                                                                                                                    : Math.min (nMax,
                                                                                                                                aOld.maxOccurs ());
        aGroups.put (aNamePath, new Group (aNamePath, aOld.displayPath (), aOld.count () + 1, nGroupMax));
      }
    }
    return aGroups.copyOfValues ();
  }

  /**
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @param aGroup
   *        The group. May not be <code>null</code>.
   * @return The number of elements of the group in the document, e.g. after
   *         {@link #getRepeated(Document, Group, int)}.
   */
  public static int getCount (@NonNull final Document aDoc, @NonNull final Group aGroup)
  {
    ValueEnforcer.notNull (aDoc, "Doc");
    ValueEnforcer.notNull (aGroup, "Group");
    int ret = 0;
    for (final Element aElement : _getAllElements (aDoc))
      if (_getNamePath (aElement).equals (aGroup.namePath ()))
        ret++;
    return ret;
  }

  /**
   * Create a copy of a document in which the elements of one group are repeated: under every parent,
   * the same-named siblings are copied (cyclically, in their order) after the last one, until there
   * are <code>nFactor</code> times as many, at most maxOccurs.
   *
   * @param aDoc
   *        The document. Not modified. May not be <code>null</code>.
   * @param aGroup
   *        The group to repeat. May not be <code>null</code>.
   * @param nFactor
   *        The factor, &ge; 1.
   * @return The new document. Never <code>null</code>.
   */
  @NonNull
  public static Document getRepeated (@NonNull final Document aDoc, @NonNull final Group aGroup, final int nFactor)
  {
    ValueEnforcer.notNull (aDoc, "Doc");
    ValueEnforcer.notNull (aGroup, "Group");
    ValueEnforcer.isGT0 (nFactor, "Factor");

    final Document ret = (Document) aDoc.cloneNode (true);
    // The instances by parent, in document order
    final ICommonsOrderedMap <Node, ICommonsList <Element>> aByParent = new CommonsLinkedHashMap <> ();
    for (final Element aElement : _getAllElements (ret))
      if (_getNamePath (aElement).equals (aGroup.namePath ()))
        aByParent.computeIfAbsent (aElement.getParentNode (), k -> new CommonsArrayList <> ()).add (aElement);

    for (final ICommonsList <Element> aSiblings : aByParent.values ())
    {
      int nTarget = aSiblings.size () * nFactor;
      if (aGroup.maxOccurs () != SchemaElementInfo.UNBOUNDED)
        nTarget = Math.min (nTarget, aGroup.maxOccurs ());
      final Element aLast = aSiblings.getLastOrNull ();
      final Node aParent = aLast.getParentNode ();
      final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aLast);
      final Node aRef = aLast.getNextSibling ();
      for (int i = aSiblings.size (); i < nTarget; ++i)
      {
        if (aWs != null)
          aParent.insertBefore (aWs.cloneNode (false), aRef);
        aParent.insertBefore (aSiblings.get (i % aSiblings.size ()).cloneNode (true), aRef);
      }
    }
    return ret;
  }
}
