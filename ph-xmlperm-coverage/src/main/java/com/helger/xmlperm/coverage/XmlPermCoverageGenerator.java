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
package com.helger.xmlperm.coverage;

import java.util.List;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.location.SimpleLocation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.xml.sax.InputSourceFactory;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.SchemaAttributeInfo;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.CXmlPerm;
import com.helger.xmlperm.core.XmlPermDomHelper;
import com.helger.xmlperm.core.XmlPermDomReader;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.mutator.BooleanMutator;
import com.helger.xmlperm.core.mutator.DateTimeMutator;
import com.helger.xmlperm.core.mutator.EnumerationMutator;
import com.helger.xmlperm.core.mutator.FixedDefaultMutator;
import com.helger.xmlperm.core.mutator.IdRefMutator;
import com.helger.xmlperm.core.mutator.LengthMutator;
import com.helger.xmlperm.core.mutator.NilMutator;
import com.helger.xmlperm.core.mutator.NumberMutator;
import com.helger.xmlperm.core.mutator.OccurrenceMutator;
import com.helger.xmlperm.core.mutator.RemoveMutator;
import com.helger.xmlperm.core.mutator.XsiTypeMutator;
import com.helger.xmlperm.xsd.PatternMutator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;

/**
 * Creates the mutation declarations that cover the checks of an XML Schema for an instance: the
 * instance is assessed with the schema (phoxtrot), and before every element the declarations are
 * inserted that test what the schema says about it - occurrence, nillable, fixed and default
 * values, <code>xsi:type</code> candidates of the type hierarchy, the value space of its simple content and of its attributes (numbers, dates and times,
 * booleans, enumerations, patterns, lengths, IDs) and required attributes. The generated document
 * can be passed to the engine directly; the mutators derive which variants are invalid, and the
 * removal of a required attribute is declared as <code>schema-invalid</code>.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermCoverageGenerator
{
  private static final ICommonsSet <String> NUMERIC_TYPES = new CommonsHashSet <> ("decimal",
                                                                                  "integer",
                                                                                  "nonPositiveInteger",
                                                                                  "negativeInteger",
                                                                                  "long",
                                                                                  "int",
                                                                                  "short",
                                                                                  "byte",
                                                                                  "nonNegativeInteger",
                                                                                  "unsignedLong",
                                                                                  "unsignedInt",
                                                                                  "unsignedShort",
                                                                                  "unsignedByte",
                                                                                  "positiveInteger",
                                                                                  "double",
                                                                                  "float");
  private static final ICommonsSet <String> DATE_TIME_TYPES = new CommonsHashSet <> ("date",
                                                                                    "dateTime",
                                                                                    "time",
                                                                                    "gYear",
                                                                                    "gYearMonth");
  private static final ICommonsSet <String> STRING_TYPES = new CommonsHashSet <> ("string",
                                                                                 "normalizedString",
                                                                                 "token",
                                                                                 "language",
                                                                                 "NMTOKEN",
                                                                                 "Name",
                                                                                 "NCName",
                                                                                 "ID",
                                                                                 "IDREF",
                                                                                 "ENTITY",
                                                                                 "anyURI");

  /**
   * A declaration to add.
   *
   * @param mutator
   *        The mutator name.
   * @param attribute
   *        The qualified attribute name, <code>null</code> for the element.
   * @param schemaInvalid
   *        <code>true</code> to declare the expectation <code>schema-invalid</code>.
   */
  private record Planned (@NonNull String mutator, @Nullable String attribute, boolean schemaInvalid)
  {}

  private final XmlPermXsdTypeSource m_aTypeSource;

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled schema. It should be compiled with the documentation kept, so that the
   *        pattern facets can be covered. May not be <code>null</code>.
   */
  public XmlPermCoverageGenerator (@NonNull final XsdSchema aSchema)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    m_aTypeSource = new XmlPermXsdTypeSource (aSchema);
  }

  /**
   * @return The mutators that test the value space of a simple type, in a fixed order.
   */
  @NonNull
  private static ICommonsList <String> _getValueMutators (@NonNull final SchemaTypeInfo aType)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    if (!aType.isAtomic ())
      return ret;
    final String sBuiltin = aType.builtinType ();
    if (NUMERIC_TYPES.contains (sBuiltin))
      ret.add (NumberMutator.NAME);
    else
      if (DATE_TIME_TYPES.contains (sBuiltin))
        ret.add (DateTimeMutator.NAME);
      else
        if ("boolean".equals (sBuiltin))
          ret.add (BooleanMutator.NAME);
        else
          if ("ID".equals (sBuiltin) || "IDREF".equals (sBuiltin))
            ret.add (IdRefMutator.NAME);
    if (aType.enumeration ().isNotEmpty ())
      ret.add (EnumerationMutator.NAME);
    if (aType.patterns ().isNotEmpty ())
      ret.add (PatternMutator.NAME);
    if (STRING_TYPES.contains (sBuiltin) &&
        (aType.length () != null || aType.minLength () != null || aType.maxLength () != null))
      ret.add (LengthMutator.NAME);
    return ret;
  }

  private static boolean _isFirstOfItsName (@NonNull final Element aElement)
  {
    for (Node aPrev = aElement.getPreviousSibling (); aPrev != null; aPrev = aPrev.getPreviousSibling ())
      if (aPrev instanceof final Element aPrevElement &&
          Objects.equals (aPrevElement.getNamespaceURI (), aElement.getNamespaceURI ()) &&
          Objects.equals (aPrevElement.getLocalName (), aElement.getLocalName ()))
        return false;
    return true;
  }

  /**
   * @return <code>true</code> if the attribute name can be resolved at a declaration directly before
   *         the element (the prefix must be bound outside of the element).
   */
  private static boolean _isAttributeNameResolvable (@NonNull final Element aElement, @NonNull final Attr aAttr)
  {
    final String sNamespaceUri = aAttr.getNamespaceURI ();
    if (sNamespaceUri == null || sNamespaceUri.isEmpty ())
      return true;
    final Node aParent = aElement.getParentNode ();
    return aParent instanceof final Element aParentElement &&
           sNamespaceUri.equals (aParentElement.lookupNamespaceURI (aAttr.getPrefix ()));
  }

  private static void _insertBefore (@NonNull final Element aElement, @NonNull final String sTarget, @NonNull final String sData)
  {
    final Document aDoc = aElement.getOwnerDocument ();
    final Node aParent = aElement.getParentNode ();
    final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aElement);
    aParent.insertBefore (aDoc.createProcessingInstruction (sTarget, sData), aElement);
    // Keep the indentation: the declaration on its own line
    if (aWs != null)
      aParent.insertBefore (aDoc.createTextNode (aWs.getData ()), aElement);
  }

  private static void _collectElementsRecursive (@NonNull final Node aNode, @NonNull final ICommonsList <Element> aTarget)
  {
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Element aElement)
      {
        aTarget.add (aElement);
        _collectElementsRecursive (aElement, aTarget);
      }
  }

  private static void _collectDeclarationPisRecursive (@NonNull final Node aNode, @NonNull final ICommonsList <Node> aTarget)
  {
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aChild))
        aTarget.add (aChild);
      else
        if (aChild instanceof Element)
          _collectDeclarationPisRecursive (aChild, aTarget);
  }

  @NonNull
  private static String _getPiTarget (@NonNull final Document aDoc)
  {
    // The target of existing declarations, so that they stay valid
    final ICommonsList <Node> aPis = new CommonsArrayList <> ();
    _collectDeclarationPisRecursive (aDoc, aPis);
    for (final Node aPi : aPis)
      if (CXmlPerm.PI_TARGET_XMUTE.equals (aPi.getNodeName ()))
        return CXmlPerm.PI_TARGET_XMUTE;
    return CXmlPerm.PI_TARGET_XMLPERM;
  }

  /**
   * Create the covering declarations for an instance.
   *
   * @param aXml
   *        The instance. It should be valid against the schema. May not be <code>null</code>.
   * @param sResourceID
   *        An ID of the instance for error locations. May be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XmlPermCoverageResult generate (final byte @NonNull [] aXml, @Nullable final String sResourceID)
  {
    ValueEnforcer.notNull (aXml, "Xml");
    final ErrorList aErrors = new ErrorList ();
    final ICommonsList <CoverageDeclaration> aDecls = new CommonsArrayList <> ();
    final Document aDoc = XmlPermDomReader.read (InputSourceFactory.create (aXml), aErrors);
    if (aDoc == null)
      return new XmlPermCoverageResult (null, aDecls, aErrors);

    final ISchemaTypeLookup aLookup = m_aTypeSource.assess (XmlPermSerializer.getAsString (aDoc),
                                                            sText -> aErrors.add (SingleError.builderWarn ()
                                                                                             .errorLocation (new SimpleLocation (sResourceID))
                                                                                             .errorText (sText)
                                                                                             .build ()));
    final String sPiTarget = _getPiTarget (aDoc);

    // First collect, then insert, so that the element positions stay those of the assessment
    final ICommonsList <Element> aElements = new CommonsArrayList <> ();
    _collectElementsRecursive (aDoc, aElements);
    final ICommonsList <List <Integer>> aPaths = new CommonsArrayList <> ();
    for (final Element aElement : aElements)
      aPaths.add (XmlPermDomHelper.getElementPath (aElement));

    int nIndex = 0;
    for (int i = 0; i < aElements.size (); ++i)
    {
      final Element aElement = aElements.get (i);
      final List <Integer> aPath = aPaths.get (i);
      final SchemaElementInfo aElementInfo = aLookup.getElementInfo (aPath);
      final SchemaTypeInfo aType = aLookup.getTypeInfo (aPath, null);
      final String sElementName = aElement.getNodeName ();
      final ICommonsList <Planned> aToAdd = new CommonsArrayList <> ();

      if (aElementInfo != null)
      {
        if (aElementInfo.minOccurs () != null && _isFirstOfItsName (aElement))
          aToAdd.add (new Planned (OccurrenceMutator.NAME, null, false));
        if (aElementInfo.nillable ())
          aToAdd.add (new Planned (NilMutator.NAME, null, false));
        if (aType != null && (aElementInfo.fixedValue () != null || aElementInfo.defaultValue () != null))
          aToAdd.add (new Planned (FixedDefaultMutator.NAME, null, false));
        if (aElementInfo.derivedTypes ().isNotEmpty () || aElementInfo.forbiddenTypes ().isNotEmpty ())
          aToAdd.add (new Planned (XsiTypeMutator.NAME, null, false));
      }
      if (aType != null && !XmlPermDomHelper.hasChildElements (aElement))
        for (final String sMutator : _getValueMutators (aType))
          aToAdd.add (new Planned (sMutator, null, false));

      // Present attributes
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      for (int j = 0; j < aAttrs.getLength (); ++j)
      {
        final Attr aAttr = (Attr) aAttrs.item (j);
        final String sAttrNs = aAttr.getNamespaceURI ();
        if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (sAttrNs) || XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI.equals (sAttrNs))
          continue;
        final QName aName = new QName (sAttrNs == null ? XMLConstants.NULL_NS_URI : sAttrNs,
                                       aAttr.getLocalName () != null ? aAttr.getLocalName () : aAttr.getName ());
        final SchemaTypeInfo aAttrType = aLookup.getTypeInfo (aPath, aName);
        final SchemaAttributeInfo aUse = aElementInfo == null ? null : aElementInfo.getAttribute (aName);
        if (aAttrType == null && aUse == null)
          continue;
        if (!_isAttributeNameResolvable (aElement, aAttr))
        {
          aErrors.add (SingleError.builderWarn ()
                                  .errorLocation (new SimpleLocation (sResourceID))
                                  .errorText ("The attribute '" + aAttr.getName () + "' of element '" + sElementName +
                                              "' is not covered, because its prefix is declared on the element itself")
                                  .build ());
          continue;
        }
        if (aAttrType != null)
          for (final String sMutator : _getValueMutators (aAttrType))
            aToAdd.add (new Planned (sMutator, aAttr.getName (), false));
        if (aUse != null && (aUse.fixedValue () != null || aUse.defaultValue () != null))
          aToAdd.add (new Planned (FixedDefaultMutator.NAME, aAttr.getName (), false));
        if (aUse != null && aUse.required ())
          aToAdd.add (new Planned (RemoveMutator.NAME, aAttr.getName (), true));
      }

      // Absent attributes with a fixed or default value
      if (aElementInfo != null)
        for (final SchemaAttributeInfo aUse : aElementInfo.attributes ())
          if ((aUse.fixedValue () != null || aUse.defaultValue () != null) &&
              aUse.name ().getNamespaceURI ().isEmpty () &&
              !aElement.hasAttributeNS (null, aUse.name ().getLocalPart ()))
            aToAdd.add (new Planned (FixedDefaultMutator.NAME, aUse.name ().getLocalPart (), false));

      for (final Planned aPlanned : aToAdd)
      {
        nIndex++;
        final StringBuilder aSB = new StringBuilder ();
        aSB.append (CXmlPerm.KEY_MUTATOR).append ("=\"").append (aPlanned.mutator ()).append ('"');
        if (aPlanned.attribute () != null)
          aSB.append (' ').append (CXmlPerm.KEY_ATTRIBUTE).append ("=\"").append (aPlanned.attribute ()).append ('"');
        if (aPlanned.schemaInvalid ())
          aSB.append (' ').append (CXmlPerm.KEY_SCHEMA_INVALID);
        aSB.append (' ').append (CXmlPerm.KEY_ID).append ("=\"coverage-").append (nIndex).append ('"');
        final String sData = aSB.toString ();
        _insertBefore (aElement, sPiTarget, sData);
        aDecls.add (new CoverageDeclaration (sElementName, aPlanned.mutator (), aPlanned.attribute (), sData));
      }
    }
    return new XmlPermCoverageResult (aDoc, aDecls, aErrors);
  }
}
