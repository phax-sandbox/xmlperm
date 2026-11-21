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

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.phoxtrot.xsd.EXsdCompositor;
import com.helger.phoxtrot.xsd.EXsdUse;
import com.helger.phoxtrot.xsd.IXsdTypeDefinitionView;
import com.helger.phoxtrot.xsd.XsdAssessment;
import com.helger.phoxtrot.xsd.XsdAttributeUseView;
import com.helger.phoxtrot.xsd.XsdComplexTypeView;
import com.helger.phoxtrot.xsd.XsdConstants;
import com.helger.phoxtrot.xsd.XsdElementView;
import com.helger.phoxtrot.xsd.XsdFacetsView;
import com.helger.phoxtrot.xsd.XsdName;
import com.helger.phoxtrot.xsd.XsdModelGroupView;
import com.helger.phoxtrot.xsd.XsdNodeType;
import com.helger.phoxtrot.xsd.XsdParticleView;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSimpleTypeView;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.phoxtrot.xsd.XsdValidationOptions;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.ISchemaTypeSource;
import com.helger.xmlperm.api.SchemaAttributeInfo;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * The schema types of the mutation targets from an XML Schema: the analysed document is assessed
 * with the native validator of phoxtrot, which reports the governing type of every element and
 * attribute (with <code>xsi:type</code>, substitution groups and wildcards resolved). The facets
 * include the bounds of the built-in derived types. The schema is compiled once; the source is
 * thread-safe.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermXsdTypeSource implements ISchemaTypeSource
{
  /**
   * The key of a node in the lookup map.
   *
   * @param elementPath
   *        The element positions.
   * @param attribute
   *        The attribute name, <code>null</code> for the element.
   */
  private record NodeKey (@NonNull List <Integer> elementPath, @Nullable QName attribute)
  {}

  /**
   * The occurrence of an element particle.
   *
   * @param min
   *        minOccurs
   * @param max
   *        maxOccurs, {@link SchemaElementInfo#UNBOUNDED} for unbounded
   */
  private record Occurs (int min, int max)
  {}

  /** Found, but in a repeated, optional or choice group, so the effective occurrence is unknown */
  private static final Occurs AMBIGUOUS = new Occurs (-2, -2);

  private final XsdSchema m_aSchema;
  // The type hierarchy of the global types, for xsi:type
  private final ICommonsMap <XsdName, ICommonsOrderedSet <XsdName>> m_aAncestors = new CommonsHashMap <> ();
  private final ICommonsSet <XsdName> m_aAbstractTypes = new CommonsHashSet <> ();

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled schema. May not be <code>null</code>.
   */
  public XmlPermXsdTypeSource (@NonNull final XsdSchema aSchema)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    m_aSchema = aSchema;
    for (final IXsdTypeDefinitionView aType : aSchema.getView ().getAllGlobalTypes ())
    {
      m_aAncestors.put (aType.getName (), _getAncestors (aType));
      if (aType instanceof final XsdComplexTypeView aComplex && aComplex.isAbstract ())
        m_aAbstractTypes.add (aType.getName ());
    }
  }

  @NonNull
  private static ICommonsOrderedSet <XsdName> _getAncestors (@NonNull final IXsdTypeDefinitionView aType)
  {
    final ICommonsOrderedSet <XsdName> ret = new CommonsLinkedHashSet <> ();
    IXsdTypeDefinitionView aCur = aType;
    // Bounded, as the chain of a broken schema could loop
    for (int i = 0; i < 64; ++i)
    {
      final IXsdTypeDefinitionView aBase = aCur instanceof final XsdComplexTypeView aComplex ? aComplex.getBase ()
                                                                                             : ((XsdSimpleTypeView) aCur).getBase ();
      if (aBase == null || aBase.getName ().equals (aCur.getName ()))
        break;
      if (!aBase.getName ().local ().isEmpty ())
        ret.add (aBase.getName ());
      aCur = aBase;
    }
    return ret;
  }

  @NonNull
  private static QName _toQName (@NonNull final XsdName aName)
  {
    return new QName (aName.space (), aName.local ());
  }

  /**
   * @return The compiled schema. Never <code>null</code>.
   */
  @NonNull
  public XsdSchema getSchema ()
  {
    return m_aSchema;
  }

  @Nullable
  private static XsdSimpleTypeView _getSimpleType (@NonNull final IXsdTypeDefinitionView aType)
  {
    if (aType instanceof final XsdSimpleTypeView aSimpleType)
      return aSimpleType;
    if (aType instanceof final XsdComplexTypeView aComplexType)
      return aComplexType.getSimpleContent ();
    return null;
  }

  @NonNull
  private static String _getDisplayName (@NonNull final XsdName aName)
  {
    if (aName.local ().isEmpty ())
      return "anonymous";
    return aName.space ().isEmpty () ? aName.local () : "{" + aName.space () + "}" + aName.local ();
  }

  @NonNull
  private static SchemaTypeInfo _createInfo (@NonNull final XsdSimpleTypeView aType)
  {
    final XsdFacetsView aFacets = aType.getEffectiveFacets ();
    return new SchemaTypeInfo (aType.getBuiltinBase ().local (),
                               _getDisplayName (aType.getName ()),
                               aFacets.minInclusive (),
                               aFacets.maxInclusive (),
                               aFacets.minExclusive (),
                               aFacets.maxExclusive (),
                               aFacets.totalDigits (),
                               aFacets.fractionDigits (),
                               new CommonsArrayList <> (aType.getEnumeration ()),
                               aFacets.explicitTimezone ().isEmpty () ? null : aFacets.explicitTimezone (),
                               aFacets.patterns (),
                               aType.getVariety ().getID (),
                               aFacets.length (),
                               aFacets.minLength (),
                               aFacets.maxLength ());
  }

  /**
   * Find the particle of an element declaration in a content model.
   *
   * @param bPlain
   *        <code>true</code> if all enclosing groups occur exactly once and are no choice with
   *        alternatives.
   * @return The occurrence, {@link #AMBIGUOUS}, or <code>null</code> if not found.
   */
  @Nullable
  private static Occurs _findOccursRecursive (@NonNull final XsdParticleView aParticle,
                                              @NonNull final XsdElementView aDecl,
                                              final boolean bPlain)
  {
    return switch (aParticle.term ())
    {
      case final XsdElementView aElement -> {
        if (aElement != aDecl && !aElement.getName ().equals (aDecl.getName ()))
          yield null;
        if (!bPlain)
          yield AMBIGUOUS;
        final int nMax = aParticle.maxOccurs () == XsdConstants.UNBOUNDED ? SchemaElementInfo.UNBOUNDED
                                                                          : aParticle.maxOccurs ();
        yield new Occurs (aParticle.minOccurs (), nMax);
      }
      case final XsdModelGroupView aGroup -> {
        final boolean bChildPlain = bPlain &&
                                    aParticle.minOccurs () == 1 &&
                                    aParticle.maxOccurs () == 1 &&
                                    (aGroup.compositor () != EXsdCompositor.CHOICE || aGroup.particles ().size () == 1);
        for (final XsdParticleView aChild : aGroup.particles ())
        {
          final Occurs aFound = _findOccursRecursive (aChild, aDecl, bChildPlain);
          if (aFound != null)
            yield aFound;
        }
        yield null;
      }
      default -> null;
    };
  }

  @NonNull
  private SchemaElementInfo _createElementInfo (@NonNull final XsdNodeType aNodeType,
                                                       @Nullable final IXsdTypeDefinitionView aParentType)
  {
    final XsdElementView aDecl = aNodeType.declaration ();
    Occurs aOccurs = null;
    if (aDecl != null && aParentType instanceof final XsdComplexTypeView aParentComplex)
    {
      final XsdParticleView aModel = aParentComplex.getContentModel ();
      if (aModel != null)
        aOccurs = _findOccursRecursive (aModel, aDecl, true);
    }
    final boolean bKnown = aOccurs != null && aOccurs != AMBIGUOUS;

    final ICommonsList <SchemaAttributeInfo> aAttrs = new CommonsArrayList <> ();
    if (aNodeType.type () instanceof final XsdComplexTypeView aComplex)
      for (final XsdAttributeUseView aUse : aComplex.getAttributes ())
        aAttrs.add (new SchemaAttributeInfo (new QName (aUse.name ().space (), aUse.name ().local ()),
                                             aUse.use () == EXsdUse.REQUIRED,
                                             aUse.use () == EXsdUse.PROHIBITED,
                                             aUse.defaultValue (),
                                             aUse.fixedValue ()));
    // The xsi:type candidates of a named declared type
    QName aDeclaredType = null;
    final ICommonsList <QName> aDerived = new CommonsArrayList <> ();
    final ICommonsList <QName> aForbidden = new CommonsArrayList <> ();
    final XsdName aTypeName = aDecl == null ? null : aDecl.getType ().getName ();
    if (aTypeName != null && !aTypeName.local ().isEmpty ())
    {
      aDeclaredType = _toQName (aTypeName);
      for (final Map.Entry <XsdName, ICommonsOrderedSet <XsdName>> aEntry : m_aAncestors.entrySet ())
        if (aEntry.getValue ().contains (aTypeName))
          (m_aAbstractTypes.contains (aEntry.getKey ()) ? aForbidden : aDerived).add (_toQName (aEntry.getKey ()));
      final ICommonsOrderedSet <XsdName> aAncestors = m_aAncestors.get (aTypeName);
      if (aAncestors != null)
        for (final XsdName aAncestor : aAncestors)
          aForbidden.add (_toQName (aAncestor));
    }
    return new SchemaElementInfo (bKnown ? Integer.valueOf (aOccurs.min ()) : null,
                                  bKnown ? Integer.valueOf (aOccurs.max ()) : null,
                                  aDecl != null && aDecl.isNillable (),
                                  aDecl == null ? null : aDecl.getDefault (),
                                  aDecl == null ? null : aDecl.getFixed (),
                                  aAttrs,
                                  aDeclaredType,
                                  aDerived,
                                  aForbidden);
  }

  @NonNull
  public ISchemaTypeLookup assess (@NonNull final String sDocument, @NonNull final Consumer <String> aWarningHandler)
  {
    final XsdAssessment aAssessment;
    try
    {
      aAssessment = m_aSchema.assessText (sDocument, new XsdValidationOptions ());
    }
    catch (final XsdUnsupportedException ex)
    {
      aWarningHandler.accept ("The XML Schema types of the document are unknown: " + ex.getMessage ());
      return (aPath, aAttr) -> null;
    }

    // The types of the elements by path, for the content model of the parent
    final ICommonsMap <List <Integer>, IXsdTypeDefinitionView> aElementTypes = new CommonsHashMap <> ();
    for (final XsdNodeType aNodeType : aAssessment.nodeTypes ())
      if (!aNodeType.isAttribute ())
        aElementTypes.put (aNodeType.elementPath (), aNodeType.type ());
    final ICommonsMap <List <Integer>, SchemaElementInfo> aElements = new CommonsHashMap <> ();
    for (final XsdNodeType aNodeType : aAssessment.nodeTypes ())
      if (!aNodeType.isAttribute ())
      {
        final List <Integer> aPath = aNodeType.elementPath ();
        final IXsdTypeDefinitionView aParentType = aPath.size () > 1 ? aElementTypes.get (aPath.subList (0, aPath.size () - 1))
                                                                     : null;
        aElements.put (aPath, _createElementInfo (aNodeType, aParentType));
      }

    final ICommonsMap <NodeKey, SchemaTypeInfo> aMap = new CommonsHashMap <> ();
    for (final XsdNodeType aNodeType : aAssessment.nodeTypes ())
    {
      final XsdSimpleTypeView aSimpleType = _getSimpleType (aNodeType.type ());
      if (aSimpleType != null)
      {
        final XsdName aAttr = aNodeType.attribute ();
        aMap.put (new NodeKey (aNodeType.elementPath (),
                               aAttr == null ? null : new QName (aAttr.space (), aAttr.local ())),
                  _createInfo (aSimpleType));
      }
    }
    return new ISchemaTypeLookup ()
    {
      @Nullable
      public SchemaTypeInfo getTypeInfo (@NonNull final List <Integer> aPath, @Nullable final QName aAttr)
      {
        return aMap.get (new NodeKey (aPath, aAttr));
      }

      @Override
      @Nullable
      public SchemaElementInfo getElementInfo (@NonNull final List <Integer> aPath)
      {
        return aElements.get (aPath);
      }
    };
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("Schema", m_aSchema).getToString ();
  }
}
