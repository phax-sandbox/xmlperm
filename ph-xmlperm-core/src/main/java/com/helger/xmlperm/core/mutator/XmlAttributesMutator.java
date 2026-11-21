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

import java.util.EnumSet;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Element;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>xml-attributes</code>: adds the attributes of the XML namespace that XML allows on
 * every element - <code>xml:lang</code>, <code>xml:space</code>, <code>xml:base</code> and
 * <code>xml:id</code> - or removes them if present. Strict schemas often do not allow them.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class XmlAttributesMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "xml-attributes";

  private static final String PARAM_ATTRIBUTES = "attributes";

  private static final ICommonsList <String> ALL_ATTRIBUTES = new CommonsArrayList <> ("lang", "space", "base", "id");

  /**
   * Constructor
   */
  public XmlAttributesMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Adds or removes xml:lang, xml:space, xml:base and xml:id",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_ATTRIBUTES,
                                                                     "Comma separated local names: lang, space, base, id (default: all)")));
  }

  @NonNull
  private static String _getValue (@NonNull final String sLocalName)
  {
    return switch (sLocalName)
    {
      case "lang" -> "en";
      case "space" -> "preserve";
      case "base" -> "urn:xmlperm:base";
      default -> "xmlperm-id-1";
    };
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final ICommonsList <String> aAttrs = getKeywords (aCtx, PARAM_ATTRIBUTES, ALL_ATTRIBUTES, ALL_ATTRIBUTES);
    if (aAttrs == null)
      return ret;
    final Element aElement = (Element) aTarget.getNode ();
    for (final String sLocalName : aAttrs)
    {
      final String sQName = XMLConstants.XML_NS_PREFIX + ":" + sLocalName;
      if (aElement.hasAttributeNS (XMLConstants.XML_NS_URI, sLocalName))
        ret.add (IMutationVariant.of (sQName + " removed",
                                      t -> ((Element) t.getNode ()).removeAttributeNS (XMLConstants.XML_NS_URI, sLocalName)));
      else
      {
        final String sValue = _getValue (sLocalName);
        ret.add (IMutationVariant.of (sQName + " added",
                                      t -> ((Element) t.getNode ()).setAttributeNS (XMLConstants.XML_NS_URI, sQName, sValue)));
      }
    }
    return ret;
  }
}
