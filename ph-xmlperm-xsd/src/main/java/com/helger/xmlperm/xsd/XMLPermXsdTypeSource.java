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
import java.util.function.Consumer;

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.phoxtrot.xsd.IXsdTypeDefinitionView;
import com.helger.phoxtrot.xsd.XsdAssessment;
import com.helger.phoxtrot.xsd.XsdComplexTypeView;
import com.helger.phoxtrot.xsd.XsdFacetsView;
import com.helger.phoxtrot.xsd.XsdName;
import com.helger.phoxtrot.xsd.XsdNodeType;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSimpleTypeView;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.phoxtrot.xsd.XsdValidationOptions;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.ISchemaTypeSource;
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
public final class XMLPermXsdTypeSource implements ISchemaTypeSource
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

  private final XsdSchema m_aSchema;

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled schema. May not be <code>null</code>.
   */
  public XMLPermXsdTypeSource (@NonNull final XsdSchema aSchema)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    m_aSchema = aSchema;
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
                               aFacets.patterns ());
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
    return (aPath, aAttr) -> aMap.get (new NodeKey (aPath, aAttr));
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("Schema", m_aSchema).getToString ();
  }
}
